package com.pulsarrm.nativeplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsarrm.nativeplayer.PlayerViewModel
import com.pulsarrm.nativeplayer.tr

private fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/** Una forma de barra por estilo de reproductor; la posición y el toque funcionan igual en todas. */
enum class ProgressStyle {
    CAPSULE, // Expandido: cápsula con marcador vertical
    SOLID,   // Native: barra gruesa sin marcador, crece al arrastrar
    KNOB     // Original: pista alta con degradado y perilla redonda grande
}

/**
 * Barra de progreso clásica de Pulsar RM: cápsula larga, marcador vertical redondeado del color de acento y los tiempos
 * debajo. La posición se lee en cada fotograma del MediaController, que la calcula localmente desde la última actualización
 * del reproductor (sin preguntar al motor de audio), así que avanza de forma continua y no se desvía. Solo se redibuja la
 * barra; la pantalla no se recompone.
 */
@Composable
fun FluidProgress(vm: PlayerViewModel, accent: Color, modifier: Modifier = Modifier, style: ProgressStyle = ProgressStyle.CAPSULE) {
    val scheme = MaterialTheme.colorScheme
    val frame = remember { mutableLongStateOf(0L) }
    val drag = remember { mutableFloatStateOf(-1f) }
    LaunchedEffect(vm.isPlaying) {
        while (vm.isPlaying) withFrameNanos { frame.longValue = it }
    }
    val duration = vm.durationMs
    fun fraction(): Float {
        frame.longValue // vuelve a calcular en cada fotograma mientras suena
        val d = drag.floatValue
        return if (d >= 0f) d else if (duration > 0) (vm.livePosition().toFloat() / duration).coerceIn(0f, 1f) else 0f
    }
    val seconds by remember(duration, vm.currentTrack?.id) { derivedStateOf { (fraction() * duration).toLong() / 1000 } }
    val inactive = scheme.onSurfaceVariant.copy(alpha = 0.26f)

    Column(modifier.fillMaxWidth()) {
        Canvas(
            Modifier.fillMaxWidth().height(36.dp).graphicsLayer()
                .semantics {
                    contentDescription = tr("Posición de la canción")
                    progressBarRangeInfo = ProgressBarRangeInfo(seconds * 1000f, 0f..duration.coerceAtLeast(1L).toFloat())
                    setProgress { value -> vm.seekTo(value.toLong()); true }
                }
                .pointerInput(duration) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        drag.floatValue = (down.position.x / size.width).coerceIn(0f, 1f)
                        var released = false
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) { released = true; break }
                            drag.floatValue = (change.position.x / size.width).coerceIn(0f, 1f)
                            change.consume()
                        }
                        // Solo se salta al soltar; un gesto cancelado no mueve la canción.
                        if (released && duration > 0) vm.seekTo((drag.floatValue * duration).toLong())
                        drag.floatValue = -1f
                    }
                }
        ) {
            val dragging = drag.floatValue >= 0f
            when (style) {
                ProgressStyle.SOLID -> {
                    val height = (if (dragging) 20.dp else 12.dp).toPx()
                    val top = (size.height - height) / 2
                    val round = CornerRadius(height / 2)
                    drawRoundRect(inactive, Offset(0f, top), Size(size.width, height), round)
                    val filled = (fraction() * size.width).coerceAtLeast(height)
                    drawRoundRect(accent, Offset(0f, top), Size(filled, height), round)
                }
                ProgressStyle.KNOB -> {
                    val height = 16.dp.toPx()
                    val radius = (if (dragging) 16.dp else 13.dp).toPx()
                    val x = radius + fraction() * (size.width - radius * 2)
                    val top = (size.height - height) / 2
                    val round = CornerRadius(height / 2)
                    drawRoundRect(inactive, Offset(0f, top), Size(size.width, height), round)
                    drawRoundRect(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.55f), accent), 0f, x.coerceAtLeast(1f)), Offset(0f, top), Size(x, height), round)
                    drawCircle(accent.copy(alpha = 0.28f), radius + 4.dp.toPx(), Offset(x, size.height / 2))
                    drawCircle(Color.White, radius, Offset(x, size.height / 2))
                    drawCircle(accent, radius * 0.45f, Offset(x, size.height / 2))
                }
                ProgressStyle.CAPSULE -> {
                val f = fraction()
                val track = 14.dp.toPx()
                val gap = 7.dp.toPx()
                val thumbWidth = 4.5.dp.toPx()
                val thumbHeight = (if (drag.floatValue >= 0f) 30.dp else 24.dp).toPx()
                val x = thumbWidth / 2 + f * (size.width - thumbWidth)
                val top = (size.height - track) / 2
                val round = CornerRadius(track / 2)
                val activeEnd = x - gap
                if (activeEnd > 1f) drawRoundRect(accent, Offset(0f, top), Size(activeEnd, track), round)
                val start = x + gap
                if (size.width - start > 1f) {
                    drawRoundRect(inactive, Offset(start, top), Size(size.width - start, track), round)
                    if (size.width - start > track) drawCircle(accent, 2.5.dp.toPx(), Offset(size.width - track / 2, size.height / 2))
                }
                drawRoundRect(accent, Offset(x - thumbWidth / 2, (size.height - thumbHeight) / 2), Size(thumbWidth, thumbHeight), CornerRadius(thumbWidth / 2))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(clock(seconds * 1000), color = scheme.onSurfaceVariant, fontSize = 13.sp)
            Text(clock(duration), color = scheme.onSurfaceVariant, fontSize = 13.sp)
        }
    }
}
