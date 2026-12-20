package com.pulsarrm.nativeplayer.ui

import android.os.Build
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Barra de progreso para buscar dentro de la canción. Responde al instante al tocar y arrastrar desde
 * cualquier punto de la franja (sin zona de «umbral» que obligue a pulsar), y reserva la franja frente
 * al gesto «atrás» del sistema para que arrastrar cerca de los bordes de la pantalla no lo dispare.
 */
@Composable
fun SeekBar(
    fraction: Float,
    onPreview: (Float) -> Unit,
    onFinished: (Float) -> Unit,
    activeColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    barHeight: Dp = 6.dp,
    showThumb: Boolean = true
) {
    val preview by rememberUpdatedState(onPreview)
    val finished by rememberUpdatedState(onFinished)
    var dragging by remember { mutableStateOf(false) }
    val thumbRadius by animateDpAsState(if (dragging) 10.dp else 7.dp, label = "seek-thumb")

    Canvas(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .excludeFromSystemGestures()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    down.consume()
                    dragging = true
                    var last = (down.position.x / width).coerceIn(0f, 1f)
                    preview(last)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) break
                        change.consume()
                        last = (change.position.x / width).coerceIn(0f, 1f)
                        preview(last)
                    }
                    dragging = false
                    // Se entrega la posición final: la composición puede no haberse actualizado aún (toque rápido).
                    finished(last)
                }
            }
    ) {
        val bar = barHeight.toPx()
        val top = (size.height - bar) / 2f
        val radius = CornerRadius(bar / 2f)
        val clamped = fraction.coerceIn(0f, 1f)
        drawRoundRect(trackColor, Offset(0f, top), Size(size.width, bar), radius)
        val filled = (size.width * clamped).coerceAtLeast(bar).coerceAtMost(size.width)
        drawRoundRect(activeColor, Offset(0f, top), Size(filled, bar), radius)
        if (showThumb) {
            val r = thumbRadius.toPx()
            val cx = (size.width * clamped).coerceIn(r, size.width - r)
            drawCircle(activeColor, r, Offset(cx, size.height / 2f))
        }
    }
}

/** Reserva el área de este elemento frente a los gestos de borde del sistema (Android 10+). */
@Composable
private fun Modifier.excludeFromSystemGestures(): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return this
    val view = LocalView.current
    var area by remember { mutableStateOf<android.graphics.Rect?>(null) }
    DisposableEffect(view, area) {
        val rect = area
        if (rect != null) {
            view.systemGestureExclusionRects = view.systemGestureExclusionRects + rect
        }
        onDispose {
            if (rect != null) view.systemGestureExclusionRects = view.systemGestureExclusionRects - rect
        }
    }
    return onGloballyPositioned { coordinates ->
        val bounds = coordinates.boundsInWindow()
        val next = android.graphics.Rect(bounds.left.toInt(), bounds.top.toInt(), bounds.right.toInt(), bounds.bottom.toInt())
        if (next != area) area = next
    }
}
