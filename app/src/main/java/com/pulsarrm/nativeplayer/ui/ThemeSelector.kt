package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsarrm.nativeplayer.PlayerViewModel
import com.pulsarrm.nativeplayer.themeVisual

private val CoverSample = listOf(Color(0xFF7B5CFF), Color(0xFF2EC5CE), Color(0xFFFFB03A), Color(0xFFFF5C8A), Color(0xFF7B5CFF))

/** Selector de temas con vista previa: degradado y efecto de cada uno, más el modo «Portada». */
@Composable
fun ThemeSelector(vm: PlayerViewModel) {
    val clock = rememberAmbienceClock(LocalThemeAmbience.current != null && LocalVisualEffects.current)
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        accentThemeOptions.forEach { theme ->
            val visual = themeVisual(theme.id)
            val selected = !vm.albumColorExtraction && vm.accentThemeId == theme.id
            ThemeCard(theme.name, selected, listOf(Color(visual.glow), Color(visual.dark[0])), onClick = {
                if (vm.albumColorExtraction) vm.changeAlbumColorExtraction(false)
                vm.changeAccentTheme(theme.id)
            }) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Brush.verticalGradient(visual.dark.map { Color(it) }))
                    drawThemeEffect(visual, if (selected) clock.value else 7f, 1.25f)
                    drawMiniPlayer(Color(visual.glow))
                }
            }
        }
        ThemeCard(tr("Portada"), vm.albumColorExtraction, CoverSample, onClick = { vm.changeAlbumColorExtraction(true) }) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.linearGradient(listOf(Color(0xFF2B1D55), Color(0xFF123B45), Color(0xFF3A1C24))))
                drawCircle(Brush.sweepGradient(CoverSample), size.width * 0.27f, Offset(size.width / 2f, size.height * 0.36f))
                drawCircle(Color.White, size.width * 0.06f, Offset(size.width / 2f, size.height * 0.36f), alpha = 0.85f)
                drawMiniPlayer(Color.White)
            }
        }
    }
    Text(
        tr("«Portada» toma los colores de la carátula que suena; en el reproductor grande el fondo late con los graves."),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMiniPlayer(accent: Color) {
    val w = size.width
    val h = size.height
    fun bar(y: Float, width: Float, color: Color, alpha: Float) =
        drawRoundRect(color, Offset(w * 0.14f, h * y), Size(w * width, h * 0.045f), CornerRadius(h * 0.03f), alpha = alpha)
    bar(0.68f, 0.56f, Color.White, 0.85f)
    bar(0.76f, 0.38f, Color.White, 0.45f)
    bar(0.87f, 0.72f, accent, 0.95f)
}

@Composable
private fun ThemeCard(
    name: String,
    selected: Boolean,
    sample: List<Color>,
    onClick: () -> Unit,
    preview: @Composable () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.width(92.dp).clip(shape)
            .background(if (selected) scheme.primary.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick)
            .semantics { contentDescription = tr("Tema {0}", name); this.selected = selected }
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(13.dp))
                .border(if (selected) 2.5.dp else 1.dp, if (selected) scheme.primary else scheme.outline.copy(alpha = 0.5f), RoundedCornerShape(13.dp))
        ) { preview() }
        Box(
            Modifier.size(30.dp).clip(CircleShape).background(Brush.linearGradient(sample))
                .border(if (selected) 2.dp else 0.dp, if (selected) scheme.onBackground else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) Text("✓", color = Color.White, fontWeight = FontWeight.Bold)
        }
        Text(
            name, maxLines = 1, style = MaterialTheme.typography.labelSmall,
            color = if (selected) scheme.primary else scheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}
