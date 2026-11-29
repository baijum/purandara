package com.baijum.purandara.viewmodel

import ai.onnxruntime.OrtException
import android.Manifest
import android.app.Application
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.RequiresPermission
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.baijum.purandara.BuildConfig
import com.baijum.purandara.audio.MicInput
import com.baijum.purandara.audio.NeuralPitchSupervisor
import com.baijum.purandara.audio.Recorder
import com.baijum.purandara.audio.RecordingDecoder
import com.baijum.purandara.audio.WavExporter
import com.baijum.purandara.audio.SyntheticSingerInput
import com.baijum.purandara.data.RecordingStore
import com.baijum.purandara.domain.Shruti
import com.baijum.purandara.domain.Tuning
import com.baijum.purandara.pitch.SwiftF0
import com.baijum.purandara.pitch.PitchRange
import com.baijum.purandara.pitch.SwiftF0Model
import com.baijum.purandara.pitch.SwiftF0Output
import com.baijum.purandara.recording.PitchTrack
import com.baijum.purandara.recording.Recording
import com.baijum.purandara.recording.RecordingLibrary
import com.baijum.purandara.recording.SwaraTranscriber
import com.baijum.purandara.recording.TanpuraProfile
import com.baijum.purandara.recording.Insights
import com.baijum.purandara.recording.RecordingInsights
import com.baijum.purandara.recording.Scale
import com.baijum.purandara.domain.CustomRagas
import com.baijum.purandara.domain.Ragas
import com.baijum.purandara.singalong.Strictness
import com.baijum.purandara.singalong.SwaraReading
import com.baijum.purandara.recording.PitchPoint
import com.baijum.purandara.recording.PracticeRange
import com.baijum.purandara.recording.RecordingPitchMonitor
import com.baijum.purandara.recording.SwaraLine
import com.baijum.purandara.recording.Transcription
import com.baijum.purandara.singalong.PitchLane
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
import java.util.UUID

/** Which recordings screen is showing. */
enum class RecordingsScreen { LIST, RECORD, DETAIL }

/** The record screen: recording, then analysing. */
data class RecorderUi(
    val recording: Boolean = false,
    val seconds: Double = 0.0,
    /** Level of the last ~50 ms, 0..1 (RMS). */
    val level: Float = 0f,
    /** Analysis progress 0..1 after Stop, or null when not analysing. */
    val analysing: Float? = null,
    /** The last recording could not be saved. */
    val failed: Boolean = false,
    /** The Sa it is recorded against. */
    val saMidi: Int = Shruti.DEFAULT_SA_MIDI,
    val saCents: Int = 0,
    /** The student's own tanpura is playing (docs/plan-recordings-tanpura.md). */
    val tanpura: Boolean = false,
    /** What the student means to sing: [scale] of this raga, or singing freely (docs/plan-recording-insights.md). */
    val ragaKey: String? = null,
    val scale: Scale? = null,
    /** Which octaves the live trace shows. */
    val practiceRange: PracticeRange = PracticeRange.MADHYA,
    /** Live pitch reading during recording (approximate, YIN-only). */
    val pitch: SwaraReading? = null,
    /** Rolling pitch trace for the live trace view. */
    val trace: List<PitchPoint> = emptyList(),
    /** Swara reference lines for the live trace (set once at recording start). */
    val swaraLines: List<SwaraLine> = emptyList(),
) {
    /** Recording, in the first seconds with a tanpura: the app is learning it, the student waits. */
    val listening: Boolean get() = recording && tanpura && seconds < TanpuraProfile.LISTEN_SECONDS
}

/** One recording opened: its swaras, trace and playback. */
data class RecordingDetailUi(
    val recording: Recording,
    val track: PitchTrack?,
    val transcription: Transcription,
    val lane: PitchLane,
    val playing: Boolean = false,
    val positionSeconds: Double = 0.0,
    /** Progress while the swaras are re-read with an improved analysis, else null. */
    val updating: Float? = null,
    /** The student's tanpura's Sa (MIDI, cents) when it differs from the recording's, to offer. */
    val tanpuraSa: Pair<Int, Int>? = null,
    /** "How it went" (docs/plan-recording-insights.md); null without a pitch track. */
    val insights: Insights? = null,
    /** WAV export in progress. */
    val exporting: Boolean = false,
    /** The exported WAV file, ready to share; cleared after the share sheet opens. */
    val exportedWav: java.io.File? = null,
)

