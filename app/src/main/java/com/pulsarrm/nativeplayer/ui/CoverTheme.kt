package com.pulsarrm.nativeplayer.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import com.pulsarrm.nativeplayer.ArtworkLoader
import com.pulsarrm.nativeplayer.CoverColors
import com.pulsarrm.nativeplayer.CoverIntensity
import com.pulsarrm.nativeplayer.experience.VinylExperience
import com.pulsarrm.nativeplayer.experience.vinylColorScheme
import com.pulsarrm.nativeplayer.CoverSeed
import com.pulsarrm.nativeplayer.PlayerViewModel
import com.pulsarrm.nativeplayer.ThemeMode
import kotlin.math.max
import kotlin.math.min

/** true mientras la app toma sus colores de la portada (los componentes con colores propios lo consultan). */
val LocalDynamicColors = staticCompositionLocalOf { false }

// Base neutra de Light mientras manda la portada: sin ningún tinte propio.
private val NeutralLightScheme = lightColorScheme(
    primary = Color(0xFF6A45F5),
    onPrimary = Color.White,
    background = Color.White,
    onBackground = Color(0xFF15151A),
    surface = Color(0xFFF5F5F7),
    onSurface = Color(0xFF15151A),
    surfaceVariant = Color(0xFFEBEBEF),
    onSurfaceVariant = Color(0xFF5E5E68),
    outline = Color(0xFFD3D3DA),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFAFB),
    surfaceContainer = Color(0xFFF5F5F7),
    surfaceContainerHigh = Color(0xFFEFEFF2),
    surfaceContainerHighest = Color(0xFFE9E9ED)
)

private val OnAccentDark = Color(0xFF050507)

/**
 * Esquema de color completo de la app a partir del color de una portada.
 * El color se mezcla sobre fondo, superficies, tarjetas y líneas; también pinta los acentos.
 * AMOLED conserva el fondo negro. La intensidad cambia la fuerza del color, no su distribución.
 */
fun coverColorScheme(mode: ThemeMode, seed: CoverSeed?, intensity: CoverIntensity): ColorScheme {
    val light = mode == ThemeMode.LIGHT
    val base = when (mode) {
        ThemeMode.LIGHT -> NeutralLightScheme
        ThemeMode.DARK -> BaseDarkScheme
        ThemeMode.AMOLED -> BaseAmoledScheme
    }
    val tints = when (mode) {
        ThemeMode.LIGHT -> floatArrayOf(0.035f, 0.05f, 0.055f)
        ThemeMode.DARK -> floatArrayOf(0.10f, 0.12f, 0.09f)
        ThemeMode.AMOLED -> floatArrayOf(0f, 0.05f, 0.045f)
    }

    val cover: Color? = if (seed != null) rgbColor(CoverColors.lightVariant(seed, intensity)) else null
    val rawAccent: Color = if (seed != null) {
        rgbColor(if (light) CoverColors.darkVariant(seed, intensity) else CoverColors.lightVariant(seed, intensity))
    } else if (light) {
        accentThemeOptions.first().lightAccent
    } else {
        accentThemeOptions.first().accent
    }

    val tBg = if (cover != null) min(0.4f, tints[0] * intensity.tint) else 0f
    val tSurface = if (cover != null) min(0.4f, tints[1] * intensity.tint) else 0f
    val tLine = if (cover != null) min(0.4f, tints[2] * intensity.tint) else 0f

    fun tinted(color: Color, amount: Float): Color =
        if (cover != null && amount > 0f) mixSrgb(cover, color, amount) else color

    val background = tinted(base.background, tBg)
    val surface = tinted(base.surface, tSurface)
    val surfaceVariant = tinted(base.surfaceVariant, tSurface)
    val containerLowest = tinted(base.surfaceContainerLowest, tBg)
    val containerLow = tinted(base.surfaceContainerLow, tSurface)
    val container = tinted(base.surfaceContainer, tSurface)
    val containerHigh = tinted(base.surfaceContainerHigh, tSurface)
    val containerHighest = tinted(base.surfaceContainerHighest, tSurface)
    val outline = tinted(base.outline, tLine)

    // Garantiza contraste del acento con el fondo y las superficies.
    val primary = ensureContrast(
        ensureContrast(rawAccent, background, 4.5f, !light),
        containerHighest,
        4.5f,
        !light
    )
    val onPrimary = onColorFor(primary)
    val text = if (cover != null && light) mixSrgb(primary, base.onBackground, 0.10f) else base.onBackground

    val mutedBase = when {
        cover == null -> base.onSurfaceVariant
        mode == ThemeMode.LIGHT -> mixSrgb(primary, base.onSurfaceVariant, 0.15f)
        mode == ThemeMode.AMOLED -> mixSrgb(primary, base.onSurfaceVariant, 0.18f)
        else -> base.onSurfaceVariant
    }
    val muted = ensureContrast(mutedBase, containerHighest, 4.5f, !light)
    val primaryContainer = mixSrgb(primary, surface, 0.22f)

    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = text,
        secondary = primary,
        onSecondary = onPrimary,
        secondaryContainer = primaryContainer,
        onSecondaryContainer = text,
        tertiary = primary,
        onTertiary = onPrimary,
        tertiaryContainer = primaryContainer,
        onTertiaryContainer = text,
        background = background,
        onBackground = text,
        surface = surface,
        onSurface = text,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = muted,
        surfaceTint = primary,
        outline = outline,
        outlineVariant = mixSrgb(background, outline, 0.4f),
        surfaceContainerLowest = containerLowest,
        surfaceContainerLow = containerLow,
        surfaceContainer = container,
        surfaceContainerHigh = containerHigh,
        surfaceContainerHighest = containerHighest
    )
}

