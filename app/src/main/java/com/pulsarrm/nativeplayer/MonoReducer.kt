package com.pulsarrm.nativeplayer

import java.nio.ByteBuffer

class DecodedAudio(val samples: FloatArray, val sampleRate: Int)

/**
 * Mezcla a mono y reduce a la frecuencia de análisis por promedio de bloques (como [AudioFeatures.decimate]) a medida que
 * llegan los datos, sin reservar el audio completo ni crear un arreglo por bloque decodificado.
 */
class MonoReducer(sampleRate: Int, seconds: Int) {
    private val outRate = minOf(sampleRate, AudioFeatures.TARGET_RATE)
    private val ratio = if (outRate > 0) sampleRate.toDouble() / outRate else 1.0
    private val out = FloatArray((outRate * seconds).coerceAtLeast(0))
    private var size = 0
    private var frame = 0L
    private var sum = 0f
    private var count = 0
    private var shorts = ShortArray(0)
    private var floats = FloatArray(0)

    val full: Boolean get() = size >= out.size

    private fun push(mono: Float) {
        sum += mono
        count++
        // Mismos cortes de bloque que AudioFeatures.decimate: el bloque i termina en floor((i + 1) • razón).
        if (++frame >= ((size + 1) * ratio).toLong()) {
            if (size < out.size) out[size++] = sum / count
            sum = 0f; count = 0
        }
    }

    /** [buffer] debe venir en orden little-endian, como lo entrega MediaCodec. */
    fun add(buffer: ByteBuffer, channels: Int, floatPcm: Boolean) {
        val ch = channels.coerceAtLeast(1)
        if (floatPcm) {
            val view = buffer.asFloatBuffer()
            val n = view.remaining() / ch * ch
            if (floats.size < n) floats = FloatArray(n)
            view.get(floats, 0, n)
            var i = 0
            while (i < n && !full) {
                var mono = 0f
                for (c in 0 until ch) mono += floats[i + c]
                push(mono / ch); i += ch
            }
        } else {
            val view = buffer.asShortBuffer()
            val n = view.remaining() / ch * ch
            if (shorts.size < n) shorts = ShortArray(n)
            view.get(shorts, 0, n)
            val scale = 1f / (ch * 32768f)
            var i = 0
            while (i < n && !full) {
                var mono = 0
                for (c in 0 until ch) mono += shorts[i + c]
                push(mono * scale); i += ch
            }
        }
    }

    fun result(): DecodedAudio? = if (size == 0) null else DecodedAudio(out.copyOf(size), outRate)
}
