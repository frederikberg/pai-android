package com.frederikberg.pai.kit.dictation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The vectors every client's silence gate is held to (the web app's, the iPhone app's and the desktop
 * tool's suites carry the same ones): 100 ms frames at 16 kHz, auto mode unless noted. After V1 the floor
 * sits near -75 dBFS, so open is -67, close -70 and a loud onset -57.
 */
class SilenceGateTest {
    private class Run(
        settings: SilenceGateSettings = SilenceGateSettings(),
    ) {
        val gate = SilenceGate(settings).also { it.setAllowed(true) }
        var offset = 0
        val sent = mutableListOf<SilenceGate.Frame>()
        val silenceAt = mutableListOf<Int>()

        fun feed(
            db: Double,
            count: Int,
        ) = repeat(count) {
            apply(gate.push(offset, samples(db)))
            offset += FRAME
        }

        fun apply(output: SilenceGate.Output) {
            sent += output.send
            output.silenceAt?.let { silenceAt += it }
        }
    }

    @Test
    fun v1QuietAfterSpeechWithholdsAtEightSeconds() {
        val run = Run()
        run.feed(-40.0, 30)
        run.feed(-75.0, 30)
        assertFalse(run.gate.isWithholding)
        run.feed(-75.0, 30)
        assertEquals(listOf(128_000), run.silenceAt)
        assertEquals(128_000, run.sent.last().endOffset)
        assertEquals(80, run.sent.size)
    }

    @Test
    fun v2SpeechAfterWithholdingSendsTheLastSecondFirst() {
        val run = Run()
        run.feed(-40.0, 30)
        run.feed(-75.0, 90)
        val before = run.sent.size
        run.feed(-40.0, 1)
        assertFalse(run.gate.isWithholding)
        val resumed = run.sent.drop(before)
        assertEquals(10, resumed.size)
        assertEquals(177_600, resumed.first().offset)
        assertEquals(193_600, resumed.last().endOffset)
        run.feed(-40.0, 1)
        assertEquals(193_600, run.sent.last().offset)
        assertEquals(listOf(SampleRange(128_000, 177_600)), run.gate.withheldRanges)
    }

    @Test
    fun v3BriefNoiseBelowOnsetDoesNotResume() {
        val run = Run()
        run.feed(-40.0, 30)
        run.feed(-75.0, 60)
        val before = run.sent.size
        run.feed(-58.0, 1)
        run.feed(-75.0, 5)
        assertTrue(run.gate.isWithholding)
        assertEquals(before, run.sent.size)
    }

    @Test
    fun speechFarBelowTheOldClampResumesInAQuietRoom() {
        val run = Run()
        run.feed(-95.0, 120)
        assertTrue(run.gate.isWithholding)
        run.feed(-70.0, 2)
        assertFalse(run.gate.isWithholding)
    }

    @Test
    fun v4LoudFrameResumesImmediately() {
        val run = Run()
        run.feed(-40.0, 30)
        run.feed(-75.0, 60)
        assertTrue(run.gate.isWithholding)
        run.feed(-48.0, 1)
        assertFalse(run.gate.isWithholding)
    }

    @Test
    fun v5ManualThreshold() {
        val run = Run(SilenceGateSettings(enabled = true, mode = SilenceGateMode.Manual, manualThresholdDb = -45))
        run.feed(-50.0, 60)
        assertEquals(listOf(80_000), run.silenceAt)
        run.feed(-44.0, 1)
        assertTrue(run.gate.isWithholding)
        run.feed(-44.0, 1)
        assertFalse(run.gate.isWithholding)
    }

    @Test
    fun v6LoudRoomNeverWithholds() {
        val run = Run()
        run.feed(-45.0, 150)
        assertTrue(run.silenceAt.isEmpty())
        assertEquals(150, run.sent.size)
    }

    @Test
    fun v7DisallowedResumesAndSendsTheRing() {
        val run = Run()
        run.feed(-40.0, 30)
        run.feed(-75.0, 70)
        val before = run.sent.size
        run.apply(run.gate.setAllowed(false))
        assertFalse(run.gate.isWithholding)
        assertEquals(10, run.sent.size - before)
        assertEquals(160_000, run.sent.last().endOffset)
    }

    private companion object {
        const val FRAME = 1600

        /** A frame whose RMS sits at [db] dBFS. */
        fun samples(db: Double): ShortArray {
            val amplitude = (32768 * 10.0.pow(db / 20)).roundToInt().toShort()
            return ShortArray(FRAME) { if (it % 2 == 0) amplitude else (-amplitude).toShort() }
        }
    }
}
