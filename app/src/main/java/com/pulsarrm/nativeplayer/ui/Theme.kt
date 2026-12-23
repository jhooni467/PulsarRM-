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
    AccentThemeOption("gold", tr("Dorado"), Color(0xFFF5C542), Color(0xFF9A7000), Color(0xFF181409), Color(0xFF272111))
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
    background = Color.White,
    onBackground = Color(0xFF111114),
    surface = Color(0xFFF4F3F8),
    onSurface = Color(0xFF111114),
    surfaceVariant = Color(0xFFE9E7F1),
    onSurfaceVariant = Color(0xFF66666F),
    outline = Color(0xFFC9C7D3),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAF9FD),
    surfaceContainer = Color(0xFFF4F3F8),
    surfaceContainerHigh = Color(0xFFEEEDF4),
    surfaceContainerHighest = Color(0xFFE8E6F0)
)

fun schemeFor(mode: ThemeMode, accentThemeId: String = "pulsar"): ColorScheme {
    val palette = accentThemeOptions.firstOrNull { it.id == accentThemeId } ?: accentThemeOptions.first()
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
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    // Con una experiencia activa su esquema sustituye por completo a los temas originales y a los colores dinámicos.
    val target = remember(mode, accentThemeId, dynamicColors, coverSeed, coverIntensity, experienceScheme) {
        experienceScheme
            ?: if (dynamicColors) coverColorScheme(mode, coverSeed, coverIntensity) else schemeFor(mode, accentThemeId)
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
    val ambience = remember(accentThemeId, mode, dynamicColors, experienceScheme, clock) {
        if (experienceScheme != null) null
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