data class RecordingsUiState(
    val open: Boolean = false,
    val screen: RecordingsScreen = RecordingsScreen.LIST,
    val library: RecordingLibrary = RecordingLibrary(),
    val recorder: RecorderUi = RecorderUi(),
    val detail: RecordingDetailUi? = null,
    /** Ragas chosen lately, most recent first. */
    val recentRagas: List<String> = emptyList(),
    /** The student's own ragas (docs/plan-recording-insights.md, step 3). */
    val customRagas: CustomRagas = CustomRagas(),
    /** The raga editor, open over the screen; null when closed. */
    val ragaEditor: RagaEditor? = null,
)

/** The raga editor: a new raga ([key] null) or one of the student's. */
/** The raga editor, for [key] (null: a new raga); [forVarisais] when opened from the varisais' raga list. */
data class RagaEditor(val key: String?, val forVarisais: Boolean = false)

/**
 * Recordings with approximate swaras (docs/plan-recordings.md): record,
 * analyse after Stop, then list, open, play, rename, re-read against
 * another Sa or raga, and delete. Kept apart from [PracticeViewModel]; the
 * app stops practice audio before opening recordings.
 */
class RecordingsViewModel(application: Application) : AndroidViewModel(application) {
    private val store = RecordingStore(application)
    private val audioManager = application.getSystemService(AudioManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(
        RecordingsUiState(library = store.load(), customRagas = store.loadRagas().also { Ragas.useOwn(it) }),
    )
    val state: StateFlow<RecordingsUiState> = _state.asStateFlow()

    private var tuning: Tuning = Tuning.JUST
    private var saMidi: Int = Shruti.DEFAULT_SA_MIDI
    private var saCents: Int = 0
    private var strictness: Strictness = Strictness.PRECISE
    private var liveModel: NeuralPitchSupervisor? = null
    private var recorder: Recorder? = null
    private var recordingId: String? = null
    private var analysingId: String? = null
    private var reanalysing: Job? = null
    private var recordingStarted = 0L
    private var player: MediaPlayer? = null
    private var playerFor: String? = null
    private var ticker: Job? = null

    /** Debug builds only: record a synthetic singer this many cents off instead of the mic. */
    var debugSyntheticSingerCents: Double? = null

    /** Opens the list; new recordings use [saMidi] / [saCents] and swaras are read in [tuning]. */
    fun open(tuning: Tuning, saMidi: Int, saCents: Int, strictness: Strictness) {
        this.tuning = tuning
        this.saMidi = saMidi
        this.saCents = saCents
        this.strictness = strictness
        _state.update { it.copy(open = true, screen = RecordingsScreen.LIST, detail = null, recentRagas = store.recentRagas) }
    }

    /** The Record screen's "What are you singing?" (remembered); a scale needs a raga. */
    fun setIntent(ragaKey: String?, scale: Scale?) {
        if (_state.value.recorder.recording) return
        val raga = ragaKey?.takeIf { Ragas.byKey(it) != null }
        val chosen = scale?.takeIf { raga != null }
        store.intentRaga = raga
        store.intentScale = chosen
        noteRecent(raga)
        _state.update { it.copy(recorder = it.recorder.copy(ragaKey = raga, scale = chosen)) }
    }

    /** On a recording: what the student meant to sing (read again at once). */
    fun changeIntent(id: String, ragaKey: String?, scale: Scale?) {
        noteRecent(ragaKey)
        updateLibrary { it.changeIntent(id, ragaKey, scale) }
    }

    private fun noteRecent(ragaKey: String?) {
        if (ragaKey == null) return
        val recent = store.noteRecentRaga(ragaKey)
        _state.update { it.copy(recentRagas = recent) }
    }

    /** A new raga saved from the varisais' raga list: the app makes it the varisais' raga (set by the activity). */
    var onNewVarisaiRaga: (String) -> Unit = {}

    /** "Your own raga": the editor, over whichever screen opened it. */
    val ragas = RagaEditing(
        store, _state,
        reread = {
            _state.update { s ->
                s.copy(detail = s.detail?.let { read(it.recording, it.track).copy(playing = it.playing, positionSeconds = it.positionSeconds, updating = it.updating) })
            }
        },
        choose = { key ->
            val s = _state.value
            when (s.screen) {
                RecordingsScreen.RECORD -> setIntent(key, s.recorder.scale)
                RecordingsScreen.DETAIL -> s.detail?.recording?.let { changeIntent(it.id, key, it.scale) }
                RecordingsScreen.LIST -> Unit
            }
        },
        chooseForVarisais = { key -> onNewVarisaiRaga(key) },
        forget = { key ->
            updateLibrary { it.forgetRaga(key) }
            if (store.intentRaga == key) {
                store.intentRaga = null
                store.intentScale = null
                _state.update { it.copy(recorder = it.recorder.copy(ragaKey = null, scale = null)) }
            }
            store.recentRagas = store.recentRagas.filter { it != key }
            _state.update { it.copy(recentRagas = store.recentRagas) }
        },
    )

    /** Back: from a recording or the record screen to the list, from the list out. */
    fun back() {
        if (_state.value.ragaEditor != null) {
            ragas.close()
            return
        }
        when (_state.value.screen) {
            RecordingsScreen.DETAIL -> {
                releasePlayer()
                _state.update { it.copy(screen = RecordingsScreen.LIST, detail = null) }
            }
            RecordingsScreen.RECORD -> {
                if (_state.value.recorder.recording) stopRecording() else showList()
            }
            RecordingsScreen.LIST -> close()
        }
    }

    fun close() {
        recorder?.stop()
        analysingId = null
        releasePlayer()
        _state.update { it.copy(open = false, detail = null, screen = RecordingsScreen.LIST, ragaEditor = null) }
    }

    /** The app left the screen: recording stops and keeps what it has; playback pauses. */
    fun onBackgrounded() {
        if (recorder != null) stopRecording()
        pause()
    }

    // --- Recording ---

    fun showRecorder() {
        if (analysingId != null) return
        releasePlayer()
        _state.update {
            it.copy(
                screen = RecordingsScreen.RECORD, detail = null,
                recorder = RecorderUi(
                    saMidi = saMidi, saCents = saCents, tanpura = store.externalTanpura,
                    ragaKey = store.intentRaga, scale = store.intentScale.takeIf { store.intentRaga != null },
                    practiceRange = store.practiceRange,
                ),
            )
        }
    }

    fun setPracticeRange(range: PracticeRange) {
        if (_state.value.recorder.recording) return
        store.practiceRange = range
        _state.update { it.copy(recorder = it.recorder.copy(practiceRange = range)) }
    }

    /** The Record screen's "External tanpura playing" switch (remembered). */
    fun setTanpura(playing: Boolean) {
        if (_state.value.recorder.recording) return
        store.externalTanpura = playing
        _state.update { it.copy(recorder = it.recorder.copy(tanpura = playing)) }
    }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    fun startRecording() {
        if (recorder != null || analysingId != null) return
        val ui = _state.value.recorder
        val id = UUID.randomUUID().toString()
        val file = store.audioFile(id)
        val saHz = Shruti.saHz(ui.saMidi, ui.saCents)
        val synthetic = debugSyntheticSingerCents
        val source = if (synthetic != null) {
            SyntheticSingerInput(saHz, synthetic, if (ui.tanpura) TanpuraProfile.LISTEN_SECONDS else 0.0)
        } else {
            MicInput(audioManager)
        }
        val raga = ui.ragaKey?.let { Ragas.byKey(it) }
        if (liveModel == null) liveModel = try { NeuralPitchSupervisor(getApplication<Application>().assets) } catch (_: Exception) { null }
        val model = liveModel
        val range = ui.practiceRange
        val monitor = RecordingPitchMonitor(source.sampleRate, saHz, raga, tuning, strictness, practiceRange = range, model = model)
        val r = Recorder(
            source, file, RecordingLibrary.MAX_SECONDS,
            onLevel = { rms, seconds -> _state.update { it.copy(recorder = it.recorder.copy(level = rms, seconds = seconds)) } },
            onFinished = { seconds -> mainHandler.post { onRecorded(id, seconds) } },
            pitchMonitor = monitor,
            onPitch = { reading -> _state.update { it.copy(recorder = it.recorder.copy(pitch = reading, trace = monitor.trace)) } },
        )
        recorder = r
        recordingId = id
        recordingStarted = System.currentTimeMillis()
        _state.update { it.copy(recorder = it.recorder.copy(recording = true, seconds = 0.0, level = 0f, failed = false, swaraLines = monitor.swaraLines)) }
        r.start()
    }

    fun stopRecording() {
        recorder?.stop()
    }

    private fun onRecorded(id: String, seconds: Double?) {
        if (recordingId != id) return
        recorder = null
        recordingId = null
        val ui = _state.value.recorder
        if (seconds == null) {
            store.deleteFiles(id)
            _state.update { it.copy(recorder = it.recorder.copy(recording = false, level = 0f, failed = true)) }
            return
        }
        analysingId = id
        _state.update { it.copy(recorder = it.recorder.copy(recording = false, level = 0f, analysing = 0f)) }
        val created = recordingStarted
        viewModelScope.launch {
            val track = withContext(Dispatchers.Default) {
                try {
                    RecordingDecoder.analyse(store.audioFile(id), ::loadModel, SwiftF0.range(Shruti.saHz(ui.saMidi, ui.saCents)), ui.tanpura) { p ->
                        if (analysingId == id) _state.update { it.copy(recorder = it.recorder.copy(analysing = p)) }
                    }.also { store.writePitch(id, it) }
                } catch (e: IOException) {
                    Log.e(TAG, "could not analyse $id", e)
                    null
                }
            }
            val stillOwned = analysingId == id
            if (stillOwned) analysingId = null
            if (track == null) {
                store.deleteFiles(id)
                if (stillOwned) _state.update { it.copy(recorder = it.recorder.copy(analysing = null, failed = true)) }
                return@launch
            }
            val recording = Recording(
                id, created, seconds, ui.saMidi, ui.saCents,
                analysisVersion = RecordingLibrary.ANALYSIS_VERSION, externalTanpura = ui.tanpura,
                ragaKey = ui.ragaKey, scale = ui.scale,
            )
            updateLibrary { it.add(recording) }
            if (stillOwned) {
                _state.update { it.copy(recorder = it.recorder.copy(analysing = null)) }
                if (_state.value.open && _state.value.screen == RecordingsScreen.RECORD) openRecording(id)
            }
        }
    }

    private fun loadModel(): SwiftF0Model? = try {
        NeuralPitchSupervisor(getApplication<Application>().assets, ANALYSIS_THREADS).let { timed(it) }
    } catch (e: OrtException) {
        Log.w(TAG, "SwiftF0 unavailable; analysing with YIN alone", e)
        null
    } catch (e: IllegalArgumentException) {
        Log.w(TAG, "SwiftF0 model unexpected; analysing with YIN alone", e)
        null
    } catch (e: IOException) {
        Log.w(TAG, "SwiftF0 model missing; analysing with YIN alone", e)
        null
    }

    // --- One recording ---

    fun openRecording(id: String) {
        val recording = _state.value.library[id] ?: return
        releasePlayer()
        val track = store.readPitch(id)
        _state.update { it.copy(screen = RecordingsScreen.DETAIL, detail = read(recording, track)) }
        if (recording.needsAnalysis) reanalyse(id)
    }

    /**
     * Reads the swaras again from the saved audio: automatically when the
     * recording predates the current analysis (docs/plan-swiftf0-upgrade.md),
     * and from a debug-only button for tuning. The old pitch stays until the
     * new one is ready, and stays if analysis fails.
     */
    fun reanalyse(id: String) {
        val recording = _state.value.library[id] ?: return
        if (reanalysing != null) return
        setUpdating(id, 0f)
        val tanpuraAtStart = recording.externalTanpura
        reanalysing = viewModelScope.launch {
            val track = withContext(Dispatchers.Default) {
                try {
                    RecordingDecoder.analyse(store.audioFile(id), ::loadModel, SwiftF0.range(recording.saHz), tanpuraAtStart) { p ->
                        setUpdating(id, p)
                    }
                        .also { store.writePitch(id, it) }
                } catch (e: IOException) {
                    Log.e(TAG, "could not re-analyse $id", e)
                    null
                }
            }
            reanalysing = null
            val current = _state.value.library[id]
            val settingsMatch = current != null && current.externalTanpura == tanpuraAtStart
            if (track != null && settingsMatch) updateLibrary { it.analysed(id) }
            _state.update { s ->
                val detail = s.detail?.takeIf { it.recording.id == id } ?: return@update s
                val latest = s.library[id] ?: return@update s
                s.copy(detail = (if (track != null && settingsMatch) read(latest, track) else detail).copy(
                    playing = detail.playing, positionSeconds = detail.positionSeconds, updating = null,
                ))
            }
        }
    }

    private fun setUpdating(id: String, progress: Float) = _state.update { s ->
        if (s.detail?.recording?.id == id) s.copy(detail = s.detail.copy(updating = progress)) else s
    }

    private fun read(recording: Recording, track: PitchTrack?): RecordingDetailUi {
        val transcription = track?.let { SwaraTranscriber.transcribe(it, recording, tuning) } ?: Transcription(emptyList())
        val tanpuraSa = track?.takeIf { recording.externalTanpura }?.let { TanpuraProfile.from(it) }?.suggestedSa(recording.saHz)
        val insights = track?.let { RecordingInsights.of(recording, it, transcription, tuning, strictness) }
        return RecordingDetailUi(
            recording, track, transcription, PitchLane.forRecording(transcription, recording.raga),
            tanpuraSa = tanpuraSa, insights = insights,
        )
    }

    fun rename(id: String, title: String) = updateLibrary { it.rename(id, title) }

    fun changeSa(id: String, midi: Int, cents: Int) = updateLibrary { it.changeSa(id, midi, cents) }

    fun changeRaga(id: String, ragaKey: String?) = updateLibrary { it.changeRaga(id, ragaKey) }

    /** The recording's tanpura switch: the pitch is read differently, so the audio is analysed again. */
    fun changeTanpura(id: String, playing: Boolean) {
        updateLibrary { it.changeTanpura(id, playing) }
        reanalyse(id)
    }

    fun exportWav(id: String) {
        val recording = _state.value.library[id] ?: return
        _state.update { it.copy(detail = it.detail?.copy(exporting = true)) }
        viewModelScope.launch {
            val wav = withContext(Dispatchers.Default) {
                try {
                    val m4a = store.audioFile(id)
                    val name = recording.title("").take(MAX_WAV_NAME).replace("/", "-")
                    val wavFile = java.io.File(getApplication<Application>().cacheDir, "$name-$id.wav")
                    WavExporter.export(m4a, wavFile)
                    wavFile
                } catch (e: IOException) {
                    Log.e(TAG, "export failed for $id", e)
                    null
                }
            }
            _state.update { it.copy(detail = it.detail?.copy(exporting = false, exportedWav = wav)) }
        }
    }

    fun clearExport() {
        _state.update { it.copy(detail = it.detail?.copy(exportedWav = null)) }
    }

    fun delete(id: String) {
        if (playerFor == id) releasePlayer()
        store.deleteFiles(id)
        updateLibrary { it.delete(id) }
        _state.update { if (it.detail?.recording?.id == id) it.copy(screen = RecordingsScreen.LIST, detail = null) else it }
    }

    private fun updateLibrary(transform: (RecordingLibrary) -> RecordingLibrary) {
        val next = transform(_state.value.library)
        try {
            store.save(next)
        } catch (e: IOException) {
            Log.e(TAG, "could not save the recordings index", e)
            return
        }
        _state.update { s ->
            val detail = s.detail
            val updated = detail?.let { next[it.recording.id] }
            s.copy(
                library = next,
                detail = when {
                    detail == null || updated == null -> detail
                    updated.saHz != detail.recording.saHz || updated.ragaKey != detail.recording.ragaKey ||
                        updated.externalTanpura != detail.recording.externalTanpura || updated.scale != detail.recording.scale ->
                        read(updated, detail.track).copy(
                            playing = detail.playing, positionSeconds = detail.positionSeconds, updating = detail.updating,
                        )
                    else -> detail.copy(recording = updated)
                },
            )
        }
    }

    // --- Playback ---

    fun togglePlay() {
        if (_state.value.detail?.playing == true) pause() else play()
    }

    private fun play() {
        val detail = _state.value.detail ?: return
        val id = detail.recording.id
        val p = player.takeIf { playerFor == id } ?: try {
            releasePlayer()
            MediaPlayer().apply {
                setDataSource(store.audioFile(id).path)
                prepare()
                setOnCompletionListener { onPlaybackEnded() }
            }.also {
                player = it
                playerFor = id
            }
        } catch (e: IOException) {
            Log.e(TAG, "could not play $id", e)
            return
        }
        if (detail.positionSeconds >= detail.recording.durationSeconds - END_SLACK_SECONDS) p.seekTo(0)
        p.start()
        _state.update { it.copy(detail = it.detail?.copy(playing = true)) }
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (isActive) {
                val seconds = player?.currentPosition?.div(MILLIS) ?: break
                _state.update { it.copy(detail = it.detail?.copy(positionSeconds = seconds)) }
                delay(TICK_MS)
            }
        }
    }

