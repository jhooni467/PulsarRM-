package com.pulsarrm.nativeplayer

/** Un fotograma de la pista de vídeo: instante de presentación y bytes que ocupa. */
data class VideoSample(val timeUs: Long, val size: Int, val keyFrame: Boolean)

/** Tramo del vídeo que se reproduce en bucle; el archivo no se modifica. */
data class VideoWindow(val startUs: Long, val endUs: Long?) {
    val isWholeFile: Boolean get() = startUs <= 0L && endUs == null
}

/**
 * «Segundos fantasma»: algunos vídeos empiezan con un tramo en el que no hay movimiento —la pista de vídeo empieza más tarde
 * que el archivo, o los primeros fotogramas son repeticiones casi vacías— y en bucle parecen una foto fija. La galería los
 * suele disimular; el reproductor los mostraba tal cual.
 */
object VideoTiming {
    private const val MIN_GHOST_US = 500_000L
    private const val TINY_BYTES = 160

    /**
     * [samples] son los primeros segundos de la pista, en orden de decodificación. [videoEndUs] es la duración de la pista de
     * vídeo y [fileDurationUs] la del archivo (puede ser mayor por el audio, que aquí no suena).
     */
    fun window(samples: List<VideoSample>, videoEndUs: Long, fileDurationUs: Long): VideoWindow {
        if (samples.isEmpty()) return VideoWindow(0L, null)
        val ordered = samples.sortedBy { it.timeUs }
        val first = ordered.first().timeUs.coerceAtLeast(0L)
        val sizes = ordered.map { it.size }.sorted()
        val tiny = maxOf(TINY_BYTES, sizes[sizes.size / 2] / 25)
        // Primer fotograma con movimiento real después del inicial.
        val moving = ordered.drop(1).firstOrNull { it.size > tiny }?.timeUs
        val ghost = moving != null && moving - first >= MIN_GHOST_US &&
            // Si casi todo el vídeo es así, es un vídeo quieto a propósito: no se toca.
            (videoEndUs <= 0L || moving < videoEndUs * 0.6)
        val start = if (ghost) moving!! else if (first >= MIN_GHOST_US) first else 0L
        val end = if (videoEndUs > 0L && fileDurationUs - videoEndUs >= MIN_GHOST_US && videoEndUs > start) videoEndUs else null
        return VideoWindow(start, end)
    }
}
