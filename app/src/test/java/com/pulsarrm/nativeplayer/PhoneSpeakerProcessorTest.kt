package com.pulsarrm.nativeplayer

import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas con señales sintéticas de la Expansión Speaker (anchura + profundidad sobre el lado, centro intacto).
 * Las comprobaciones sobre el procesador completo (mezclador, PCM16, frecuencias de muestreo, NaN, rampas) están en
 * tools/space-eval (battery.py) y se han ejecutado con este mismo código Kotlin. Que pasen NO valida la calidad sonora:
 * solo que el procesador es estable, no toca el centro, abre varias bandas y no sube el volumen de forma descontrolada.
 */
class PhoneSpeakerProcessorTest {
    private val sampleRate = 44_100

    private fun processor(): PhoneSpeakerProcessor = PhoneSpeakerProcessor().also {
        it.configure(sampleRate)
        it.snapAmount(0.6)
    }

    private fun db(x: Double) = 10.0 * log10(x.coerceAtLeast(1e-18))

    /** Energía media de la proyección de [x] sobre un tono (Goertzel simplificado), a partir de [from]. */
    private fun toneEnergy(x: DoubleArray, freq: Double, from: Int): Double {
        var c = 0.0; var s = 0.0
        for (i in from until x.size) {
            val w = 2.0 * PI * freq * i / sampleRate
            c += x[i] * kotlin.math.cos(w); s += x[i] * sin(w)
        }
        val n = (x.size - from).toDouble()
        return (c * c + s * s) / (n * n)
    }

    /** Centro con una voz (tono de 220 Hz y armónicos) y un lado con tonos repartidos por todo el espectro. */
    private fun mix(seconds: Int): Pair<DoubleArray, DoubleArray> {
        val n = seconds * sampleRate
        val mid = DoubleArray(n); val side = DoubleArray(n)
        val random = Random(7)
        for (i in 0 until n) {
            val t = i.toDouble() / sampleRate
            // Como en una mezcla real, el centro (voz, bajo, bombo) tiene contenido en todas las bandas y los lados (instrumentos,
            // percusión, sintetizadores, aire) se reparten por todo el espectro, más flojos que el centro.
            mid[i] = 0.30 * sin(2 * PI * 220 * t) + 0.15 * sin(2 * PI * 880 * t) + 0.03 * (random.nextDouble() - 0.5) +
                SIDE_TONES.sumOf { f -> 0.12 * sin(2 * PI * (f * 1.07) * t + 0.5) }
            side[i] = SIDE_TONES.sumOf { f -> 0.04 * sin(2 * PI * f * t + f) }
        }
        return mid to side
    }

    private fun run(p: PhoneSpeakerProcessor, mid: DoubleArray, side: DoubleArray, intensity: Double, active: Boolean = true): DoubleArray =
        DoubleArray(side.size) { p.processSide(mid[it], side[it], intensity, active) }

    @Test
    fun inactiveProcessorReturnsSideUnchanged() {
        val p = processor()
        val (mid, side) = mix(1)
        for (i in side.indices) assertEquals(side[i], p.processSide(mid[i], side[i], 0.6, false), 0.0)
        assertFalse(p.isBusy(false))
    }

    @Test
    fun silenceStaysSilentAndFinite() {
        val p = processor()
        repeat(sampleRate) { assertEquals(0.0, p.processSide(0.0, 0.0, 0.8, true), 0.0) }
    }

    @Test
    fun aMonoRecordingIsLeftAlone() {
        // Sin lado no hay nada que ensanchar ni de lo que difundir: la salida es exactamente la entrada (sin pseudo-estéreo).
        val p = processor()
        val (mid, _) = mix(2)
        for (v in mid) assertEquals(0.0, p.processSide(v, 0.0, 1.0, true), 0.0)
    }

    @Test
    fun zeroIntensityChangesNothing() {
        val p = processor()
        val (mid, side) = mix(2)
        val out = run(p, mid, side, 0.0)
        for (i in side.indices) assertEquals(side[i], out[i], 1e-12)
    }

    private fun gainAt(frequency: Double, out: DoubleArray, side: DoubleArray) =
        db(toneEnergy(out, frequency, 3 * sampleRate)) - db(toneEnergy(side, frequency, 3 * sampleRate))

    @Test
    fun widensTheBodyOfTheMixWithoutSharpeningTheTreble() {
        val p = processor()
        val (mid, side) = mix(6)
        val out = run(p, mid, side, 1.0)
        for (f in doubleArrayOf(800.0, 2_000.0)) {
            val gain = gainAt(f, out, side)
            assertTrue("a $f Hz solo ${"%.1f".format(gain)} dB", gain > 2.0)
            assertTrue("a $f Hz demasiado: ${"%.1f".format(gain)} dB", gain < 8.5)
        }
        // Los agudos no se realzan: nada de sonido afilado.
        assertTrue("8 kHz: ${gainAt(8_000.0, out, side)}", gainAt(8_000.0, out, side) < 0.5)
        assertTrue(gainAt(4_500.0, out, side) < gainAt(800.0, out, side))
    }

    @Test
    fun theEnergyGrowthStaysBounded() {
        val p = processor()
        val (mid, side) = mix(6)
        val out = run(p, mid, side, 1.0)
        val from = 3 * sampleRate
        fun energy(x: DoubleArray) = (from until x.size).sumOf { x[it] * x[it] }
        val before = energy(mid) + energy(side)
        val after = energy(mid) + energy(out)
        val growthDb = db(after) - db(before)
        assertTrue("energía total +${"%.2f".format(growthDb)} dB", growthDb < 2.0)
    }

    @Test
    fun fadesInAndOutWithoutJumps() {
        val p = processor()
        val (mid, side) = mix(3)
        val out = run(p, mid, side, 1.0)
        // Al principio (activación gradual) lo añadido es mucho menor que en régimen.
        fun added(from: Int, to: Int) = sqrt((from until to).sumOf { (out[it] - side[it]).let { d -> d * d } } / (to - from))
        assertTrue(added(0, 441) < 0.25 * added(2 * sampleRate, 3 * sampleRate))
        // Al desactivar vuelve a la señal original y deja de estar ocupado.
        val off = run(p, mid, side, 1.0, active = false)
        for (i in side.size - 100 until side.size) assertEquals(side[i], off[i], 1e-9)
        assertFalse(p.isBusy(false))
    }

    @Test
    fun staysFiniteAtEverySupportedSampleRate() {
        for (rate in intArrayOf(8_000, 16_000, 22_050, 32_000, 44_100, 48_000, 96_000)) {
            val p = PhoneSpeakerProcessor()
            p.configure(rate)
            val random = Random(rate)
            repeat(rate * 2) {
                val v = processorInput(random)
                assertTrue(p.processSide(v, processorInput(random), 1.0, true).isFinite())
            }
        }
    }

    private fun processorInput(random: Random) = (random.nextDouble() * 2.0 - 1.0) * 0.5

    private companion object {
        val SIDE_TONES = doubleArrayOf(300.0, 800.0, 2_000.0, 4_500.0, 8_000.0)
    }
}
