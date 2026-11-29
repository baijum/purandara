import AVFoundation
import SwiftUI
import shared

/// The record screen: recording, then analysing. Mirrors Android's `RecorderUi`.
struct RecorderUI {
    var recording = false
    var seconds = 0.0
    /// Level of the last buffer, 0...1 (RMS).
    var level: Float = 0
    /// Analysis progress 0...1 after Stop, or nil when not analysing.
    var analysing: Double?
    /// The last recording could not be saved.
    var failed = false
    var saMidi = Int(Shruti.shared.DEFAULT_SA_MIDI)
    var saCents = 0
    /// Which octaves the live trace shows.
    var practiceRange: PracticeRange = .madhya
    /// The student's own tanpura is playing (docs/plan-recordings-tanpura.md).
    var tanpura = false
    /// What the student means to sing: `scale` of this raga, or singing freely (docs/plan-recording-insights.md).
    var ragaKey: String?
    var scale: Scale?
    /// Live pitch reading during recording (approximate, YIN-only).
    var pitch: SwaraReading?
    /// Rolling pitch trace for the live trace view.
    var trace: [PitchPoint] = []
    /// Swara reference lines for the live trace (set once at recording start).
    var swaraLines: [SwaraLine] = []

    /// Recording, in the first seconds with a tanpura: the app is learning it, the student waits.
    var listening: Bool { recording && tanpura && seconds < TanpuraProfile.companion.LISTEN_SECONDS }
}

/// One recording opened: its swaras, trace and playback. Mirrors Android's `RecordingDetailUi`.
struct RecordingDetailUI {
    var recording: Recording
    var track: PitchTrack?
    var transcription: Transcription
    var lane: shared.PitchLane
    var playing = false
    var position = 0.0
    /// Progress while the swaras are re-read with an improved analysis, else nil.
    var updating: Double?
    /// The student's tanpura's Sa (MIDI, cents) when it differs from the recording's, to offer.
    var tanpuraSa: (midi: Int, cents: Int)?
    /// "How it went"; nil without a pitch track.
    var insights: Insights?
}

/// Recordings on the device (docs/plan-recordings.md): `recordings/` in
/// Application Support holds each `<id>.m4a` and `<id>.pitch`, and the index.
struct RecordingStore {
    let folder: URL

    init() {
        let support = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        folder = support.appendingPathComponent("recordings", isDirectory: true)
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
    }

    private var index: URL { folder.appendingPathComponent(RecordingLibrary.companion.INDEX_FILE_NAME) }

    /// The saved library without entries whose files are gone; stray files are removed.
    func load() -> RecordingLibrary {
        let fm = FileManager.default
        let indexExists = fm.fileExists(atPath: index.path)
        let text: String?
        if indexExists {
            text = try? String(contentsOf: index, encoding: .utf8)
        } else {
            text = nil
        }
        let files = (try? fm.contentsOfDirectory(atPath: folder.path)) ?? []
        let library = RecordingLibrary.companion.decode(text: text).withFiles(fileNames: files)
        if !indexExists || text != nil {
            for name in library.strayFiles(fileNames: files) {
                try? fm.removeItem(at: folder.appendingPathComponent(name))
            }
        }
        return library
    }

    func save(_ library: RecordingLibrary) throws {
        try library.encode().write(to: index, atomically: true, encoding: .utf8)
    }

    func audioURL(_ id: String) -> URL { folder.appendingPathComponent("\(id).\(Recording.companion.AUDIO_EXTENSION)") }
    func pitchURL(_ id: String) -> URL { folder.appendingPathComponent("\(id).\(Recording.companion.PITCH_EXTENSION)") }

    func writePitch(_ id: String, _ track: PitchTrack) throws {
        let bytes = track.encode()
        var data = Data(count: Int(bytes.size))
        data.withUnsafeMutableBytes { ByteBridge.shared.write(source: bytes, destination: $0.baseAddress!) }
        try data.write(to: pitchURL(id), options: .atomic)
    }

