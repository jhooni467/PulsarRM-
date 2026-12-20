package com.pulsarrm.nativeplayer.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.pulsarrm.nativeplayer.CoverColors
import com.pulsarrm.nativeplayer.CoverSeed
import com.pulsarrm.nativeplayer.experience.VinylPalette
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Colores con los que se pinta una escena de Vinyl (fondo, texto, acento, disco, etiqueta y acabado del brazo).
 *
 * Sale de la paleta elegida en Ajustes ([toScene]) y, si el fondo adaptativo está activo, se tiñe con el color
 * protagonista de la portada ([adaptScene]). Es un valor inmutable: la interfaz lo anima con [rememberVinylScene].
 */
@Immutable
internal data class VinylScene(
    val top: Color,
    val bottom: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val light: Boolean,
    val discBody: Color,
    val labelColor: Color,
    val labelText: Color,
    val surface: Color
)

internal fun VinylPalette.toScene(): VinylScene = VinylScene(
    top = backgroundTop,
    bottom = backgroundBottom,
    text = text,
    muted = muted,
    accent = accent,
    light = light,
    discBody = discBody,
    labelColor = labelColor,
    labelText = labelText,
    surface = surface
)

/**
 * Tiñe el fondo con el color de la portada manteniendo el carácter claro u oscuro de la paleta base. El disco y la
 * etiqueta conservan el material de la paleta. Las portadas grises (o sin color) dejan la paleta tal cual.
 */
internal fun adaptScene(base: VinylPalette, seed: CoverSeed?): VinylScene {
    val plain = base.toScene()
    if (seed == null || CoverColors.isGrey(seed)) return plain
    val hue = seed.h
    val sat = seed.s.coerceIn(0.25f, 0.85f)

    fun hsl(s: Float, l: Float): Color {
        val rgb = CoverColors.hslToRgb(hue, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
        return Color(red = rgb[0], green = rgb[1], blue = rgb[2])
    }

    return if (base.light) {
        plain.copy(
            top = hsl(sat * 0.30f, 0.94f),
            bottom = hsl(sat * 0.38f, 0.85f),
            text = hsl(0.20f, 0.14f),
            muted = hsl(0.14f, 0.38f),
            accent = hsl(sat, 0.34f)
        )
    } else {
        plain.copy(
            top = hsl(sat * 0.75f, 0.17f + 0.07f * seed.l),
            bottom = hsl(sat * 0.60f, 0.33f + 0.10f * seed.l),
            text = hsl(0.25f, 0.96f),
            muted = hsl(0.20f, 0.76f),
            accent = hsl(maxOf(sat, 0.5f), 0.74f)
        )
    }
}

/** Escena resuelta para la portada actual; los colores cambian con un fundido al cambiar de canción. */
@Composable
internal fun rememberVinylScene(base: VinylPalette, seed: CoverSeed?, adaptive: Boolean, animated: Boolean): VinylScene {
    val target = remember(base, seed, adaptive) { if (adaptive) adaptScene(base, seed) else base.toScene() }
    val ms = if (animated) 700 else 0
    val top by animateColorAsState(target.top, tween(ms), label = "vinyl-top")
    val bottom by animateColorAsState(target.bottom, tween(ms), label = "vinyl-bottom")
    val text by animateColorAsState(target.text, tween(ms), label = "vinyl-text")
    val muted by animateColorAsState(target.muted, tween(ms), label = "vinyl-muted")
    val accent by animateColorAsState(target.accent, tween(ms), label = "vinyl-accent")
    return target.copy(top = top, bottom = bottom, text = text, muted = muted, accent = accent)
}

/** «16⅔», «33⅓», «45», «12,5»… para mostrar las rpm. */
internal fun formatRpm(rpm: Float): String = when {
    abs(rpm - 50f / 3f) < 0.05f -> "16⅔"
    abs(rpm - 100f / 3f) < 0.05f -> "33⅓"
    abs(rpm - rpm.roundToInt()) < 0.05f -> rpm.roundToInt().toString()
    else -> String.format(java.util.Locale.US, "%.1f", rpm)
}