    private fun pause() {
        player?.takeIf { it.isPlaying }?.pause()
        ticker?.cancel()
        _state.update { it.copy(detail = it.detail?.copy(playing = false)) }
    }

    /** Moves playback to [seconds] (tapping a swara or the trace, or the position slider). */
    fun seekTo(seconds: Double) {
        val detail = _state.value.detail ?: return
        val clamped = seconds.coerceIn(0.0, detail.recording.durationSeconds)
        player?.takeIf { playerFor == detail.recording.id }?.seekTo((clamped * MILLIS).toInt())
        _state.update { it.copy(detail = it.detail?.copy(positionSeconds = clamped)) }
    }

    private fun onPlaybackEnded() {
        ticker?.cancel()
        _state.update { it.copy(detail = it.detail?.copy(playing = false, positionSeconds = it.detail.recording.durationSeconds)) }
    }

    private fun releasePlayer() {
        ticker?.cancel()
        ticker = null
        player?.release()
        player = null
        playerFor = null
        _state.update { it.copy(detail = it.detail?.copy(playing = false)) }
    }

    private fun showList() {
        _state.update { it.copy(screen = RecordingsScreen.LIST, detail = null) }
    }

    override fun onCleared() {
        recorder?.stopAndWait()
        releasePlayer()
        (liveModel as? AutoCloseable)?.close()
    }

    private companion object {
        const val TAG = "RecordingsViewModel"

        /** ONNX Runtime threads for analysing a recording (live listening uses 1). */
        const val ANALYSIS_THREADS = 2
        const val TICK_MS = 50L
        const val MILLIS = 1000.0
        const val END_SLACK_SECONDS = 0.1
        const val MAX_WAV_NAME = 40
    }
}

/** Debug builds log the model time per run, to check the analysis cost on devices. */
private fun timed(model: SwiftF0Model): SwiftF0Model = if (!BuildConfig.DEBUG) model else object : SwiftF0Model, AutoCloseable {
    override fun run(audio16k: FloatArray, range: PitchRange): SwiftF0Output? {
        val start = System.nanoTime()
        return model.run(audio16k, range).also {
            Log.d("RecordingsViewModel", "SwiftF0: %.2f s of audio in %d ms%s".format(
                audio16k.size / SwiftF0.SAMPLE_RATE.toDouble(), (System.nanoTime() - start) / NANOS_PER_MILLI,
                if (it == null) " (failed)" else "",
            ))
        }
    }

    override fun close() = (model as? AutoCloseable)?.close() ?: Unit
}

private const val NANOS_PER_MILLI = 1_000_000L