    func readPitch(_ id: String) -> PitchTrack? {
        guard let data = try? Data(contentsOf: pitchURL(id)), !data.isEmpty else { return nil }
        let bytes = data.withUnsafeBytes {
            ByteBridge.shared.toByteArray(source: UnsafeMutableRawPointer(mutating: $0.baseAddress!), count: Int32(data.count))
        }
        return PitchTrack.companion.decode(bytes: bytes)
    }

    func deleteFiles(_ id: String) {
        try? FileManager.default.removeItem(at: audioURL(id))
        try? FileManager.default.removeItem(at: pitchURL(id))
    }

    private var ragasURL: URL { folder.appendingPathComponent(CustomRagas.companion.FILE_NAME) }

    /// The student's own ragas (`ragas.json` beside the index); none if missing or damaged.
    func loadRagas() -> CustomRagas {
        CustomRagas.companion.decode(text: try? String(contentsOf: ragasURL, encoding: .utf8))
    }

    func saveRagas(_ ragas: CustomRagas) {
        try? ragas.encode().write(to: ragasURL, atomically: true, encoding: .utf8)
    }
}

/// The raga editor's subject: a new raga (`key` nil) or one of the student's.
struct RagaEditorTarget: Identifiable {
    let key: String?
    /// Opened from the varisais' raga list (docs/plan-own-raga-varisais.md): shown in its own sheet there,
    /// and a new raga (or one of the app's, offered by the editor) becomes the varisais' raga.
    var forVarisais = false
    var id: String { (key ?? "new") + (forVarisais ? "-varisais" : "") }
}

/// Recordings with approximate swaras (docs/plan-recordings.md): record,
/// analyse after Stop, then list, open, play, rename, re-read against
/// another Sa or raga, and delete. Mirrors Android's `RecordingsViewModel`.
@MainActor
final class RecordingsViewModel: ObservableObject {
    @Published private(set) var library: RecordingLibrary
    @Published var recorder = RecorderUI()
    @Published private(set) var detail: RecordingDetailUI?
    /// Set when a finished recording should be shown (the record screen replaces itself with it).
    @Published var justRecorded: String?
    @Published private(set) var micAllowed = false
    /// The student's own ragas (docs/plan-recording-insights.md, step 3).
    @Published private(set) var customRagas: CustomRagas
    /// The raga editor, shown as a sheet; nil when closed.
    @Published var ragaEditor: RagaEditorTarget?

    private let store = RecordingStore()
    private var tuning: Tuning = .just
    private var strictness: Strictness = .precise
    /// Ragas chosen lately, most recent first.
    @Published private(set) var recentRagas: [String] = UserDefaults.standard.stringArray(forKey: "recordingRecentRagas") ?? []
    private var active: Recorder?
    private var recordingId: String?
    private var recordingStarted: Int64 = 0
    private var player: AVAudioPlayer?
    private var playerFor: String?
    private var reanalysing = false
    private var timer: Timer?

    /// Debug builds: launch argument `-singer <cents>` records a synthetic singer instead of the mic.
    private let syntheticSingerCents: Double? = {
        #if DEBUG
        UserDefaults.standard.object(forKey: "singer") != nil ? UserDefaults.standard.double(forKey: "singer") : nil
        #else
        nil
        #endif
    }()

    init() {
        library = store.load()
        customRagas = store.loadRagas()
        Ragas.shared.useOwn(ragas: customRagas)
        micAllowed = Self.micAuthorized() || syntheticSingerCents != nil
    }

    #if DEBUG
    /// UI tests (`-resetSettings YES`): start with no recordings.
    func resetAll() {
        for recording in library.recordings { store.deleteFiles(recording.id) }
        updateLibrary { _ in RecordingLibrary(recordings: []) }
        UserDefaults.standard.removeObject(forKey: Self.tanpuraKey)
        useRagas(CustomRagas(ragas: []))
    }
    #endif

