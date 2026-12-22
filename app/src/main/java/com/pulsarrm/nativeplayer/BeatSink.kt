package com.pulsarrm.nativeplayer

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Canal entre la salida de audio y el fondo del reproductor grande (mismo proceso). */
object BeatBus {
    val detector = BeatDetector()
    @Volatile private var positionUs = Long.MIN_VALUE
    @Volatile private var positionAtNanos = 0L
    @Volatile private var requestedAtNanos = 0L

    /** El fondo visible lo llama en cada fotograma; si deja de hacerlo, se deja de analizar en medio segundo. */
    fun request() { requestedAtNanos = System.nanoTime() }
    internal val wanted: Boolean get() = requestedAtNanos != 0L && System.nanoTime() - requestedAtNanos < 500_000_000L

    internal fun publishPosition(us: Long) {
        positionUs = us
        positionAtNanos = System.nanoTime()
    }

    /** Pulso de lo que suena ahora mismo. */
    fun level(): Float {
        val base = positionUs
        if (base == Long.MIN_VALUE) return 0f
        val elapsed = (System.nanoTime() - positionAtNanos) / 1_000L
        if (elapsed > 300_000L) return 0f // sin avance reciente: en pausa
        return detector.levelAt(base + elapsed)
    }
}

/**
 * Observa (sin modificar) el audio que recibe la salida. Los instantes de cada bloque y la posición de reproducción usan el
 * mismo reloj, así que el pulso coincide con lo que se oye aunque el audio se entregue por adelantado.
 */
@UnstableApi
class BeatSink(sink: AudioSink) : ForwardingAudioSink(sink) {
    private var encoding = 0
    private var channels = 0
    private var rate = 0
    private var lastTimeUs = Long.MIN_VALUE

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        encoding = inputFormat.pcmEncoding
        channels = inputFormat.channelCount
        rate = inputFormat.sampleRate
        BeatBus.detector.configure(rate)
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        // La salida puede pedir el mismo bloque varias veces: se analiza una sola.
        if (presentationTimeUs != lastTimeUs && BeatBus.wanted) {
            lastTimeUs = presentationTimeUs
            analyze(buffer, presentationTimeUs)
        }
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val position = super.getCurrentPositionUs(sourceEnded)
        if (position != AudioSink.CURRENT_POSITION_NOT_SET) BeatBus.publishPosition(position)
        return position
    }

    override fun flush() {
        lastTimeUs = Long.MIN_VALUE
        BeatBus.detector.clear()
        super.flush()
    }

    private fun analyze(buffer: ByteBuffer, timeUs: Long) {
        val bytes = when (encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_FLOAT -> 4
            else -> return
        }
        if (channels <= 0 || rate <= 0) return
        // Copia de la vista: no se mueve la posición del bloque original.
        val data = buffer.duplicate().order(ByteOrder.nativeOrder())
        val frames = data.remaining() / (bytes * channels)
        for (frame in 0 until frames) {
            var mono = 0f
            for (channel in 0 until channels) {
                mono += if (bytes == 2) data.getShort() / 32768f else data.getFloat()
            }
            BeatBus.detector.add(mono / channels, timeUs + frame * 1_000_000L / rate)
        }
    }
}
