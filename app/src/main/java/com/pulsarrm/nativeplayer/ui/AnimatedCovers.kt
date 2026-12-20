package com.pulsarrm.nativeplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class CoverArt { ENERGY, RELAX, FOCUS, BLUE, NIGHT, RECENT, MOST, LIKED, ADDED }

/** Portadas abstractas originales; comparten un reloj y no dependen de imágenes externas. */
@Composable
fun AnimatedCover(art: CoverArt, modifier: Modifier = Modifier, corner: Dp = 20.dp) {
    val time = rememberMotionTime()
    Canvas(modifier.clip(RoundedCornerShape(corner))) {
        val t = time()
        val colors = when (art) {
            CoverArt.ENERGY, CoverArt.MOST -> listOf(Color(0xFF0A5C41), Color(0xFF4BBF78), Color(0xFFD5F06A))
            CoverArt.RELAX -> listOf(Color(0xFF082F49), Color(0xFF1388B7), Color(0xFF8EE4E7))
            CoverArt.FOCUS -> listOf(Color(0xFF24134D), Color(0xFF7053B5), Color(0xFFC1A4FF))
            CoverArt.BLUE -> listOf(Color(0xFF101B62), Color(0xFF354CC1), Color(0xFF8E9DFF))
            CoverArt.NIGHT -> listOf(Color(0xFF090D20), Color(0xFF30365E), Color(0xFF7775A6))
            CoverArt.RECENT -> listOf(Color(0xFF2A1747), Color(0xFF69459D), Color(0xFFB89CEB))
            CoverArt.LIKED -> listOf(Color(0xFF441C45), Color(0xFFA54B84), Color(0xFFE9A4B8))
            CoverArt.ADDED -> listOf(Color(0xFF172A42), Color(0xFF4778A8), Color(0xFFA7D2EA))
        }
        drawRect(Brush.linearGradient(colors, start = Offset.Zero, end = Offset(size.width, size.height)))
        val cx = size.width * (0.5f + 0.07f * sin(t * 0.7f))
        val cy = size.height * (0.5f + 0.08f * cos(t * 0.55f))
        val radius = size.minDimension * 0.22f
        for (i in 0..3) {
            val phase = t * (0.35f + i * 0.08f) + i * 1.4f
            val x = cx + cos(phase) * radius * (0.6f + i * 0.28f)
            val y = cy + sin(phase * 0.85f) * radius * (0.6f + i * 0.22f)
            drawCircle(Color.White.copy(alpha = 0.15f + i * 0.035f), radius * (0.6f + i * 0.17f), Offset(x, y), style = Stroke(size.minDimension * 0.012f))
        }
        val waveY = cy + sin(t * 0.9f) * size.height * 0.08f
        drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, waveY), Offset(size.width, waveY - size.height * 0.08f), size.minDimension * 0.012f)
        drawCircle(Color.White.copy(alpha = 0.12f), size.minDimension * 0.14f, Offset(cx, cy))
    }
}