    /// New recordings use this Sa; swaras are read in [tuning].
    func prepare(tuning: Tuning, saMidi: Int, saCents: Int, strictness: Strictness) {
        self.tuning = tuning
        self.strictness = strictness
        if !recorder.recording && recorder.analysing == nil {
            let raga = UserDefaults.standard.string(forKey: Self.intentRagaKey).flatMap { Ragas.shared.byKey(key: $0) != nil ? $0 : nil }
            let scale = raga == nil ? nil : UserDefaults.standard.string(forKey: Self.intentScaleKey).flatMap(Self.scale(named:))
            recorder = RecorderUI(saMidi: saMidi, saCents: saCents, practiceRange: Self.loadPracticeRange(),
                                  tanpura: UserDefaults.standard.bool(forKey: Self.tanpuraKey),
                                  ragaKey: raga, scale: scale)
        }
    }

    private static let intentRagaKey = "recordingIntentRaga"
    private static let intentScaleKey = "recordingIntentScale"

    static func scale(named name: String) -> Scale? {
        [Scale.arohana, Scale.avarohana, Scale.both].first { $0.name == name }
    }

    /// The Record screen's "What are you singing?" (remembered); a scale needs a raga.
    func setIntent(raga: String?, scale: Scale?) {
        guard !recorder.recording else { return }
        let chosen = raga == nil ? nil : scale
        UserDefaults.standard.set(raga, forKey: Self.intentRagaKey)
        UserDefaults.standard.set(chosen?.name, forKey: Self.intentScaleKey)
        noteRecent(raga)
        recorder.ragaKey = raga
        recorder.scale = chosen
    }

    /// On a recording: what the student meant to sing (read again at once).
    func changeIntent(_ id: String, raga: String?, scale: Scale?) {
        noteRecent(raga)
        updateLibrary { $0.changeIntent(id: id, ragaKey: raga, scale: scale) }
    }

    private func noteRecent(_ raga: String?) {
        guard let raga else { return }
        recentRagas = Array(([raga] + recentRagas.filter { $0 != raga }).prefix(3))
        UserDefaults.standard.set(recentRagas, forKey: "recordingRecentRagas")
    }

    // MARK: - Your own raga

    /// Opens the raga editor for `key`, or for a new raga with nil.
    func editRaga(_ key: String?) {
        ragaEditor = RagaEditorTarget(key: key.flatMap { customRagas.get(key: $0) != nil ? $0 : nil })
    }

    /// Sets the varisais' raga (a new own raga, or one of the app's offered by the editor); set by the app.
    var onVarisaiRaga: ((String) -> Void)?

    /// Saves `editor`'s raga when it passes the checks. A new raga becomes the
    /// choice on the screen it was added from (`onRecording` nil: the Record screen),
    /// or the varisais' raga when added from their raga list.
    func saveRaga(_ editor: RagaEditorTarget, name: String, arohana: [Swara], avarohana: [Swara], onRecording: String?) {
        guard customRagas.problem(key: editor.key, name: name, arohana: arohana, avarohana: avarohana) == nil else { return }
        let key = editor.key ?? CustomRaga.companion.keyAt(millis: Int64(Date().timeIntervalSince1970 * 1000))
        useRagas(customRagas.save(key: key, name: name, arohana: arohana, avarohana: avarohana))
        guard editor.key == nil else { return }
        if editor.forVarisais {
            if Ragas.shared.forVarisais(key: key) != nil { onVarisaiRaga?(key) }
        } else if let id = onRecording, let recording = library.get(id: id) {
            changeIntent(id, raga: key, scale: recording.scale)
        } else if onRecording == nil {
            setIntent(raga: key, scale: recorder.scale)
        }
    }

    /// Deletes `editor`'s raga: recordings and the Record screen that used it go back to singing freely.
    func deleteRaga(_ editor: RagaEditorTarget) {
        guard let key = editor.key else { return }
        useRagas(customRagas.delete(key: key))
        updateLibrary { $0.forgetRaga(ragaKey: key) }
        if recorder.ragaKey == key || UserDefaults.standard.string(forKey: Self.intentRagaKey) == key {
            UserDefaults.standard.removeObject(forKey: Self.intentRagaKey)
            UserDefaults.standard.removeObject(forKey: Self.intentScaleKey)
            recorder.ragaKey = nil
            recorder.scale = nil
        }
        recentRagas.removeAll { $0 == key }
        UserDefaults.standard.set(recentRagas, forKey: "recordingRecentRagas")
    }