private fun rgbColor(rgb: FloatArray): Color = Color(red = rgb[0], green = rgb[1], blue = rgb[2])

/** Mezcla en sRGB: amount = 0 conserva bottom; amount = 1 conserva top. */
internal fun mixSrgb(top: Color, bottom: Color, amount: Float): Color = Color(
    red = bottom.red + (top.red - bottom.red) * amount,
    green = bottom.green + (top.green - bottom.green) * amount,
    blue = bottom.blue + (top.blue - bottom.blue) * amount
)

/** Relación de contraste WCAG entre dos colores. */
internal fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
}

/** Elige el texto más legible entre casi negro y blanco. */
internal fun onColorFor(background: Color): Color =
    if (contrastRatio(OnAccentDark, background) >= contrastRatio(Color.White, background)) OnAccentDark else Color.White

/** Ajusta la luminosidad sin cambiar tono ni saturación hasta cumplir el contraste pedido. */
internal fun ensureContrast(color: Color, against: Color, minRatio: Float, lighten: Boolean): Color {
    if (contrastRatio(color, against) >= minRatio) return color
    val hsl = CoverColors.rgbToHsl(color.red * 255f, color.green * 255f, color.blue * 255f)
    var l = hsl[2]
    var result = color
    var steps = 0
    while (steps < 50) {
        l = if (lighten) min(1f, l + 0.02f) else max(0f, l - 0.02f)
        val rgb = CoverColors.hslToRgb(hsl[0], hsl[1], l)
        result = Color(red = rgb[0], green = rgb[1], blue = rgb[2])
        if (contrastRatio(result, against) >= minRatio) break
        steps++
    }
    return result
}

