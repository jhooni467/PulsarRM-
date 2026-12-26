package com.pulsarrm.nativeplayer

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import java.nio.ByteOrder

/** Decodifica en el dispositivo un fragmento de audio local a PCM mono, sin subir archivos. */
object AudioDecoder {
    private const val TAG = "PulsarAnalysis"
    private const val MAX_SECONDS = 30 // suficiente para tempo y energía
    private const val TIMEOUT_US = 4_000L
    private const val MAX_WALL_MS = 25_000L

    fun decodeSegment(context: Context, uri: Uri, durationMs: Long, shouldContinue: () -> Boolean): DecodedAudio? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(i)
                val mime = candidate.getString(MediaFormat.KEY_MIME)
                if (mime != null && mime.startsWith("audio/")) {
                    trackIndex = i
                    format = candidate
                    break
                }
            }
            if (trackIndex < 0 || format == null) return null
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            extractor.selectTrack(trackIndex)
            if (durationMs > 75_000L) extractor.seekTo(durationMs * 300L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var floatPcm = false
            // Se reduce a la frecuencia de análisis mientras se decodifica: no se guarda el audio completo en memoria.
            var reducer = MonoReducer(sampleRate, MAX_SECONDS)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val startedAt = System.currentTimeMillis()

            while (!outputDone && !reducer.full) {
                if (!shouldContinue() || System.currentTimeMillis() - startedAt > MAX_WALL_MS) return null
                while (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(0L)
                    if (inIndex < 0) break
                    run {
                        val inBuffer = codec.getInputBuffer(inIndex)
                        val size = if (inBuffer != null) extractor.readSampleData(inBuffer, 0) else -1
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIndex = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                if (outIndex >= 0) {
                    val outBuffer = codec.getOutputBuffer(outIndex)
                    if (outBuffer != null && info.size > 0) {
                        outBuffer.position(info.offset)
                        outBuffer.limit(info.offset + info.size)
                        outBuffer.order(ByteOrder.LITTLE_ENDIAN)
                        reducer.add(outBuffer, channels, floatPcm)
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val out = codec.outputFormat
                    if (out.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        val rate = out.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (rate != sampleRate) { sampleRate = rate; reducer = MonoReducer(rate, MAX_SECONDS) }
                    }
                    if (out.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    floatPcm = out.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        out.getInteger(MediaFormat.KEY_PCM_ENCODING) == android.media.AudioFormat.ENCODING_PCM_FLOAT
                }
            }
            return reducer.result()
        } catch (error: Exception) {
            Log.w(TAG, "No se pudo decodificar ${uri}", error)
            return null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }
}