    private func useRagas(_ ragas: CustomRagas) {
        store.saveRagas(ragas)
        Ragas.shared.useOwn(ragas: ragas)
        customRagas = ragas
        ragaEditor = nil
        if var d = detail {
            let (playing, position, updating) = (d.playing, d.position, d.updating)
            d = read(d.recording, track: d.track)
            d.playing = playing
            d.position = position
            d.updating = updating
            detail = d
        }
    }

    /// The Record screen's "External tanpura playing" switch, remembered for next time.
    private static let tanpuraKey = "recordingExternalTanpura"

    func setTanpura(_ playing: Bool) {
        guard !recorder.recording else { return }
        UserDefaults.standard.set(playing, forKey: Self.tanpuraKey)
        recorder.tanpura = playing
    }

    private static let rangeKey = "recordingPracticeRange"

    func setPracticeRange(_ range: PracticeRange) {
        guard !recorder.recording else { return }
        UserDefaults.standard.set(range.name, forKey: Self.rangeKey)
        recorder.practiceRange = range
    }

    private static func loadPracticeRange() -> PracticeRange {
        guard let name = UserDefaults.standard.string(forKey: rangeKey) else { return .madhya }
        return [PracticeRange.madhya, .mandraMadhya, .madhyaTara, .all].first { $0.name == name } ?? .madhya
    }

    /// The app left the screen: recording stops and keeps what it has; playback pauses.
    func onBackgrounded() {
        if recorder.recording { stopRecording() }
        pause()
    }

    // MARK: - Recording

    func allowMic() {
        Self.requestMic { granted in
            Task { @MainActor [weak self] in self?.micAllowed = granted }
        }
    }

    func startRecording() {
        guard active == nil, recorder.analysing == nil else { return }
        let id = UUID().uuidString.lowercased()
        let saHz = Shruti.shared.saHz(midi: Int32(recorder.saMidi), cents: Int32(recorder.saCents))
        let raga = recorder.ragaKey.flatMap { Ragas.shared.byKey(key: $0) }
        let r = Self.makeRecorder(deliver: Self.levelHandler(self), limit: Self.limitHandler(self))
        r.onPitch = Self.pitchHandler(self)
        do {
            #if DEBUG
            if let cents = syntheticSingerCents {
                try r.startSynthetic(
                    url: store.audioURL(id), saHz: saHz,
                    cents: cents, silentSeconds: recorder.tanpura ? TanpuraProfile.companion.LISTEN_SECONDS : 0)
            } else {
                try r.start(url: store.audioURL(id))
            }
            #else
            try r.start(url: store.audioURL(id))
            #endif
        } catch {
            _ = r.stop()
            store.deleteFiles(id)
            recorder.failed = true
            return
        }
        let monitor = RecordingPitchMonitor(
            sampleRate: Int32(r.sampleRate), saHz: saHz, raga: raga, tuning: tuning, strictness: strictness,
            practiceRange: recorder.practiceRange, model: NeuralPitchSupervisor.live)
        r.pitchMonitor = monitor
        recorder.swaraLines = monitor.swaraLines
        active = r
        recordingId = id
        recordingStarted = Int64(Date().timeIntervalSince1970 * 1000)
        recorder.recording = true
        recorder.seconds = 0
        recorder.level = 0
        recorder.failed = false
        UIApplication.shared.isIdleTimerDisabled = true
    }

