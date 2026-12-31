package com.pulsarrm.nativeplayer

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.util.Log
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap

/** Lee los primeros segundos de la pista de vídeo (sin decodificar) para calcular el tramo útil. Llamar fuera del hilo principal. */
object VideoTimingReader {
    private const val SCAN_US = 15_000_000L
    private val cache = ConcurrentHashMap<String, VideoWindow>()

    fun window(context: Context, uri: Uri, key: String): VideoWindow = cache.getOrPut(key) {
        runCatching { read(context, uri) }
            .onFailure { Log.w("PulsarRM-Video", "No se pudieron leer los tiempos del vídeo", it) }
            .getOrDefault(VideoWindow(0L, null))
    }

    private fun read(context: Context, uri: Uri): VideoWindow {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            var videoTrack = -1
            var videoEnd = 0L
            var fileEnd = 0L
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val duration = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
                fileEnd = maxOf(fileEnd, duration)
                if (videoTrack < 0 && format.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                    videoTrack = i
                    videoEnd = duration
                }
            }
            if (videoTrack < 0) return VideoWindow(0L, null)
            extractor.selectTrack(videoTrack)
            val samples = ArrayList<VideoSample>()
            var buffer: ByteBuffer? = null
            while (samples.size < 1_200) {
                val time = extractor.sampleTime
                if (time < 0 || time > SCAN_US) break
                val size = if (Build.VERSION.SDK_INT >= 28) extractor.sampleSize.toInt() else {
                    val scratch = buffer ?: ByteBuffer.allocate(4 * 1024 * 1024).also { buffer = it }
                    extractor.readSampleData(scratch, 0)
                }
                samples += VideoSample(time, size, extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0)
                if (!extractor.advance()) break
            }
            return VideoTiming.window(samples, videoEnd, fileEnd)
        } finally {
            extractor.release()
        }
    }
}
