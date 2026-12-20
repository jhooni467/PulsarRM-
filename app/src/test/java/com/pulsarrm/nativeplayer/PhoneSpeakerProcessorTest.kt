package com.pulsarrm.nativeplayer

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas con señales sintéticas de la Expansión Speaker. Las comprobaciones numéricas equivalentes se han ejecutado en
 * tools/audio-eval contra la referencia en C; estas pruebas JUnit son la misma batería sobre el código Kotlin real.
 * Que pasen NO valida la calidad sonora: solo que el procesador es estable, neutro en volumen y reversible.
 */
class PhoneSpeakerProcessorTest {
    private val sampleRate = 44_100

    private fun processor(): PhoneSpeakerProcessor = PhoneSpeakerProcessor().also {
        it.configure(sampleRate)
        it.snapAmount(0.6)
    }

    private fun pinkish(seconds: Int, level: Double, seed: Int): DoubleArray {
        val random = Random(seed)
        val out = DoubleArray(seconds * sampleRate)
        var b0 = 0.0; var b1 = 0.0; var b2 = 0.0
        for (i in out.indices) {
            val white = random.nextDouble() * 2.0 - 1.0
            b0 = 0.99765 * b0 + white * 0.0990460
            b1 = 0.96300 * b1 + white * 0.2965164
            b2 = 0.57000 * b2 + white * 1.0526913
            out[i] = b0 + b1 + b2 + white * 0.1848
        }
        val base = rms(out, 0)
        for (i in out.indices) out[i] *= level / base
        return out
    }

    private fun rms(x: DoubleArray, from: Int): Double {
        var sum = 0.0
        for (i in from until x.size) sum += x[i] * x[i]
        return sqrt(sum / (x.size - from))
    }

    private fun db(x: Double) = 20.0 * log10(x.coerceAtLeast(1e-12))

    @Test
    fun inactiveProcessorReturnsInputUnchanged() {
        val p = processor()
        val x = pinkish(2, 0.1, 1)
        for (v in x) assertEquals(v, p.process(v, 0.6, false), 0.0)
        assertTrue(!p.isBusy(false))
    }

    @Test
    fun silenceStaysSilentAndFinite() {
        val p = processor()
        repeat(sampleRate) { assertEquals(0.0, p.process(0.0, 0.8, true), 0.0) }
    }

    @Test
    fun burstsAndClicksStayFinite() {
        val p = processor()
        val random = Random(7)
        repeat(6 * sampleRate) { i ->
            val x = if (i in 44_100..47_099) random.nextDouble() * 2 - 1 else if (i == 132_300) 1.0 else 0.0
            assertTrue(p.process(x, 1.0, true).isFinite())
        }
    }

    @Test
    fun loudnessOnNoiseIsNeutral() {
        val x = pinkish(6, 0.1, 3)
        val p = processor()
        val y = DoubleArray(x.size) { p.process(x[it], 0.6, true) }
        val change = db(rms(y, sampleRate)) - db(rms(x, sampleRate))
        assertTrue("el volumen cambió $change dB", change > -0.7 && change < 0.8)
    }

    @Test
    fun bassNoteGetsHarmonicsAndKeepsItsFundamental() {
        val p = processor()
        val n = 4 * sampleRate
        val x = DoubleArray(n) { 0.3 * sin(2.0 * PI * 80.0 * it / sampleRate) }
        val y = DoubleArray(n) { p.process(x[it], 0.6, true) }
        fun level(signal: DoubleArray, f: Double): Double {
            var re = 0.0; var im = 0.0
            for (i in sampleRate until n) {
                val phase = 2.0 * PI * f * i / sampleRate
                re += signal[i] * kotlin.math.cos(phase); im += signal[i] * sin(phase)
            }
            return db(sqrt(re * re + im * im) / (n - sampleRate))
        }
        assertTrue("fundamental perdida", level(y, 80.0) - level(x, 80.0) > -1.5)
        val h2 = level(y, 160.0) - level(y, 80.0)
        val h3 = level(y, 240.0) - level(y, 80.0)
        assertTrue("2.º armónico fuera de rango: $h2", h2 > -30 && h2 < -10)
        assertTrue("3.er armónico fuera de rango: $h3", h3 > -30 && h3 < -10)
    }

    @Test
    fun activationIsGradual() {
        val p = processor()
        val total = 4 * sampleRate
        var previousDelta = 0.0
        var maxStepOnset = 0.0
        var maxStepSteady = 0.0
        for (i in 0 until total) {
            val x = 0.3 * sin(2.0 * PI * 440.0 * i / sampleRate)
            val active = i >= sampleRate
            val delta = p.process(x, 0.6, active) - x
            val step = abs(delta - previousDelta)
            if (i in sampleRate until sampleRate + sampleRate / 4) maxStepOnset = maxOf(maxStepOnset, step)
            if (i >= 3 * sampleRate) maxStepSteady = maxOf(maxStepSteady, step)
            if (i < sampleRate) assertEquals("efecto antes de activarlo", 0.0, delta, 0.0)
            previousDelta = delta
        }
        assertTrue("clic al encender: $maxStepOnset frente a $maxStepSteady", maxStepOnset <= maxStepSteady * 1.05)
    }

    @Test
    fun worksAtOtherSampleRates() {
        for (rate in intArrayOf(22_050, 32_000, 48_000, 96_000)) {
            val p = PhoneSpeakerProcessor()
            p.configure(rate)
            p.snapAmount(0.7)
            repeat(2 * rate) { i ->
                val x = 0.3 * sin(2.0 * PI * 440.0 * i / rate) + 0.1 * sin(2.0 * PI * 90.0 * i / rate)
                val y = p.process(x, 0.7, true)
                assertTrue(y.isFinite() && abs(y) < 1.0)
            }
        }
    }
}