    func stopRecording() {
        guard let r = active, let id = recordingId else { return }
        active = nil
        recordingId = nil
        UIApplication.shared.isIdleTimerDisabled = false
        let seconds = r.stop()
        recorder.recording = false
        recorder.level = 0
        guard seconds >= 0.5 else {
            store.deleteFiles(id)
            recorder.failed = true
            return
        }
        recorder.analysing = 0
        let created = recordingStarted
        let sa = (recorder.saMidi, recorder.saCents)
        let saHz = Shruti.shared.saHz(midi: Int32(sa.0), cents: Int32(sa.1))
        let tanpura = recorder.tanpura
        let url = store.audioURL(id)
        let store = self.store
        let progress = Self.progressHandler(self)
        Task.detached(priority: .userInitiated) {
            let track = try? RecordingDecoder.analyse(url: url, saHz: saHz, tanpura: tanpura, onProgress: progress)
            let saved: Bool
            if let track { saved = (try? store.writePitch(id, track)) != nil } else { saved = false }
            await MainActor.run { [weak self] in
                self?.onAnalysed(id: id, saved: saved, created: created, seconds: seconds, sa: sa, tanpura: tanpura)
            }
        }
    }

    private func onAnalysed(id: String, saved: Bool, created: Int64, seconds: Double, sa: (Int, Int), tanpura: Bool) {
        recorder.analysing = nil
        guard saved else {
            store.deleteFiles(id)
            recorder.failed = true
            return
        }
        let recording = Recording(
            id: id, createdMillis: created, durationSeconds: seconds, saMidi: Int32(sa.0), saCents: Int32(sa.1),
            ragaKey: recorder.ragaKey, customTitle: nil, analysisVersion: RecordingLibrary.companion.ANALYSIS_VERSION,
            externalTanpura: tanpura, scale: recorder.scale
        )
        updateLibrary { $0.add(recording: recording) }
        justRecorded = id
    }

    // Built outside the main actor: the recorder calls these on the audio thread.

    nonisolated private static func makeRecorder(
        deliver: @escaping @Sendable (Float, Double) -> Void, limit: @escaping @Sendable () -> Void
    ) -> Recorder {
        Recorder(maxSeconds: Double(RecordingLibrary.companion.MAX_SECONDS), onLevel: deliver, onLimit: limit)
    }

    nonisolated private static func levelHandler(_ model: RecordingsViewModel) -> @Sendable (Float, Double) -> Void {
        { [weak model] rms, seconds in
            Task { @MainActor in
                guard let model, model.recorder.recording else { return }
                model.recorder.level = rms
                model.recorder.seconds = seconds
            }
        }
    }

    nonisolated private static func limitHandler(_ model: RecordingsViewModel) -> @Sendable () -> Void {
        { [weak model] in Task { @MainActor in model?.stopRecording() } }
    }

    nonisolated private static func pitchHandler(_ model: RecordingsViewModel) -> @Sendable (SwaraReading?) -> Void {
        { [weak model] reading in
            let box = Handoff(reading)
            Task { @MainActor in
                guard let model, model.recorder.recording else { return }
                model.recorder.pitch = box.value
                if let monitor = model.active?.pitchMonitor {
                    model.recorder.trace = monitor.trace
                }
            }
        }
    }

    nonisolated private static func progressHandler(_ model: RecordingsViewModel) -> @Sendable (Double) -> Void {
        { [weak model] p in Task { @MainActor in if model?.recorder.analysing != nil { model?.recorder.analysing = p } } }
    }

    // MARK: - One recording

    func open(_ id: String) {
        guard let recording = library.get(id: id) else { detail = nil; return }
        if detail?.recording.id == id { return }
        releasePlayer()
        detail = read(recording, track: store.readPitch(id))
        if recording.needsAnalysis { reanalyse(id) }
    }

    /// Reads the swaras again from the saved audio: automatically when the
    /// recording predates the current analysis (docs/plan-swiftf0-upgrade.md),
    /// and from a debug-only button for tuning. The old pitch stays until the
    /// new one is ready, and stays if analysis fails.
    func reanalyse(_ id: String) {
        guard let recording = library.get(id: id), !reanalysing else { return }
        reanalysing = true
        if detail?.recording.id == id { detail?.updating = 0 }
        let url = store.audioURL(id)
        let store = self.store
        let saHz = recording.saHz
        let tanpura = recording.externalTanpura
        let progress = Self.updatingHandler(self, id: id)
        Task.detached(priority: .userInitiated) {
            let track = try? RecordingDecoder.analyse(url: url, saHz: saHz, tanpura: tanpura, onProgress: progress)
            let saved = track.map { (try? store.writePitch(id, $0)) != nil } ?? false
            await MainActor.run { [weak self] in self?.onReanalysed(id: id, tanpuraAtStart: tanpura, track: saved ? track : nil) }
        }
    }

