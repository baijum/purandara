package com.baijum.purandara.viewmodel

import android.app.Application
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ai.onnxruntime.OrtException
import com.baijum.purandara.audio.AudioRecordMicSource
import com.baijum.purandara.audio.AvailableOutputChanges
import com.baijum.purandara.audio.HarmoniumSamples
import com.baijum.purandara.audio.MicSource
import com.baijum.purandara.audio.PitchListener
import com.baijum.purandara.audio.PracticePhase
import com.baijum.purandara.audio.PracticePlayback
import com.baijum.purandara.audio.RagaPreview
import com.baijum.purandara.audio.RenderOptions
import com.baijum.purandara.audio.NeuralPitchSupervisor
import com.baijum.purandara.audio.SampleBank
import com.baijum.purandara.audio.SampleRenderer
import com.baijum.purandara.audio.SingAlongEngine
import com.baijum.purandara.audio.SyntheticSingerMicSource
import com.baijum.purandara.audio.VarisaiAudioPlayer
import com.baijum.purandara.data.PracticePreferences
import com.baijum.purandara.data.PracticeSettings
import com.baijum.purandara.domain.Pitch
import com.baijum.purandara.domain.Raga
import com.baijum.purandara.domain.schedule.NotationPosition
import com.baijum.purandara.domain.schedule.Schedule
import com.baijum.purandara.domain.varisai.SectionSpan
import com.baijum.purandara.domain.varisai.PracticePhrase
import com.baijum.purandara.domain.varisai.PracticePhrases
import com.baijum.purandara.domain.varisai.Varisai
import com.baijum.purandara.domain.varisai.VarisaiCatalog
import com.baijum.purandara.practice.PracticeHistory
import com.baijum.purandara.practice.PracticeMode
import com.baijum.purandara.practice.PracticePolicy
import com.baijum.purandara.practice.RecoveryMode
import com.baijum.purandara.practice.RunPlans
import com.baijum.purandara.shruti.FindSaGuide
import com.baijum.purandara.shruti.HoldGoal
import com.baijum.purandara.shruti.HoldTarget
import com.baijum.purandara.shruti.ShrutiOutcome
import com.baijum.purandara.shruti.ShrutiSession
import com.baijum.purandara.pitch.SwiftF0
import com.baijum.purandara.singalong.BleedModel
import com.baijum.purandara.singalong.FrameOutcome
import com.baijum.purandara.singalong.PassResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** What the player screen shows while an exercise sounds. */
data class PlaybackState(
    val playing: Boolean = false,
    /** Highlighted notation position, null when stopped. */
    val position: NotationPosition? = null,
    /** 0-based beat within the avarta, for the tala display. */
    val beatInAvarta: Int? = null,
    /** Passes through the exercise needed to fill whole avartas at this kala. */
    val repetitions: Int = 1,
    /** True during the count-in avarta before the exercise. */
    val countingIn: Boolean = false,
    val phase: PracticePhase? = null,
    val attempt: Int = 1,
    val recoverySeconds: Int = 0,
    val pausedForContinue: Boolean = false,
    /** The player shows Repeat this cycle (docs/plan-repeat-cycle.md): not in the practice transport's modes. */
    val repeatOffered: Boolean = false,
    /** Repeat this cycle can be pressed now (not in the count-in or after the end). */
    val canRepeatCycle: Boolean = false,
    /** The notation block (tala cycle in the pass) being repeated, or null. */
    val repeatingBlock: Int? = null,
    /** Times the repeated cycle has been heard so far, counting the first. */
    val repeatTimes: Int = 0,
) {
    val recovering: Boolean get() = phase == PracticePhase.RECOVERY || phase == PracticePhase.WAITING || pausedForContinue
}

