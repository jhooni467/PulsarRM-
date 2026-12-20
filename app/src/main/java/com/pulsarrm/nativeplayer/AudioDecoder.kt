package com.pulsarrm.nativeplayer

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import java.nio.ByteOrder

class DecodedAudio(val samples: FloatArray, val sampleRate: Int)

/** Decodifica en el dispositivo un fragmento de audio local a PCM mono, sin subir archivos. */
object AudioDecoder {
    private const val TAG = "PulsarAnalysis"
    private const val MAX_SECONDS = 45
    private const val TIMEOUT_US = 10_000L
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
            val chunks = ArrayList<FloatArray>()
            var collectedFrames = 0
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val startedAt = System.currentTimeMillis()

            while (!outputDone && collectedFrames < MAX_SECONDS * sampleRate) {
                if (!shouldContinue() || System.currentTimeMillis() - startedAt > MAX_WALL_MS) return null
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inIndex >= 0) {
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
                        val mono = toMono(outBuffer, channels, floatPcm)
                        chunks.add(mono)
                        collectedFrames += mono.size
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val out = codec.outputFormat
                    if (out.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = out.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    if (out.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    floatPcm = out.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        out.getInteger(MediaFormat.KEY_PCM_ENCODING) == android.media.AudioFormat.ENCODING_PCM_FLOAT
                }
            }
            if (collectedFrames == 0) return null
            val all = FloatArray(collectedFrames)
            var offset = 0
            for (chunk in chunks) {
                System.arraycopy(chunk, 0, all, offset, chunk.size)
                offset += chunk.size
            }
            return DecodedAudio(AudioFeatures.decimate(all, sampleRate), minOf(sampleRate, AudioFeatures.TARGET_RATE))
        } catch (error: Exception) {
            Log.w(TAG, "No se pudo decodificar ${uri}", error)
            return null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun toMono(buffer: java.nio.ByteBuffer, channels: Int, floatPcm: Boolean): FloatArray {
        val ch = if (channels < 1) 1 else channels
        return if (floatPcm) {
            val floats = buffer.asFloatBuffer()
            val frames = floats.remaining() / ch
            FloatArray(frames) { frame ->
                var sum = 0f
                for (channel in 0 until ch) sum += floats.get(frame * ch + channel)
                sum / ch
            }
        } else {
            val shorts = buffer.asShortBuffer()
            val frames = shorts.remaining() / ch
            FloatArray(frames) { frame ->
                var sum = 0
                for (channel in 0 until ch) sum += shorts.get(frame * ch + channel).toInt()
                sum / (ch * 32768f)
            }
        }
    }
}
