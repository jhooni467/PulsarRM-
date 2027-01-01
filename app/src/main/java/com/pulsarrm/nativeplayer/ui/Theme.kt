package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import android.app.Activity
import androidx.compose.ui.graphics.toArgb
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.pulsarrm.nativeplayer.AnimationPreference
import com.pulsarrm.nativeplayer.CoverIntensity
import com.pulsarrm.nativeplayer.CoverSeed
import com.pulsarrm.nativeplayer.ThemeMode
import com.pulsarrm.nativeplayer.themeVisual

data class AccentThemeOption(
    val id: String,
    val name: String,
    val accent: Color,
    val lightAccent: Color,
    val darkBackground: Color,
    val darkSurface: Color
)

val accentThemeOptions get() = listOf(
    AccentThemeOption("pulsar", tr("Pulsar"), Color(0xFFA18AFF), Color(0xFF6A45F5), Color(0xFF080B16), Color(0xFF111827)),
    AccentThemeOption("ocean", tr("Océano"), Color(0xFF3DC8FF), Color(0xFF0B7FB0), Color(0xFF091218), Color(0xFF111F27)),
    AccentThemeOption("sunset", tr("Atardecer"), Color(0xFFFF8A4C), Color(0xFFD4521A), Color(0xFF180C09), Color(0xFF271611)),
    AccentThemeOption("forest", tr("Bosque"), Color(0xFF4ADE80), Color(0xFF168040), Color(0xFF091811), Color(0xFF11271C)),
    AccentThemeOption("rose", tr("Rosa"), Color(0xFFFF6FB5), Color(0xFFD12C7C), Color(0xFF180911), Color(0xFF27111C)),
    AccentThemeOption("crimson", tr("Carmesí"), Color(0xFFFF4D5E), Color(0xFFCC2638), Color(0xFF18090A), Color(0xFF271113)),
    AccentThemeOption("gold", tr("Dorado"), Color(0xFFF5C542), Color(0xFF9A7000), Color(0xFF181409), Color(0xFF272111)),
    AccentThemeOption("gray", tr("Escala de grises"), Color(0xFFB8B8BE), Color(0xFF55555C), Color(0xFF141416), Color(0xFF242428)),
    AccentThemeOption("mono", tr("Sin Color"), Color(0xFFEDEDED), Color(0xFF1C1C1C), Color(0xFF0E0E0E), Color(0xFF191919)),
    AccentThemeOption("chroma", tr("Chromático"), Color(0xFFB38CFF), Color(0xFF7042D9), Color(0xFF0E0C18), Color(0xFF1A1628))
)

internal val BaseDarkScheme = darkColorScheme(
    primary = Color(0xFFA78BFA),
    onPrimary = Color(0xFF160B33),
    background = Color(0xFF0F0F12),
    onBackground = Color(0xFFF2F2F5),
    surface = Color(0xFF17171B),
    onSurface = Color(0xFFF2F2F5),
    surfaceVariant = Color(0xFF212127),
    onSurfaceVariant = Color(0xFF9D9DA8),
    outline = Color(0xFF3A3A42),
    surfaceContainerLowest = Color(0xFF0C0C0F),
    surfaceContainerLow = Color(0xFF131317),
    surfaceContainer = Color(0xFF17171B),
    surfaceContainerHigh = Color(0xFF1D1D22),
    surfaceContainerHighest = Color(0xFF232329)
)

internal val BaseAmoledScheme = darkColorScheme(
    primary = Color(0xFFA78BFA),
    onPrimary = Color(0xFF160B33),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF2F2F5),
    surface = Color(0xFF0C0C0E),
    onSurface = Color(0xFFF2F2F5),
    surfaceVariant = Color(0xFF18181B),
    onSurfaceVariant = Color(0xFF9D9DA8),
    outline = Color(0xFF34343B),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0A0A0C),
    surfaceContainer = Color(0xFF0E0E10),
    surfaceContainerHigh = Color(0xFF141416),
    surfaceContainerHighest = Color(0xFF1A1A1D)
)

private val BaseLightScheme = lightColorScheme(
    primary = Color(0xFF6D4AE0),
    onPrimary = Color.White,
    background = Color(0xFFECEBF1),
    onBackground = Color(0xFF111114),
    surface = Color(0xFFFAF9FC),
    onSurface = Color(0xFF111114),
    surfaceVariant = Color(0xFFE3E1EB),
    onSurfaceVariant = Color(0xFF66666F),
    outline = Color(0xFFBDBAC9),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF4F3F7),
    surfaceContainer = Color(0xFFFAF9FC),
    surfaceContainerHigh = Color(0xFFE8E6EF),
    surfaceContainerHighest = Color(0xFFDFDDE8)
)

