package com.baijum.purandara.recording

import com.baijum.purandara.domain.Raga
import com.baijum.purandara.domain.Swara
import com.baijum.purandara.domain.Tuning
import com.baijum.purandara.pitch.VoiceSignals
import com.baijum.purandara.recording.RecordingTestTracks.SA_HZ
import com.baijum.purandara.singalong.PitchPipeline
import com.baijum.purandara.singalong.Strictness
import com.baijum.purandara.singalong.Zone
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecordingPitchMonitorTest {
    private val rate = 44_100

    private fun monitor(raga: Raga? = null) =
        RecordingPitchMonitor(rate, SA_HZ, raga, Tuning.JUST, Strictness.PRECISE)

    @Test fun silenceReturnsNull() {
        val m = monitor()
        m.feed(FloatArray(PitchPipeline.WINDOW_SIZE), PitchPipeline.WINDOW_SIZE)
        assertNull(m.reading)
    }

    @Test fun saSineReadsAsSa() {
        val m = monitor()
        val tone = VoiceSignals.voice(SA_HZ, 0.5, rate)
        m.feed(tone, tone.size)
        val r = m.reading
        assertNotNull(r, "should detect pitch in a Sa tone")
        assertEquals(Swara.S, r.swara)
        assertEquals(0, r.octave)
        assertEquals(Zone.IN_TUNE, r.zone)
    }

    @Test fun paReadsAsPa() {
        val m = monitor()
        val paHz = SA_HZ * Swara.P.ratio
        val tone = VoiceSignals.voice(paHz, 0.5, rate)
        m.feed(tone, tone.size)
        val r = m.reading
        assertNotNull(r)
        assertEquals(Swara.P, r.swara)
        assertTrue(abs(r.centsOff) < 20, "Pa should be close: ${r.centsOff}")
    }

    @Test fun variableChunkSizes() {
        val m = monitor()
        val tone = VoiceSignals.voice(SA_HZ, 0.5, rate)
        for (i in tone.indices step 512) {
            val n = minOf(512, tone.size - i)
            m.feed(tone.copyOfRange(i, i + n), n)
        }
        assertNotNull(m.reading, "should detect pitch with small chunks")
        assertEquals(Swara.S, m.reading!!.swara)
    }

    @Test fun ragaReportsInRaga() {
        val raga = Raga.MAYAMALAVAGOWLA
        val m = monitor(raga)
        val r2Hz = SA_HZ * Swara.R2.ratio
        val tone = VoiceSignals.voice(r2Hz, 0.5, rate)
        m.feed(tone, tone.size)
        val r = m.reading
        assertNotNull(r)
        assertTrue(!r.inRaga, "R2 is not in Mayamalavagowla (which has R1)")
    }

    @Test fun noRagaAllInRaga() {
        val m = monitor(raga = null)
        val r2Hz = SA_HZ * Swara.R2.ratio
        val tone = VoiceSignals.voice(r2Hz, 0.5, rate)
        m.feed(tone, tone.size)
        val r = m.reading
        assertNotNull(r)
        assertTrue(r.inRaga, "without a raga every position is in-raga")
    }

    @Test fun tracePopulatedOnDetection() {
        val m = monitor()
        val tone = VoiceSignals.voice(SA_HZ, 0.5, rate)
        m.feed(tone, tone.size)
        assertTrue(m.trace.isNotEmpty(), "trace should have points after feeding a tone")
        val cents = m.trace.map { it.centsFromSa }
        assertTrue(cents.all { abs(it) < 50 }, "Sa tone should produce trace near 0 cents: $cents")
    }

    @Test fun swaraLinesContainSa() {
        val m = monitor(raga = Raga.MAYAMALAVAGOWLA)
        val saLines = m.swaraLines.filter { it.isSa }
        assertEquals(2, saLines.size, "should have Sa and upper Sa")
        assertEquals(0.0, saLines.first().cents, "Sa should be at 0 cents")
        assertEquals(1200.0, saLines.last().cents, "upper Sa should be at 1200 cents")
    }

    @Test fun mandraMadhyaRangeHasThreeSas() {
        val m = RecordingPitchMonitor(rate, SA_HZ, Raga.MAYAMALAVAGOWLA, Tuning.JUST, Strictness.PRECISE,
            PracticeRange.MANDRA_MADHYA)
        val saLines = m.swaraLines.filter { it.isSa }
        assertEquals(3, saLines.size, "mandra+madhya should have 3 Sa lines")
        assertEquals(-1200.0, saLines[0].cents)
        assertEquals(0.0, saLines[1].cents)
        assertEquals(1200.0, saLines[2].cents)
    }
}