    private func onReanalysed(id: String, tanpuraAtStart: Bool, track: PitchTrack?) {
        reanalysing = false
        let current = library.get(id: id)
        let settingsMatch = current != nil && current!.externalTanpura == tanpuraAtStart
        if track != nil && settingsMatch { updateLibrary { $0.analysed(id: id) } }
        guard var d = detail, d.recording.id == id, let latest = library.get(id: id) else { return }
        let playing = d.playing
        let position = d.position
        if let track, settingsMatch { d = read(latest, track: track) }
        d.playing = playing
        d.position = position
        d.updating = nil
        detail = d
    }

    nonisolated private static func updatingHandler(_ model: RecordingsViewModel, id: String) -> @Sendable (Double) -> Void {
        { [weak model] p in
            Task { @MainActor in
                guard let model, model.detail?.recording.id == id, model.detail?.updating != nil else { return }
                model.detail?.updating = p
            }
        }
    }

    func close(_ id: String) {
        guard detail?.recording.id == id else { return }
        releasePlayer()
        detail = nil
    }

    private func read(_ recording: Recording, track: PitchTrack?) -> RecordingDetailUI {
        let transcription = track.map {
            SwaraTranscriber.shared.transcribe(track: $0, recording: recording, tuning: tuning)
        } ?? Transcription(phrases: [])
        var ui = RecordingDetailUI(recording: recording, track: track, transcription: transcription,
                                   lane: shared.PitchLane.companion.forRecording(transcription: transcription, raga: recording.raga))
        if let track {
            ui.insights = RecordingInsights.shared.of(recording: recording, track: track, transcription: transcription, tuning: tuning, strictness: strictness)
        }
        if recording.externalTanpura, let track, let offer = TanpuraProfile.companion.from(track: track, listenSeconds: TanpuraProfile.companion.LISTEN_SECONDS)?.suggestedSa(currentSaHz: recording.saHz) {
            ui.tanpuraSa = (Int(truncating: offer.first ?? 0), Int(truncating: offer.second ?? 0))
        }
        return ui
    }

    func rename(_ id: String, _ title: String) { updateLibrary { $0.rename(id: id, title: title) } }

    func changeSa(_ id: String, midi: Int, cents: Int) {
        updateLibrary { $0.changeSa(id: id, midi: Int32(midi), cents: Int32(cents)) }
    }

    func changeRaga(_ id: String, _ key: String?) { updateLibrary { $0.changeRaga(id: id, ragaKey: key) } }

    /// The recording's tanpura switch: the pitch is read differently, so the audio is analysed again.
    func changeTanpura(_ id: String, _ playing: Bool) {
        updateLibrary { $0.changeTanpura(id: id, playing: playing) }
        reanalyse(id)
    }

    func exportWav(_ id: String) async -> URL? {
        guard let recording = library.get(id: id) else { return nil }
        let title = recording.title(dateLabel: RecordingText.dateLabel(recording.createdMillis))
        let safeName = String(title.prefix(40)).replacingOccurrences(of: "/", with: "-")
        let wavURL = FileManager.default.temporaryDirectory.appendingPathComponent("\(safeName)-\(id).wav")
        try? FileManager.default.removeItem(at: wavURL)
        let m4aURL = store.audioURL(id)
        return await Task.detached(priority: .userInitiated) {
            do {
                let inputFile = try AVAudioFile(forReading: m4aURL)
                let format = inputFile.processingFormat
                let wavSettings: [String: Any] = [
                    AVFormatIDKey: Int(kAudioFormatLinearPCM),
                    AVSampleRateKey: format.sampleRate,
                    AVNumberOfChannelsKey: 1,
                    AVLinearPCMBitDepthKey: 16,
                    AVLinearPCMIsFloatKey: false,
                    AVLinearPCMIsBigEndianKey: false,
                ]
                let outputFile = try AVAudioFile(forWriting: wavURL, settings: wavSettings)
                let chunk = AVAudioFrameCount(16_384)
                guard let buffer = AVAudioPCMBuffer(pcmFormat: format, frameCapacity: chunk) else { return nil }
                while inputFile.framePosition < inputFile.length {
                    try inputFile.read(into: buffer, frameCount: chunk)
                    try outputFile.write(from: buffer)
                }
                return wavURL
            } catch {
                return nil
            }
        }.value
    }

