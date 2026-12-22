package com.pulsarrm.nativeplayer

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import org.junit.Assert.assertTrue
import org.junit.Test

class BeatDetectorTest {
    private val rate = 44_100

    private fun feed(seconds: Int, signal: (Double) -> Double): BeatDetector {
        val detector = BeatDetector().apply { configure(rate) }
        for (i in 0 until seconds * rate) detector.add(signal(i.toDouble() / rate).toFloat(), i * 1_000_000L / rate)
        return detector
    }

    /** Bombo a 120 BPM: un golpe de 60 Hz cada 0,5 s sobre una voz continua de 440 Hz. */
    private fun kick(t: Double): Double = 0.6 * exp(-(t % 0.5) * 30) * sin(2 * PI * 60 * t) + 0.2 * sin(2 * PI * 440 * t)

    @Test fun pulsesFallOnTheKickAndNotBetween() {
        val detector = feed(6, ::kick)
        for (beat in 6..10) {
            val at = beat * 500_000L
            val on = (0..6).maxOf { detector.levelAt(at + it * 10_000L) }
            val off = detector.levelAt(at + 300_000L)
            assertTrue("golpe en $at: $on", on > 0.3f)
            assertTrue("entre golpes: $off", off < 0.1f)
        }
    }

    @Test fun steadySoundAndSilenceDoNotPulse() {
        val steady = feed(4) { 0.4 * sin(2 * PI * 70 * it) }
        val silence = feed(4) { 0.0 }
        for (ms in 2_000..3_900 step 20) {
            assertTrue(steady.levelAt(ms * 1_000L) < 0.15f)
            assertTrue(silence.levelAt(ms * 1_000L) == 0f)
        }
    }

    @Test fun highPitchedContentDoesNotPulse() {
        val hats = feed(4) { 0.5 * exp(-(it % 0.25) * 60) * sin(2 * PI * 6_000 * it) }
        for (ms in 2_000..3_900 step 20) assertTrue(hats.levelAt(ms * 1_000L) < 0.15f)
    }
}
