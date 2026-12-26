package com.pulsarrm.nativeplayer

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Pulsos de graves (bombo y bajo) de la señal que se está reproduciendo. Cada 20 ms guarda cuánto sobresale la energía por
 * debajo de ~140 Hz sobre su media reciente, junto con su instante de reproducción, para poder leerlo cuando ese instante
 * llega al altavoz (el audio se entrega a la salida por adelantado). Sin micrófono ni permisos.
 */
class BeatDetector {
    private var sampleRate = 0
    private var coefficient = 0.0
    private var low1 = 0.0
    private var low2 = 0.0
    private var sum = 0.0
    private var count = 0
    private var hop = 1
    private var average = 0.0
    private var hopStartUs = 0L

    private val times = LongArray(CAPACITY)
    private val levels = FloatArray(CAPACITY)
    // Sin cerrojos: escribe el hilo de audio y lee la interfaz; como mucho se pierde un pulso de un fotograma.
    @Volatile private var size = 0
    private var next = 0

    fun configure(rate: Int) {
        if (rate <= 0 || rate == sampleRate) return
        sampleRate = rate
        coefficient = 1.0 - exp(-2.0 * PI * CUTOFF_HZ / rate)
        hop = (rate / 50).coerceAtLeast(1)
        clear()
    }

    fun clear() {
        low1 = 0.0; low2 = 0.0; sum = 0.0; count = 0; average = 0.0; size = 0; next = 0
    }

    /** Añade una muestra mono; [timeUs] es su instante de reproducción. */
    fun add(sample: Float, timeUs: Long) {
        if (sampleRate == 0) return
        val x = if (sample.isFinite()) sample.toDouble() else 0.0
        low1 += coefficient * (x - low1)
        low2 += coefficient * (low1 - low2)
        if (count == 0) hopStartUs = timeUs
        sum += low2 * low2
        if (++count < hop) return
        val rms = sqrt(sum / count)
        sum = 0.0; count = 0
        val level = ((rms - average * 1.25 - FLOOR) / (average + FLOOR * 4)).coerceIn(0.0, 1.0).toFloat()
        average += AVERAGE_STEP * (rms - average)
        store(hopStartUs, level)
    }

    private fun store(timeUs: Long, level: Float) {
        times[next] = timeUs
        levels[next] = level
        next = (next + 1) % CAPACITY
        if (size < CAPACITY) size++
    }

    /** Pulso (0–1) alrededor del instante que está sonando. */
    fun levelAt(timeUs: Long): Float {
        var best = 0f
        for (i in 0 until size) if (times[i] in (timeUs - 40_000L)..(timeUs + 10_000L) && levels[i] > best) best = levels[i]
        return best
    }

    private companion object {
        const val CAPACITY = 1024          // ≈ 20 s
        const val CUTOFF_HZ = 140.0
        const val FLOOR = 0.004            // por debajo de esto no hay pulso (silencio o ruido)
        const val AVERAGE_STEP = 0.035     // ≈ 0,6 s con pasos de 20 ms
    }
}
