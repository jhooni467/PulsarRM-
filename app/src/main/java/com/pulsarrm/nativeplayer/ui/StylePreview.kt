package com.pulsarrm.nativeplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp

@Composable
fun PlayerStylePreview(original: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val accent = scheme.primary
    val ink = scheme.onBackground
    val bg = scheme.background
    val frame = scheme.outline.copy(alpha = 0.10f)
    Canvas(modifier.fillMaxWidth().height(176.dp)) {
        drawRect(frame)
        val k = size.height / 785f
        val phoneW = 360f * k
        val ox = (size.width - phoneW) / 2f

        fun rect(x: Float, y: Float, w: Float, h: Float, r: Float, color: Color) =
            drawRoundRect(color, Offset(ox + x * k, y * k), Size(w * k, h * k), CornerRadius(r * k))
        fun dot(cx: Float, cy: Float, r: Float, color: Color) =
            drawCircle(color, r * k, Offset(ox + cx * k, cy * k))

        val backdrop = if (original) {
            val glow = lerp(bg, accent, 0.065f)
            Brush.verticalGradient(
                0.00f to bg, 0.05f to bg, 0.36f to glow, 0.68f to bg, 1.00f to bg,
                startY = 0f, endY = size.height
            )
        } else {
            Brush.verticalGradient(listOf(lerp(bg, accent, 0.35f), bg), startY = 0f, endY = size.height)
        }
        drawRoundRect(backdrop, Offset(ox, 0f), Size(phoneW, size.height), CornerRadius(14f * k * 3f))

        if (original) drawOriginal(::rect, ::dot, accent, ink) else drawNative(::rect, ::dot, accent, ink)
    }
}

private typealias RectFn = (Float, Float, Float, Float, Float, Color) -> Unit
private typealias DotFn = (Float, Float, Float, Color) -> Unit

private fun DrawScope.drawOriginal(rect: RectFn, dot: DotFn, accent: Color, ink: Color) {
    dot(30.5f, 63f, 6f, ink.copy(alpha = 0.35f)); dot(329f, 63f, 4f, ink.copy(alpha = 0.35f))
    rect(37f, 133f, 286f, 286f, 24f, accent.copy(alpha = 0.85f))
    rect(28f, 485f, 304f, 16f, 8f, ink.copy(alpha = 0.85f))
    rect(152f, 513f, 56f, 16f, 8f, ink.copy(alpha = 0.85f))
    rect(121f, 544f, 118f, 11f, 5f, ink.copy(alpha = 0.40f))
    rect(16f, 589f, 328f, 10f, 5f, ink.copy(alpha = 0.14f))
    rect(16f, 589f, 24f, 10f, 5f, accent)
    rect(16f, 613f, 22f, 7f, 3f, ink.copy(alpha = 0.35f)); rect(322f, 613f, 22f, 7f, 3f, ink.copy(alpha = 0.35f))
    dot(40f, 671f, 11f, ink.copy(alpha = 0.35f)); dot(105f, 671f, 11f, ink.copy(alpha = 0.85f))
    dot(180f, 671f, 34f, accent)
    dot(255f, 671f, 11f, ink.copy(alpha = 0.85f)); dot(320f, 671f, 11f, accent)
    for (i in 0 until 3) rect(16f + i * 111.5f, 726f, 105f, 36.5f, 14f, ink.copy(alpha = 0.08f))
}

private fun DrawScope.drawNative(rect: RectFn, dot: DotFn, accent: Color, ink: Color) {
    dot(40f, 63f, 8f, ink.copy(alpha = 0.7f)); dot(320f, 63f, 8f, ink.copy(alpha = 0.7f))
    rect(68f, 51f, 70f, 7f, 3f, ink.copy(alpha = 0.40f)); rect(68f, 64f, 100f, 10f, 5f, ink.copy(alpha = 0.85f))
    rect(21f, 97f, 318f, 318f, 36f, accent.copy(alpha = 0.85f))
    rect(20f, 436f, 250f, 18f, 8f, ink.copy(alpha = 0.85f))
    rect(20f, 464f, 130f, 11f, 5f, ink.copy(alpha = 0.40f))
    dot(322f, 452f, 11f, accent)
    rect(20f, 503f, 320f, 4f, 2f, ink.copy(alpha = 0.15f)); rect(20f, 503f, 70f, 4f, 2f, accent); dot(90f, 505f, 8f, accent)
    rect(20f, 545f, 320f, 96f, 32f, ink.copy(alpha = 0.08f))
    dot(50f, 593f, 10f, ink.copy(alpha = 0.35f)); dot(112f, 593f, 12f, ink.copy(alpha = 0.85f))
    rect(144f, 557f, 72f, 72f, 26f, accent)
    dot(248f, 593f, 12f, ink.copy(alpha = 0.85f)); dot(310f, 593f, 10f, accent)
    for (i in 0 until 3) {
        rect(20f + i * 110f, 655f, 100f, 62f, 22f, ink.copy(alpha = 0.08f))
        dot(70f + i * 110f, 676f, 7f, ink.copy(alpha = 0.40f))
        rect(52f + i * 110f, 696f, 36f, 7f, 3f, ink.copy(alpha = 0.40f))
    }
}
