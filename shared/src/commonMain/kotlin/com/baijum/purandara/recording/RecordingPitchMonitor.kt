package com.baijum.purandara.recording

import com.baijum.purandara.domain.Raga
import com.baijum.purandara.domain.Tuning
import com.baijum.purandara.pitch.NeuralArbitrator
import com.baijum.purandara.pitch.PitchDetector
import com.baijum.purandara.pitch.SwiftF0
import com.baijum.purandara.pitch.SwiftF0Live
import com.baijum.purandara.pitch.SwiftF0Model
import com.baijum.purandara.singalong.PitchFrame
import com.baijum.purandara.singalong.PitchPipeline
import com.baijum.purandara.singalong.Strictness
import com.baijum.purandara.singalong.SwaraMapper
import com.baijum.purandara.singalong.SwaraReading

/**
 * Live pitch-to-swara monitor for the recording screen. Uses YIN with a
 * relaxed threshold (the recording mic runs in measurement mode without
 * gain control, so the signal is weaker) plus SwiftF0 when a [model] is
 * provided. Holds the last reading for [HOLD_SECONDS] to avoid flicker.
 *
 * Not thread-safe: call [feed] from one thread only.
 */
class RecordingPitchMonitor(
    private val sampleRate: Int,
    saHz: Double,
    raga: Raga?,
    tuning: Tuning,
    strictness: Strictness,
    model: SwiftF0Model? = null,
) {
    constructor(sampleRate: Int, saHz: Double, raga: Raga?, tuning: Tuning, strictness: Strictness) :
        this(sampleRate, saHz, raga, tuning, strictness, model = null)

    private val detector = PitchDetector(silenceThreshold = SILENCE_RMS)
    private val arbitrator = NeuralArbitrator(NeuralArbitrator.SUPERVISOR_INTERVAL, octaveOnly = true)
    private val smoothing = ArrayDeque<Double>(SMOOTHING_FRAMES)
    private val neural = SwiftF0Live(sampleRate).also { it.range = SwiftF0.range(saHz) }
    private val modelRef = model
    private val mapper = SwaraMapper(saHz, raga, tuning, strictness)
    private val window = FloatArray(PitchPipeline.WINDOW_SIZE)
    private val hop = FloatArray(PitchPipeline.HOP_SIZE)
    private var windowFilled = 0
    private var hopFilled = 0
    private var sampleCount = 0L
    private var previousHz: Double? = null
    private var lastValidTime = 0.0

    var reading: SwaraReading? = null
        private set

    fun feed(samples: FloatArray, count: Int) {
        var offset = 0
        while (offset < count) {
            if (windowFilled < PitchPipeline.WINDOW_SIZE) {
                val take = minOf(PitchPipeline.WINDOW_SIZE - windowFilled, count - offset)
                samples.copyInto(window, windowFilled, offset, offset + take)
                windowFilled += take
                offset += take
                if (windowFilled == PitchPipeline.WINDOW_SIZE) {
                    sampleCount += PitchPipeline.WINDOW_SIZE
                    processWindow()
                }
            } else {
                val take = minOf(PitchPipeline.HOP_SIZE - hopFilled, count - offset)
                samples.copyInto(hop, hopFilled, offset, offset + take)
                hopFilled += take
                offset += take
                if (hopFilled == PitchPipeline.HOP_SIZE) {
                    window.copyInto(window, 0, PitchPipeline.HOP_SIZE, PitchPipeline.WINDOW_SIZE)
                    hop.copyInto(window, PitchPipeline.WINDOW_SIZE - PitchPipeline.HOP_SIZE, 0, PitchPipeline.HOP_SIZE)
                    hopFilled = 0
                    sampleCount += PitchPipeline.HOP_SIZE
                    processWindow()
                }
            }
        }
    }

    private fun processWindow() {
        neural.push(window, window.size - PitchPipeline.HOP_SIZE, PitchPipeline.HOP_SIZE)
        if (arbitrator.shouldRunInference() && !arbitrator.isDisabledByFailures) consult()

        val time = sampleCount.toDouble() / sampleRate
        val yin = detector.detect(window, sampleRate, threshold = YIN_THRESHOLD, previousFrequency = previousHz)
        if (yin == null) {
            previousHz = null
            smoothing.clear()
            if (time - lastValidTime > HOLD_SECONDS) reading = null
            return
        }
        val hz = arbitrator.arbitrate(yin, arbitrator.currentResult()).frequencyHz
        previousHz = hz
        if (smoothing.size == SMOOTHING_FRAMES) smoothing.removeFirst()
        smoothing.addLast(hz)
        val median = smoothing.sorted().let { it[it.size / 2] }

        val detected = mapper.read(median)
        if (detected != null) {
            reading = detected
            lastValidTime = time
        } else if (time - lastValidTime > HOLD_SECONDS) {
            reading = null
        }
    }

    private fun consult() {
        val m = modelRef ?: return
        val input = neural.input() ?: return
        val output = m.run(input, neural.range)
        if (output == null) {
            arbitrator.onInferenceFailure()
            return
        }
        val result = neural.read(input, output)
        if (result != null) arbitrator.onInferenceResult(result) else arbitrator.onNoPitch()
    }

    private companion object {
        const val YIN_THRESHOLD = 0.30
        const val SILENCE_RMS = 0.005f
        const val HOLD_SECONDS = 0.3
        const val SMOOTHING_FRAMES = 5
    }
}
