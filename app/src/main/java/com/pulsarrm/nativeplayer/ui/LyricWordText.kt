package com.pulsarrm.nativeplayer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos

/**
 * Interpola el reloj de reproducción entre las actualizaciones del MediaController.
 * Solo las líneas visibles leen este reloj; el índice activo se deriva aparte para no desplazar
 * la lista en cada fotograma.
 */
@Composable
fun rememberLyricClock(
    positionMs: Long,
    offsetMs: Long,
    playing: Boolean,
    smooth: Boolean
): State<Long> {
    val time = remember { mutableLongStateOf(0L) }
    LaunchedEffect(positionMs, offsetMs, playing, smooth) {
        val base = (positionMs + offsetMs).coerceAtLeast(0L)
        time.longValue = base
        if (!playing || !smooth) return@LaunchedEffect
        val startNanos = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            time.longValue = base + (now - startNanos) / 1_000_000L
        }
    }
    return time
}