/** Interpola todo el esquema con un único progreso para evitar cambios de color desincronizados. */
internal fun lerpScheme(a: ColorScheme, b: ColorScheme, f: Float): ColorScheme = b.copy(
    primary = lerp(a.primary, b.primary, f),
    onPrimary = lerp(a.onPrimary, b.onPrimary, f),
    primaryContainer = lerp(a.primaryContainer, b.primaryContainer, f),
    onPrimaryContainer = lerp(a.onPrimaryContainer, b.onPrimaryContainer, f),
    secondary = lerp(a.secondary, b.secondary, f),
    onSecondary = lerp(a.onSecondary, b.onSecondary, f),
    secondaryContainer = lerp(a.secondaryContainer, b.secondaryContainer, f),
    onSecondaryContainer = lerp(a.onSecondaryContainer, b.onSecondaryContainer, f),
    tertiary = lerp(a.tertiary, b.tertiary, f),
    onTertiary = lerp(a.onTertiary, b.onTertiary, f),
    tertiaryContainer = lerp(a.tertiaryContainer, b.tertiaryContainer, f),
    onTertiaryContainer = lerp(a.onTertiaryContainer, b.onTertiaryContainer, f),
    background = lerp(a.background, b.background, f),
    onBackground = lerp(a.onBackground, b.onBackground, f),
    surface = lerp(a.surface, b.surface, f),
    onSurface = lerp(a.onSurface, b.onSurface, f),
    surfaceVariant = lerp(a.surfaceVariant, b.surfaceVariant, f),
    onSurfaceVariant = lerp(a.onSurfaceVariant, b.onSurfaceVariant, f),
    surfaceTint = lerp(a.surfaceTint, b.surfaceTint, f),
    outline = lerp(a.outline, b.outline, f),
    outlineVariant = lerp(a.outlineVariant, b.outlineVariant, f),
    surfaceContainerLowest = lerp(a.surfaceContainerLowest, b.surfaceContainerLowest, f),
    surfaceContainerLow = lerp(a.surfaceContainerLow, b.surfaceContainerLow, f),
    surfaceContainer = lerp(a.surfaceContainer, b.surfaceContainer, f),
    surfaceContainerHigh = lerp(a.surfaceContainerHigh, b.surfaceContainerHigh, f),
    surfaceContainerHighest = lerp(a.surfaceContainerHighest, b.surfaceContainerHighest, f)
)

private val PaletteEasing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

/**
 * Si llega otro cambio durante una transición, la siguiente parte del color visible en ese momento.
 */
@Composable
internal fun rememberAnimatedScheme(target: ColorScheme, durationMillis: Int): ColorScheme {
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    var progress by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(target, durationMillis) {
        if (target === to) {
            progress = 1f
            return@LaunchedEffect
        }
        if (durationMillis <= 0) {
            from = target
            to = target
            progress = 1f
            return@LaunchedEffect
        }
        from = if (progress >= 1f) to else lerpScheme(from, to, progress)
        to = target
        progress = 0f
        // Limita las recomposiciones del esquema a unos 30 Hz; mantiene la transición fluida sin trabajo por frame.
        val step = (33f / durationMillis).coerceIn(0.01f, 0.2f)
        var shown = 0f
        animate(0f, 1f, animationSpec = tween(durationMillis, easing = PaletteEasing)) { value, _ ->
            if (value - shown >= step || value >= 1f) {
                shown = value
                progress = value
            }
        }
        progress = 1f
    }
    return if (progress >= 1f) to else lerpScheme(from, to, progress)
}

private class ShownCover(val seed: CoverSeed?)

/** Mantiene la paleta anterior mientras se carga la nueva portada para evitar parpadeos. */
@Composable
fun PulsarThemeHost(vm: PlayerViewModel, content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val track = vm.currentTrack
    // Con una experiencia activa los colores dinámicos originales quedan suspendidos.
    val experience = vm.experiences.active
    val vinylPalette = if (experience?.id == VinylExperience.ID) vm.experiences.vinyl.palette else null
    val experienceScheme = remember(vinylPalette) { vinylPalette?.let { vinylColorScheme(it) } }
    val dynamic = vm.albumColorExtraction && experience == null

    var shown by remember {
        mutableStateOf<ShownCover?>(
            if (!dynamic) null
            else if (track == null) ShownCover(null)
            else ArtworkLoader.peekSeed(track.id)?.let { ShownCover(it.seed) }
        )
    }

    LaunchedEffect(track?.id, dynamic) {
        if (!dynamic) {
            shown = null
        } else if (track == null) {
            shown = ShownCover(null)
        } else {
            val cached = ArtworkLoader.peekSeed(track.id)
            shown = ShownCover(if (cached != null) cached.seed else ArtworkLoader.seedFor(context, track))
        }
    }

    PulsarTheme(
        mode = vm.themeMode,
        pure = vm.pureBase,
        glassy = vm.glassy,
        accentThemeId = vm.accentThemeId,
        animationPreference = vm.animationPreference,
        dynamicColors = dynamic && shown != null,
        coverSeed = shown?.seed,
        coverIntensity = vm.coverIntensity,
        experienceScheme = experienceScheme,
        experienceLightBars = vinylPalette?.light == true,
        content = content
    )
}