data class PracticeUiState(
    val settings: PracticeSettings = PracticeSettings(),
    val selected: Varisai? = null,
    /** One section of [selected] being practised alone, or null for the whole piece. */
    val section: SectionSpan? = null,
    val phrase: PracticePhrase? = null,
    val samplesLoaded: Boolean = false,
    val loadError: Boolean = false,
    val playback: PlaybackState = PlaybackState(),
    val singAlong: SingAlongState = SingAlongState(),
    /** What has been practised (landing page). */
    val history: PracticeHistory = PracticeHistory(),
    /** The landing page's tanpura-only drone is sounding. */
    val tanpuraPlaying: Boolean = false,
    /** The raga whose scale is playing in the raga list (docs/plan-raga-followups.md F1), by key. */
    val previewRagaKey: String? = null,
    val shruti: ShrutiUiState = ShrutiUiState(),
    val findSa: FindSaUiState = FindSaUiState(),
    /** Transient: only an explicit start can resume after an output change. */
    val outputChanged: Boolean = false,
    /** The open practice run, if any (docs/plan-practice-run.md). */
    val run: RunUiState? = null,
    /** The saved plans, for the landing page's continue point. */
    val runPlans: RunPlans = RunPlans(),
)

/**
 * Holds practice settings, the selected exercise, playback and sing-along.
 *
 * Settings changes while playing restart the exercise with the new settings.
 */