fun schemeFor(mode: ThemeMode, accentThemeId: String = "pulsar"): ColorScheme {
    val palette = accentThemeOptions.firstOrNull { it.id == accentThemeId } ?: accentThemeOptions.first()
    if (accentThemeId == "gray" || accentThemeId == "mono") {
        val base = when (mode) { ThemeMode.LIGHT -> BaseLightScheme; ThemeMode.DARK -> BaseDarkScheme; else -> BaseAmoledScheme }
        fun g(c: Color) = (c.red * 0.3f + c.green * 0.59f + c.blue * 0.11f).let { Color(it, it, it) }
        val accent = if (mode == ThemeMode.LIGHT) palette.lightAccent else palette.accent
        val on = if (mode == ThemeMode.LIGHT) Color.White else Color(0xFF111111)
        return base.copy(
            primary = accent, onPrimary = on, secondary = accent, onSecondary = on, tertiary = accent, onTertiary = on,
            primaryContainer = g(base.surfaceContainerHighest), onPrimaryContainer = base.onSurface,
            secondaryContainer = g(base.surfaceContainerHigh), onSecondaryContainer = base.onSurface,
            background = g(base.background), surface = g(base.surface), surfaceVariant = g(base.surfaceVariant),
            onSurfaceVariant = g(base.onSurfaceVariant), outline = g(base.outline),
            surfaceContainerLow = g(base.surfaceContainerLow), surfaceContainer = g(base.surfaceContainer),
            surfaceContainerHigh = g(base.surfaceContainerHigh), surfaceContainerHighest = g(base.surfaceContainerHighest)
        )
    }
    if (accentThemeId == "chroma") {
        val light = mode == ThemeMode.LIGHT
        val base = when (mode) { ThemeMode.LIGHT -> BaseLightScheme; ThemeMode.DARK -> BaseDarkScheme; else -> BaseAmoledScheme }
        return base.copy(
            primary = if (light) palette.lightAccent else palette.accent, onPrimary = if (light) Color.White else Color(0xFF160B33),
            secondary = if (light) Color(0xFF007C89) else Color(0xFF55D6DF),
            tertiary = if (light) Color(0xFFC23A6B) else Color(0xFFFF8FB3)
        )
    }
    return when (mode) {
        ThemeMode.LIGHT -> BaseLightScheme.copy(primary = palette.lightAccent, onPrimary = Color.White)
        ThemeMode.DARK -> BaseDarkScheme.copy(
            primary = palette.accent,
            onPrimary = Color(0xFF160B33),
            background = palette.darkBackground,
            surface = palette.darkSurface,
            surfaceVariant = Color(
                red = (palette.darkSurface.red + 0.07f).coerceAtMost(1f),
                green = (palette.darkSurface.green + 0.07f).coerceAtMost(1f),
                blue = (palette.darkSurface.blue + 0.07f).coerceAtMost(1f)
            )
        )
        ThemeMode.AMOLED -> BaseAmoledScheme.copy(primary = palette.accent)
    }
}

@Composable
fun PulsarTheme(
    mode: ThemeMode,
    accentThemeId: String = "pulsar",
    animationPreference: AnimationPreference = AnimationPreference.FULL,
    dynamicColors: Boolean = false,
    coverSeed: CoverSeed? = null,
    coverIntensity: CoverIntensity = CoverIntensity.MEDIUM,
    experienceScheme: ColorScheme? = null,
    experienceLightBars: Boolean = false,
    pure: Boolean = false,
    glassy: Boolean = false,
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    // Con una experiencia activa su esquema sustituye por completo a los temas originales y a los colores dinámicos.
    val target = remember(mode, accentThemeId, dynamicColors, coverSeed, coverIntensity, experienceScheme, pure, glassy) {
        experienceScheme ?: run {
            val base = if (dynamicColors) coverColorScheme(mode, coverSeed, coverIntensity) else schemeFor(mode, accentThemeId)
            if (pure && mode == ThemeMode.LIGHT) base.copy(background = Color.White, surfaceContainerLowest = Color.White) else base
        }.let { s ->
            // Glassy: superficies translúcidas y bordes finos; sin desenfoque real, así rinde en cualquier equipo.
            if (!glassy || experienceScheme != null) s else s.copy(
                surface = s.surface.copy(alpha = 0.84f),
                surfaceVariant = s.surfaceVariant.copy(alpha = 0.68f),
                surfaceContainerLow = s.surfaceContainerLow.copy(alpha = 0.78f),
                surfaceContainer = s.surfaceContainer.copy(alpha = 0.80f),
                surfaceContainerHigh = s.surfaceContainerHigh.copy(alpha = 0.88f),
                surfaceContainerHighest = s.surfaceContainerHighest.copy(alpha = 0.76f),
                outline = s.onSurface.copy(alpha = 0.30f),
                outlineVariant = s.onSurface.copy(alpha = 0.16f)
            )
        }
    }
    val lightBars = if (experienceScheme != null) experienceLightBars else mode == ThemeMode.LIGHT
    val duration = when (animationPreference) {
        AnimationPreference.FULL -> 700
        AnimationPreference.REDUCED -> 250
        AnimationPreference.OFF -> 0
    }
    val animatedScheme = rememberAnimatedScheme(target, duration)

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = lightBars
            controller.isAppearanceLightNavigationBars = lightBars
        }
    }
    // Degradados y efectos del tema; con una experiencia activa no se aplican.
    val clock = rememberAmbienceClock(animationPreference == AnimationPreference.FULL && experienceScheme == null && !dynamicColors)
    val ambience = remember(accentThemeId, mode, dynamicColors, experienceScheme, clock, pure) {
        if (experienceScheme != null || pure) null
        else ThemeAmbience(if (dynamicColors) null else themeVisual(accentThemeId), mode, clock)
    }
    val view = androidx.compose.ui.platform.LocalView.current
    val windowArgb = animatedScheme.background.toArgb()
    androidx.compose.runtime.SideEffect {
        val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(windowArgb))
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        view.rootView.isVerticalFadingEdgeEnabled = false
        if (android.os.Build.VERSION.SDK_INT >= 26) view.defaultFocusHighlightEnabled = false
    }
    CompositionLocalProvider(
        LocalDynamicColors provides (dynamicColors && experienceScheme == null),
        LocalThemeAmbience provides ambience
    ) {
        ProvideMotion(animationPreference) {
            MaterialTheme(colorScheme = animatedScheme, content = content)
        }
    }
}
