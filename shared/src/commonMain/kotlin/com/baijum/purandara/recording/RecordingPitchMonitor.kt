package com.baijum.purandara.recording

import com.baijum.purandara.domain.Raga
import com.baijum.purandara.domain.Swara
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
import kotlin.math.log2

/** A pitch reading at a point in time, for the live trace. */
data class PitchPoint(val timeSeconds: Double, val centsFromSa: Double)

/** A raga swara's position on the trace, as a horizontal reference line. */
data class SwaraLine(val label: String, val cents: Double, val isSa: Boolean)

/** Which octaves the live trace shows. */
enum class PracticeRange {
    MADHYA,
    MANDRA_MADHYA,
    MADHYA_TARA,
    ALL,
    ;

    val lowCents: Double get() = when (this) {
        MADHYA, MADHYA_TARA -> -MARGIN
        MANDRA_MADHYA, ALL -> -OCTAVE - MARGIN
    }

    val highCents: Double get() = when (this) {
        MADHYA, MANDRA_MADHYA -> OCTAVE + MARGIN
        MADHYA_TARA, ALL -> 2 * OCTAVE + MARGIN
    }

    val octaves: List<Int> get() = when (this) {
        MADHYA -> listOf(0)
        MANDRA_MADHYA -> listOf(-1, 0)
        MADHYA_TARA -> listOf(0, 1)
        ALL -> listOf(-1, 0, 1)
    }

    companion object {
        private const val OCTAVE = 1200.0
        private const val MARGIN = 150.0
    }
}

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
    practiceRange: PracticeRange = PracticeRange.MADHYA,
    model: SwiftF0Model? = null,
) {
    constructor(sampleRate: Int, saHz: Double, raga: Raga?, tuning: Tuning, strictness: Strictness) :
        this(sampleRate, saHz, raga, tuning, strictness, PracticeRange.MADHYA, model = null)

    private val saHzStored = saHz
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
    private val tracePoints = ArrayDeque<PitchPoint>(TRACE_CAPACITY)

    var reading: SwaraReading? = null
        private set

    var trace: List<PitchPoint> = emptyList()
        private set

    val swaraLines: List<SwaraLine> = run {
        val swaras = raga?.swaras ?: listOf(Swara.S, Swara.P)
        val nonSa = swaras.filter { it.semitone != 0 }
        val lines = mutableListOf<SwaraLine>()
        for (oct in practiceRange.octaves) {
            val base = CENTS_PER_OCTAVE * oct
            lines.add(SwaraLine(octaveLabel("S", oct), base, true))
            for (s in nonSa) {
                val c = base + swaraCents(s, tuning)
                lines.add(SwaraLine(octaveLabel(s.symbol.take(1), oct), c, false))
            }
        }
        val topOct = practiceRange.octaves.last() + 1
        lines.add(SwaraLine(octaveLabel("S", topOct), CENTS_PER_OCTAVE * topOct, true))
        lines.sortedBy { it.cents }
    }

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
            if (time - lastValidTime > HOLD_SECONDS) {
                previousHz = null
                smoothing.clear()
                reading = null
            }
            return
        }
        val hz = arbitrator.arbitrate(yin, arbitrator.currentResult()).frequencyHz
        previousHz = hz
        if (smoothing.size == SMOOTHING_FRAMES) smoothing.removeFirst()
        smoothing.addLast(hz)
        val median = smoothing.sorted().let { it[it.size / 2] }

        val cents = CENTS_PER_OCTAVE * log2(median / saHzStored)
        while (tracePoints.isNotEmpty() && tracePoints.first().timeSeconds < time - TRACE_SECONDS) {
            tracePoints.removeFirst()
        }
        tracePoints.addLast(PitchPoint(time, cents))
        trace = tracePoints.toList()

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
        const val HOLD_SECONDS = 1.5
        const val SMOOTHING_FRAMES = 5
        const val CENTS_PER_OCTAVE = 1200.0
        const val TRACE_SECONDS = 10.0
        const val TRACE_CAPACITY = 1000

        fun swaraCents(swara: Swara, tuning: Tuning): Double = when (tuning) {
            Tuning.JUST -> CENTS_PER_OCTAVE * log2(swara.ratio)
            Tuning.EQUAL -> 100.0 * swara.semitone
        }

        fun octaveLabel(letter: String, octave: Int): String = when {
            octave < 0 -> letter + "̣"
            octave == 0 -> letter
            else -> letter + "′"
        }
    }
}