class PracticeViewModel(application: Application) : AndroidViewModel(application) {
    private val preferences = PracticePreferences(application)
    private val player = VarisaiAudioPlayer(application)
    private val audioManager = application.getSystemService(AudioManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(
        PracticeUiState(
            settings = preferences.load(),
            history = preferences.loadHistory(),
            runPlans = preferences.loadRunPlans(),
        ),
    )
    val state: StateFlow<PracticeUiState> = _state.asStateFlow()

    /** Repeat this cycle in the player (docs/plan-repeat-cycle.md). */
    val cycleRepeat = CycleRepeatControl(player, _state)

    /** Every exercise, the varisais and alankarams in the chosen raga (docs/plan-other-ragas.md). */
    val catalog: List<Varisai> get() = VarisaiCatalog.inRaga(_state.value.settings.raga)

    /** Plans and plays a whole numbered varisai set as one run; the UI calls `viewModel.runs`. */
    val runs: RunController = RunController(
        catalogNow = { catalog },
        preferences = preferences,
        host = RunController.Host(
            settings = { _state.value.settings },
            state = { _state.value },
            update = { transform -> _state.update(transform) },
            play = { varisai, kala ->
                val next = _state.value.settings.copy(kala = kala)
                preferences.save(next)
                _state.update { it.copy(settings = next, selected = varisai, section = null, phrase = null) }
                play(automaticRestart = true)
            },
            stopAll = { stop() },
        ),
    )

    private var bank: SampleBank? = null
    private var renderer: SampleRenderer? = null
    private var schedule: Schedule? = null
    private var ticker: Job? = null
    private var engine: SingAlongEngine? = null
    private val practicePlayback = PracticePlayback(
        player, { supervisor },
        { target -> micSource(!audioManager.headphonesConnected() && _state.value.settings.echoCancellation, target) },
        PracticePlayback.Callbacks(
            onProgress = { snapshot, heard, remaining ->
                val activeSchedule = schedule
                if (activeSchedule != null) {
                    if (!practisedThisPlay && snapshot.segments.any { !it.listening && heard >= it.performanceEndFrame }) {
                        practisedThisPlay = true
                        practisedVarisaiId = activeSchedule.varisai.id
                        if (activeSchedule.isWholePiece) updateHistory { it.practised(activeSchedule.varisai.id, System.currentTimeMillis()) }
                    }
                    _state.update { it.copy(playback = it.playback.fromPractice(snapshot, heard, remaining, activeSchedule)) }
                }
            },
            onOutcome = { attempt, outcome ->
                renderer?.let { onOutcome(it, outcome.copy(live = outcome.live.copy(pass = attempt - 1))) }
            },
            onResult = { attempt, result -> onFinalPass(result.copy(pass = attempt - 1)) },
            onCompleted = { stop() },
            onAttemptStarted = { attempt ->
                _state.update { it.copy(singAlong = it.singAlong.copy(live = null, pass = attempt - 1, trace = emptyList(), marks = emptyMap(), lastSummary = null)) }
            },
        ),
    )

    /** Read on the mic thread by active listeners ([PitchListener] providers); Main writes it. */
    @Volatile
    private var supervisor: NeuralPitchSupervisor? = null
    private var supervisorRequested = false

    /** The exercise playing now has been heard through one full pass (recorded once per play). */
    private var practisedThisPlay = false
    private var practisedVarisaiId: String? = null

    private fun resetPractisedGuard(automaticRestart: Boolean, varisaiId: String) {
        if (!automaticRestart || varisaiId != practisedVarisaiId) practisedThisPlay = false
    }

    /** Shruti practice or Find my Sa listening. */
    private var listener: PitchListener? = null
    private var shrutiSession: ShrutiSession? = null

    /** Debug builds only: a synthetic singer offset by this many cents replaces the mic. */
    var debugSyntheticSingerCents: Double? = null

    /** What sounded before the app was backgrounded, to resume on return (issue #11). */
    private var resumeAfterBackground: BackgroundAudio? = null
    private var backgrounded = false
    private var findSaGeneration = 0L
    /** Main thread: bumped for each new mic, so a late failure can't stop a newer session. */
    private var micGeneration = 0L
    private val outputInventory = AvailableOutputChanges(audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.id }.toSet())
    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            onOutputChanged(availabilityChanged = outputInventory.added(addedDevices.filter { it.isSink }.map { it.id }.toSet()))
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            onOutputChanged(availabilityChanged = outputInventory.removed(removedDevices.filter { it.isSink }.map { it.id }.toSet()))
        }
    }

    private fun onOutputChanged(availabilityChanged: Boolean? = null) {
        // An active track's own route decides; the device inventory only stands in without one.
        val ownsCaptureOrContinuation = listener != null || engine != null || _state.value.playback.pausedForContinue
        if (availabilityChanged != null && !shouldStopForOutputAvailability(availabilityChanged, player.isPlaying, ownsCaptureOrContinuation, resumeAfterBackground)) return
        resumeAfterBackground = null
        stop(immediate = true)
        _state.update { it.afterOutputChange() }
    }

    /**
     * The app left the screen (MainActivity.onStop): remember what was sounding,
     * then silence everything. The practice destinations stay open — Shruti
     * practice, an unfinished Find my Sa and playback resume on return, as a
     * fresh session (hold progress and a half-caught guide start over).
     */
    fun onBackgrounded() {
        backgrounded = true
        val waiting = _state.value.playback.recovering
        resumeAfterBackground = _state.value.backgroundAudio()
        stop()
        if (waiting) _state.update { it.copy(playback = it.playback.copy(pausedForContinue = true, phase = PracticePhase.WAITING)) }
    }

    /** The app is back (MainActivity.onStart): start again what was sounding. */
    fun onForegrounded() {
        backgrounded = false
        onOutputChanged(availabilityChanged = outputInventory.reconcile(audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.id }.toSet()))
        val resume = resumeAfterBackground
        resumeAfterBackground = null
        if (_state.value.outputChanged) return
        when (resume) {
            BackgroundAudio.SHRUTI -> if (_state.value.shruti.started) startShruti()
            BackgroundAudio.FIND_SA -> if (_state.value.findSa.started) startFindSaListening()
            BackgroundAudio.PLAYBACK -> play(automaticRestart = true)
            BackgroundAudio.TANPURA -> playTanpura(automaticRestart = true)
            null -> {}
        }
    }

    init {
        player.onOutputChanged = { onOutputChanged() }
        audioManager.registerAudioDeviceCallback(deviceCallback, mainHandler)
        viewModelScope.launch {
            try {
                bank = HarmoniumSamples.load(application.assets)
                _state.update { it.copy(samplesLoaded = true) }
            } catch (e: IOException) {
                onLoadFailed(e)
            } catch (e: IllegalStateException) {
                onLoadFailed(e) // includes MediaCodec.CodecException
            }
        }
        if (_state.value.settings.singAlong) loadSupervisor()
    }

    private fun onLoadFailed(e: Exception) {
        Log.e(TAG, "could not decode samples", e)
        _state.update { it.copy(loadError = true) }
    }

    /** Loads SwiftF0 in the background; sing-along uses YIN alone until (or if it never) succeeds. */
    private fun loadSupervisor() {
        if (supervisorRequested) return
        supervisorRequested = true
        viewModelScope.launch {
            supervisor = withContext(Dispatchers.Default) {
                try {
                    NeuralPitchSupervisor(getApplication<Application>().assets)
                } catch (e: OrtException) {
                    Log.w(TAG, "SwiftF0 unavailable; using YIN alone", e)
                    null
                } catch (e: IllegalArgumentException) {
                    Log.w(TAG, "SwiftF0 unavailable; using YIN alone", e)
                    null
                } catch (e: IOException) {
                    Log.w(TAG, "SwiftF0 model missing; using YIN alone", e)
                    null
                }
            }
        }
    }

    /** Opens [varisai] (null: back to the landing page), optionally to practise one [section] alone. */
    fun select(varisai: Varisai?, section: SectionSpan? = null, phrase: PracticePhrase? = null) {
        require(phrase == null || varisai != null && phrase in PracticePhrases.forVarisai(varisai))
        stop()
        _state.update {
            it.copy(selected = varisai, section = section, phrase = phrase, playback = PlaybackState(), singAlong = it.singAlong.copy(marks = emptyMap(), trace = emptyList(), lastSummary = null, live = null))
        }
    }

    fun updateSettings(transform: (PracticeSettings) -> PracticeSettings) {
        val current = _state.value
        val wasPlaying = current.playback.playing
        val wasTanpura = current.tanpuraPlaying
        val next = transform(current.settings)
        if (next == current.settings) return
        preferences.save(next)
        _state.update { it.copy(settings = next) }
        if (next.singAlong) loadSupervisor()
        if (current.playback.recovering) {
            applyWaitingSettings(current, next, practicePlayback, next.singAlong && (current.singAlong.micPermitted || debugSyntheticSingerCents != null)) { paused ->
                stop()
                if (paused) _state.update { it.copy(playback = it.playback.copy(pausedForContinue = true, phase = PracticePhase.WAITING)) }
            }
            return
        }
        if (!_state.value.canAutoStartAudio(backgrounded)) return
        if (wasPlaying) play(automaticRestart = true)
        if (wasTanpura) playTanpura(automaticRestart = true)
        if (_state.value.shruti.open && _state.value.shruti.started) startShruti()
    }

    fun setMicPermission(granted: Boolean, restartPractice: Boolean = false) {
        _state.update { it.copy(singAlong = it.singAlong.copy(micPermitted = granted)) }
        if (granted && restartPractice && _state.value.canAutoStartAudio(backgrounded)) {
            if (_state.value.shruti.open && _state.value.shruti.started) startShruti()
            if (_state.value.findSa.open && _state.value.findSa.started && _state.value.findSa.progress.suggestion == null) startFindSaListening()
        }
    }

    /** The landing page's drone alone, at the current Sa, until stopped. */
    fun toggleTanpura() {
        if (_state.value.tanpuraPlaying) stop() else playTanpura()
    }

    private fun playTanpura(automaticRestart: Boolean = false) {
        if (backgrounded) return
        _state.update { it.copy(outputChanged = false) }
        val bank = bank ?: return
        stop()
        val settings = _state.value.settings
        val r = SampleRenderer(bank, Schedule.of(catalog.first(), settings.performance()), RenderOptions.droneOnly(settings.droneLevel))
        renderer = r
        player.play(r, automaticRestart = automaticRestart) { mainHandler.post { if (renderer === r) stop() } }
        _state.update { it.copy(tanpuraPlaying = true) }
    }

    /**
     * The raga list's preview: plays [raga]'s scale, or stops it if it is the
     * one playing; null stops any preview (the list closed or a raga was
     * chosen) and leaves other playback alone.
     */
    fun preview(raga: Raga?) {
        val playing = _state.value.previewRagaKey
        if (raga == null || playing == raga.key) {
            if (playing != null) stop()
            return
        }
        if (backgrounded) return
        _state.update { it.copy(outputChanged = false) }
        val bank = bank ?: return
        stop()
        val settings = _state.value.settings
        val r = SampleRenderer(
            bank,
            RagaPreview.schedule(raga, settings.saHz, settings.tuning),
            RagaPreview.options(settings.harmoniumLevel, settings.droneLevel),
        )
        renderer = r
        player.play(r, automaticRestart = false) { mainHandler.post { if (renderer === r) stop() } }
        _state.update { it.copy(previewRagaKey = raga.key) }
    }

    // --- Shruti practice (docs/plan-shruti.md) ---

    fun openShruti() {
        if (backgrounded) return
        _state.update { it.copy(outputChanged = false, shruti = ShrutiUiState(open = true, target = it.shruti.target, goal = it.shruti.goal)) }
    }

    fun startShrutiPractice() {
        _state.update { it.copy(outputChanged = false, shruti = it.shruti.copy(started = true)) }
        startShruti(automaticRestart = false)
    }

    fun stopShrutiPractice() {
        stop()
        _state.update { it.copy(shruti = it.shruti.copy(started = false, reading = null, trace = emptyList(), hold = null)) }
    }

    fun closeShruti() {
        stopShrutiPractice()
        _state.update { it.copy(shruti = it.shruti.copy(open = false)) }
    }

    fun setHold(target: HoldTarget, goal: HoldGoal) {
        shrutiSession?.startHold(target, goal)
        _state.update { it.copy(shruti = it.shruti.copy(target = target, goal = goal, hold = null)) }
    }

    /** The tanpura plus, with the mic allowed, a [ShrutiSession] listening to the student. */
    private fun startShruti(automaticRestart: Boolean = true) {
        val bank = bank ?: return
        stop()
        val settings = _state.value.settings
        val r = SampleRenderer(bank, Schedule.of(catalog.first(), settings.performance()), RenderOptions.droneOnly(settings.droneLevel))
        renderer = r
        val listening = _state.value.singAlong.micPermitted || debugSyntheticSingerCents != null
        val session = ShrutiSession(settings.saHz, settings.raga, settings.tuning, settings.strictness, r.sampleRate)
        val shruti = _state.value.shruti
        session.startHold(shruti.target, shruti.goal)
        if (listening) {
            shrutiSession = session
            player.onRendered = { start, rms -> session.outputLevels.record(start, rms) }
            loadSupervisor()
        }
        player.play(r, automaticRestart = automaticRestart) { mainHandler.post { if (renderer === r) stop() } }
        if (listening) {
            val onSpeaker = !audioManager.headphonesConnected()
            listener = PitchListener(
                // The debug synthetic singer sings Sa after the room check, like a student would.
                micSource(onSpeaker && settings.echoCancellation) { nanos ->
                    player.outputFrameAt(nanos)?.takeIf { it >= ShrutiSession.DEFAULT_ROOM_CHECK_SECONDS * r.sampleRate }?.let { settings.saHz }
                },
                { supervisor },
                SwiftF0.range(settings.saHz),
                timeOf = { nanos -> player.outputFrameAt(nanos)?.takeIf { it >= 0 }?.let { it.toDouble() / r.sampleRate } },
            ) { frame ->
                val outcome = session.onFrame(frame)
                mainHandler.post { onShrutiOutcome(r, frame.timeSeconds, outcome) }
            }.also { it.start() }
            _state.update { it.copy(singAlong = it.singAlong.copy(onSpeaker = onSpeaker)) }
        }
        _state.update { it.copy(shruti = it.shruti.copy(listeningToRoom = listening, reading = null, trace = emptyList(), hold = null)) }
    }

    private fun onShrutiOutcome(r: SampleRenderer, seconds: Double, outcome: ShrutiOutcome) {
        if (renderer !== r) return
        val sa = _state.value.settings.saHz
        _state.update { s ->
            val reading = outcome.reading
            val trace = if (reading == null) s.shruti.trace else s.shruti.trace + FreeTracePoint(seconds, Pitch.cents(sa, reading.frequencyHz), reading.zone)
            s.copy(
                shruti = s.shruti.copy(
                    listeningToRoom = outcome.listeningToRoom,
                    reading = reading,
                    trace = trace.dropWhile { it.seconds < seconds - TRACE_SECONDS },
                    hold = outcome.hold,
                ),
            )
        }
    }

    // --- Find my Sa ---

    fun openFindSa() {
        if (backgrounded) return
        _state.update { it.copy(outputChanged = false, findSa = FindSaUiState(open = true)) }
    }

    fun startFindSaPractice() {
        _state.update { it.copy(outputChanged = false, findSa = FindSaUiState(open = true, started = true)) }
        startFindSaListening()
    }

    fun stopFindSaPractice() {
        stop()
        _state.update { it.copy(findSa = it.findSa.copy(started = false)) }
    }

    private fun startFindSaListening() {
        stop()
        val generation = findSaGeneration
        val guide = FindSaGuide()
        val start = System.nanoTime()
        if (!_state.value.singAlong.micPermitted && debugSyntheticSingerCents == null) return
        loadSupervisor()
        listener = PitchListener(
            micSource(echoCancellation = false) { nanos -> if ((nanos - start) / NANOS < FAKE_LOW_SECONDS) LOW_DEMO_HZ else HIGH_DEMO_HZ },
            { supervisor },
            SwiftF0.range(null), // no Sa yet: the whole range
            timeOf = { nanos -> (nanos - start) / NANOS },
        ) { frame ->
            val hz = frame.frequencyHz?.takeIf { frame.rms >= BleedModel.MIN_VOICE_RMS }
            val next = guide.onFrame(frame.timeSeconds, hz)
            mainHandler.post {
                if (_state.value.acceptsFindSaOutcome(generation, findSaGeneration)) {
                    _state.update { it.copy(findSa = it.findSa.copy(progress = next)) }
                }
            }
        }.also { it.start() }
    }

    fun closeFindSa() {
        stopFindSaPractice()
        _state.update { it.copy(findSa = FindSaUiState()) }
    }

    fun useSuggestedSa() {
        val suggestion = _state.value.findSa.progress.suggestion ?: return
        closeFindSa()
        updateSettings { it.copy(saMidi = suggestion.saMidi, saCents = 0) }
    }

    private fun updateHistory(transform: (PracticeHistory) -> PracticeHistory) {
        val next = transform(_state.value.history)
        if (next == _state.value.history) return
        preferences.saveHistory(next)
        _state.update { it.copy(history = next) }
    }

    fun togglePlay() {
        if (_state.value.playback.playing || _state.value.playback.pausedForContinue) stop() else play()
    }

    fun play(automaticRestart: Boolean = false) {
        if (backgrounded) return
        _state.update { it.copy(outputChanged = false) }
        // Stop the sounding session first: a rejected restart (no selection,
        // samples not loaded, Sa outside the piece's range) must still silence
        // the previous one instead of leaving it playing with Stop disabled
        // (issue #13).
        stop()
        val varisai = _state.value.selected ?: return
        val bank = bank ?: return
        val settings = _state.value.settings
        // The player offers a playable Sa instead; never build a schedule the samples can't play.
        if (settings.saMidi !in varisai.playableSaMidis) return
        val schedule = _state.value.practiceSchedule()
        val runPlaying = _state.value.run?.phase == RunPhase.PLAYING
        val r = SampleRenderer(bank, schedule, playerOptions(settings, runPlaying))
        renderer = r
        this.schedule = schedule
        resetPractisedGuard(automaticRestart, varisai.id)
        val onSpeaker = !audioManager.headphonesConnected()
        _state.update {
            it.copy(
                playback = PlaybackState(playing = true, repetitions = schedule.repetitions),
                singAlong = it.singAlong.copy(onSpeaker = onSpeaker, live = null, pass = null, trace = emptyList(), marks = emptyMap(), lastSummary = it.singAlong.lastSummary.takeIf { automaticRestart }),
            )
        }
        val singAlong = settings.singAlong && (_state.value.singAlong.micPermitted || debugSyntheticSingerCents != null)
        val direct = !needsTransport(settings, singAlong, runPlaying)
        cycleRepeat.start(r.takeIf { direct }, schedule.cycles)
        if (!direct) {
            practicePlayback.start(bank, schedule, settings, singAlong, automaticRestart)
            return
        }
        val newEngine = if (singAlong) {
            SingAlongEngine(micSource(onSpeaker && settings.echoCancellation, exerciseTarget(r, schedule)), player, r, SingAlongEngine.sessionFor(r, schedule, settings.strictness), { supervisor }) { outcome ->
                mainHandler.post { onOutcome(r, outcome) }
            }.also { it.attach() }
        } else {
            null
        }
        engine = newEngine
        player.play(r, automaticRestart = automaticRestart) { mainHandler.post { if (renderer === r) stop() } }
        newEngine?.start()
        ticker = viewModelScope.launch {
            while (isActive) {
                onTick(r, schedule, varisai)
                delay(FRAME_MS)
            }
        }
    }

    fun continuePractice(waitForMe: Boolean = false) {
        if (waitForMe) practicePlayback.waitForMe()
        else if (_state.value.playback.pausedForContinue) play(automaticRestart = true)
        else practicePlayback.continuePractice()
    }

    /** Follows the heard position: highlight, count-in, and marking the exercise practised. */
    private fun onTick(r: SampleRenderer, schedule: Schedule, varisai: Varisai) {
        val frames = player.outputFrameAt(System.nanoTime())
        if (frames == null || frames < 0) return
        if (!practisedThisPlay && (r.performanceFrame(frames) ?: 0L) >= r.performanceFrames) {
            practisedThisPlay = true
            practisedVarisaiId = varisai.id
            if (schedule.isWholePiece) updateHistory { it.practised(varisai.id, System.currentTimeMillis()) }
        }
        val countInBeat = r.countInBeat(frames)
        val seconds = r.passSeconds(frames)
        val attempt = r.passAt(frames) + 1
        val repeatTimes = cycleRepeat.timesHeard(r, frames)
        val canRepeat = countInBeat == null && r.cycleToRepeat(frames) != null
        _state.update {
            it.copy(
                playback = it.playback.copy(
                    countingIn = countInBeat != null,
                    phase = if (countInBeat != null) PracticePhase.COUNT_IN else PracticePhase.PLAYING,
                    attempt = attempt,
                    position = if (countInBeat != null) null else schedule.cursorAt(seconds),
                    beatInAvarta = countInBeat ?: schedule.beatAt(seconds)?.beatInAvarta,
                    repeatOffered = true,
                    canRepeatCycle = canRepeat,
                    repeatTimes = repeatTimes,
                ),
            )
        }
        if (_state.value.run?.phase == RunPhase.PLAYING) runs.onPlayerPass(attempt)
    }

    /** Debug synthetic singer for an exercise: the note being heard, silent in the count-in. */
    private fun exerciseTarget(r: SampleRenderer, schedule: Schedule): (Long) -> Double? = { nanos ->
        player.outputFrameAt(nanos)?.takeIf { it >= 0 && r.countInBeat(it) == null }?.let { frame ->
            val t = r.passSeconds(frame)
            schedule.notes.lastOrNull { it.startSeconds <= t && t < schedule.durationSeconds }?.frequencyHz
        }
    }

    /** The microphone, or in debug builds a synthetic singer singing [syntheticTarget]. */
    private fun micSource(echoCancellation: Boolean, syntheticTarget: (Long) -> Double?): MicSource {
        val synthetic = debugSyntheticSingerCents
        val generation = ++micGeneration
        return if (synthetic != null) {
            SyntheticSingerMicSource(synthetic, syntheticTarget)
        } else {
            // Capture ending on its own almost always means the input route vanished:
            // treat it as an output change, so the screen offers Start again instead
            // of listening to a silent mic. A failure from a replaced mic is ignored.
            AudioRecordMicSource(echoCancellation = echoCancellation) {
                mainHandler.post {
                    if (acceptsMicFailure(generation, micGeneration, listener != null || engine != null || practicePlayback.hasCapture)) onOutputChanged()
                }
            }
        }
    }

    private fun onOutcome(r: SampleRenderer, outcome: FrameOutcome) {
        if (renderer !== r) return
        val sa = schedule?.settings?.saHz ?: return
        outcome.completedPass?.let { recordScore(it) }
        _state.update { s ->
            val live = outcome.live
            // A repeated cycle has come round: its old trace would draw over the new one.
            var trace = outcome.rewoundToSeconds?.let { from -> s.singAlong.trace.filterNot { it.pass == live.pass && it.secondsInPass >= from } }
                ?: s.singAlong.trace
            if (live.reading != null && live.pass != null && live.secondsInPass != null) {
                trace = (trace + TraceSample(live.pass!!, live.secondsInPass!!, Pitch.cents(sa, live.reading!!.frequencyHz), live.reading!!.zone))
                    .takeLast(MAX_TRACE)
            }
            s.copy(
                singAlong = s.singAlong.copy(
                    live = live.reading,
                    // Same counter the trace is tagged with: the whole-performance
                    // loop, reported even while no voice is heard (issue #12).
                    pass = live.pass,
                    trace = trace,
                    marks = s.singAlong.marks + outcome.newMarks.toMarkEntries(),
                    lastSummary = outcome.completedPass?.let { it.pass + 1 to it.summary } ?: s.singAlong.lastSummary,
                ),
            )
        }
    }

    private fun recordScore(result: PassResult) {
        val activeSchedule = schedule ?: return
        if (!activeSchedule.isWholePiece) return
        if (cycleRepeat.repeatedIn(result.pass)) return
        updateHistory { it.scored(activeSchedule.varisai.id, result, System.currentTimeMillis()) }
    }

    private fun onFinalPass(result: PassResult?) {
        result ?: return
        recordScore(result)
        _state.update { s ->
            s.copy(
                singAlong = s.singAlong.copy(
                    live = null,
                    marks = s.singAlong.marks + result.marks.toMarkEntries(),
                    lastSummary = result.pass + 1 to result.summary,
                ),
            )
        }
    }

    fun stop(immediate: Boolean = false) {
        ticker?.cancel()
        ticker = null
        findSaGeneration++
        renderer = null // invalidate queued playback and Shruti outcomes before stopping threads
        practicePlayback.stop()
        if (immediate) player.stop(immediate = true) // unblock output before waiting for the mic
        listener?.stop()
        listener = null
        if (shrutiSession != null) player.onRendered = null
        shrutiSession = null
        val finalPass = engine?.stop()
        engine = null
        if (!immediate) player.stop()
        _state.update {
            it.copy(
                playback = it.playback.copy(
                    playing = false, position = null, beatInAvarta = null, countingIn = false, phase = null, pausedForContinue = false,
                    canRepeatCycle = false, repeatingBlock = null, repeatTimes = 0,
                ),
                tanpuraPlaying = false,
                previewRagaKey = null,
            )
        }
        onFinalPass(finalPass)
    }

    override fun onCleared() {
        audioManager.unregisterAudioDeviceCallback(deviceCallback)
        player.onOutputChanged = null
        stop()
        supervisor?.close()
    }

    private companion object {
        const val TAG = "PracticeViewModel"
        const val FRAME_MS = 16L
        const val MAX_TRACE = 1500
        const val TRACE_SECONDS = 10.0
        const val NANOS = 1e9

        /** Debug synthetic singer in Find my Sa: a low note, then a high one. */
        const val FAKE_LOW_SECONDS = 4.0
        const val LOW_DEMO_HZ = 98.0
        const val HIGH_DEMO_HZ = 392.0
    }
}

private fun playerOptions(settings: PracticeSettings, runPlaying: Boolean): RenderOptions =
    if (runPlaying) settings.renderOptions().copy(loop = true) else settings.renderOptions()

private fun needsTransport(settings: PracticeSettings, singAlong: Boolean, runPlaying: Boolean): Boolean =
    !runPlaying && PracticePlayback.policy(settings, singAlong).needsTransport

private val HEADPHONE_TYPES = setOf(
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
    AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_USB_HEADSET,
    AudioDeviceInfo.TYPE_BLE_HEADSET,
)

/** Whether wired, USB or Bluetooth headphones are connected (otherwise the app plays through the speaker). */
private fun AudioManager.headphonesConnected(): Boolean =
    getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in HEADPHONE_TYPES }