    func delete(_ id: String) {
        if playerFor == id { releasePlayer() }
        store.deleteFiles(id)
        updateLibrary { $0.delete(id: id) }
        if detail?.recording.id == id { detail = nil }
    }

    private func updateLibrary(_ transform: (RecordingLibrary) -> RecordingLibrary) {
        let next = transform(library)
        do {
            try store.save(next)
        } catch {
            return
        }
        library = next
        guard var d = detail, let updated = next.get(id: d.recording.id) else { return }
        if updated.saHz != d.recording.saHz || updated.ragaKey != d.recording.ragaKey || updated.externalTanpura != d.recording.externalTanpura
            || updated.scale != d.recording.scale {
            let playing = d.playing
            let position = d.position
            let updating = d.updating
            d = read(updated, track: d.track)
            d.playing = playing
            d.position = position
            d.updating = updating
        } else {
            d.recording = updated
        }
        detail = d
    }

    // MARK: - Playback

    func togglePlay() {
        if detail?.playing == true { pause() } else { play() }
    }

    private func play() {
        guard let d = detail else { return }
        let id = d.recording.id
        if playerFor != id {
            releasePlayer()
            do {
                try AVAudioSession.sharedInstance().setCategory(.playback, mode: .default)
                try AVAudioSession.sharedInstance().setActive(true)
                player = try AVAudioPlayer(contentsOf: store.audioURL(id))
                player?.prepareToPlay()
                playerFor = id
            } catch {
                return
            }
        }
        guard let player else { return }
        if d.position >= d.recording.durationSeconds - 0.1 { player.currentTime = 0 } else { player.currentTime = d.position }
        player.play()
        detail?.playing = true
        timer?.invalidate()
        timer = Timer.scheduledTimer(withTimeInterval: 0.05, repeats: true) { _ in
            Task { @MainActor [weak self] in self?.tick() }
        }
    }

    private func tick() {
        guard let player, detail != nil else { return }
        if player.isPlaying {
            detail?.position = player.currentTime
        } else {
            timer?.invalidate()
            detail?.playing = false
            detail?.position = detail?.recording.durationSeconds ?? 0
        }
    }

    private func pause() {
        player?.pause()
        timer?.invalidate()
        detail?.playing = false
    }

    /// Moves playback to [seconds] (tapping a swara or the trace, or the position slider).
    func seek(to seconds: Double) {
        guard let d = detail else { return }
        let clamped = min(max(0, seconds), d.recording.durationSeconds)
        if playerFor == d.recording.id { player?.currentTime = clamped }
        detail?.position = clamped
    }

    private func releasePlayer() {
        timer?.invalidate()
        timer = nil
        player?.stop()
        player = nil
        playerFor = nil
        detail?.playing = false
    }

    // MARK: - Permission

    private static func micAuthorized() -> Bool {
        if #available(iOS 17.0, *) { return AVAudioApplication.shared.recordPermission == .granted }
        return AVAudioSession.sharedInstance().recordPermission == .granted
    }

    private static func requestMic(_ completion: @escaping @Sendable (Bool) -> Void) {
        if #available(iOS 17.0, *) {
            AVAudioApplication.requestRecordPermission(completionHandler: completion)
        } else {
            AVAudioSession.sharedInstance().requestRecordPermission(completion)
        }
    }
}
