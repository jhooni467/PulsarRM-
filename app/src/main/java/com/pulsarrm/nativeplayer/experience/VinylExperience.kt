package com.pulsarrm.nativeplayer.experience

import com.pulsarrm.nativeplayer.tr
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** Módulo de la experiencia Vinyl: definición, paletas, esquema de color y acceso a sus ajustes. */
object VinylExperience {
    const val ID = "vinyl"

    val definition get() = ExperienceDefinition(
        id = ID,
        name = tr("Vinyl"),
        tagline = tr("Tu música, en un tocadiscos"),
        description = tr("Un disco de vinilo que gira con tu música, aguja que sigue la canción y una identidad visual ") +
            tr("completa para toda la app, con reproductor vertical y horizontal.")
    )

    // Claves de ajustes (cada una se guarda por separado bajo exp.vinyl.<clave>).
    const val KEY_PALETTE = "palette"
    const val KEY_MODE = "mode"
    const val KEY_SPEED = "speed"
    const val KEY_CUSTOM_RPM = "custom_rpm"
    const val KEY_ADAPTIVE = "adaptive_bg"
    const val KEY_TONEARM = "tonearm"
    const val KEY_LABEL = "label"

    const val MODE_VERTICAL = "vertical"
    const val MODE_HORIZONTAL = "horizontal"
    const val LABEL_COVER = "cover"
    const val LABEL_TITLE = "title"

    /** Límites de la velocidad personalizada (solo afecta a la rotación visual del disco). */
    const val RPM_MIN = 2f
    const val RPM_MAX = 90f
}

/**
 * Perfiles de velocidad VISUAL del disco. Solo controlan la animación de giro: nunca la velocidad, el tono ni la
 * reproducción real de la canción (el motor de audio no se entera).
 */
enum class VinylSpeed(val id: String, private val labelKey: String, val rpm: Float, private val captionKey: String) {
    VERY_SLOW("very_slow", "Muy lenta", 6f, "6 rpm"),
    SLOW("slow", "Lenta", 50f / 3f, "16⅔ rpm"),
    NORMAL("normal", "Normal", 100f / 3f, "33⅓ rpm"),
    FAST("fast", "Rápida", 45f, "45 rpm"),
    SHELLAC("shellac", "78", 78f, "78 rpm"),
    CUSTOM("custom", "Libre", 0f, "ajustable");

    val label: String get() = tr(labelKey)

    val caption: String get() = tr(captionKey)

    companion object {
        /** Acepta también los valores antiguos de versiones anteriores («33» y «45»). */
        fun fromStored(raw: String?): VinylSpeed = when (raw) {
            "33" -> NORMAL
            "45" -> FAST
            else -> values().firstOrNull { it.id == raw } ?: NORMAL
        }
    }
}

/** Paletas de Vinyl (inspiradas en el color del propio disco y de la funda). */
enum class VinylPalette(
    val id: String,
    private val labelKey: String,
    val light: Boolean,
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val surface: Color,
    val text: Color,
    val accent: Color,
    val muted: Color,
    /** Color del cuerpo del disco. */
    val discBody: Color,
    /** Color de la etiqueta central cuando no se usa la portada. */
    val labelColor: Color,
    val labelText: Color
) {
    MIDNIGHT(
        "midnight", "Medianoche", false,
        Color(0xFF1B2440), Color(0xFF4B5B86), Color(0xFF222C4A), Color(0xFFF1F4FF), Color(0xFFA9BDFF), Color(0xFFAAB3CF),
        Color(0xFF0B0D12), Color(0xFFD9E2FF), Color(0xFF14203F)
    ),
    CRIMSON(
        "crimson", "Carmesí", false,
        Color(0xFF140909), Color(0xFF2E1012), Color(0xFF261213), Color(0xFFFBEDED), Color(0xFFE8505B), Color(0xFFC59A9C),
        Color(0xFF8A141C), Color(0xFF7A0F17), Color(0xFFFFE8E8)
    ),
    CREAM(
        "cream", "Crema", true,
        Color(0xFFF4F2EC), Color(0xFFE6E2D6), Color(0xFFE3E0D5), Color(0xFF1F1F1F), Color(0xFF2B2B2B), Color(0xFF6F6D66),
        Color(0xFF0C0C0C), Color(0xFFF2F0EA), Color(0xFF1F1F1F)
    ),
    GRAPHITE(
        "graphite", "Grafito", false,
        Color(0xFF2A2E35), Color(0xFF4A5059), Color(0xFF343A43), Color(0xFFEEF2F7), Color(0xFFB9C8E2), Color(0xFFA3ABB8),
        Color(0xFF5F6D82), Color(0xFF1F2E4A), Color(0xFFE8EEF8)
    );

    val label: String get() = tr(labelKey)

    companion object {
        fun fromId(id: String?): VinylPalette = values().firstOrNull { it.id == id } ?: MIDNIGHT
    }
}

/** Esquema de color de Material para una paleta de Vinyl: sustituye por completo a los temas originales. */
fun vinylColorScheme(palette: VinylPalette): ColorScheme {
    val top = palette.backgroundTop
    val surface = palette.surface
    val text = palette.text
    val toward = if (palette.light) Color.Black else Color.White
    val container = lerp(surface, toward, 0.05f)
    val containerHigh = lerp(surface, toward, 0.09f)
    val containerHighest = lerp(surface, toward, 0.13f)
    return if (palette.light) {
        lightColorScheme(
            primary = palette.accent, onPrimary = palette.backgroundTop,
            background = top, onBackground = text,
            surface = surface, onSurface = text,
            surfaceVariant = containerHigh, onSurfaceVariant = palette.muted,
            outline = palette.muted.copy(alpha = 0.45f),
            surfaceContainerLowest = top, surfaceContainerLow = lerp(top, surface, 0.5f),
            surfaceContainer = container, surfaceContainerHigh = containerHigh, surfaceContainerHighest = containerHighest
        )
    } else {
        darkColorScheme(
            primary = palette.accent, onPrimary = palette.backgroundTop,
            background = top, onBackground = text,
            surface = surface, onSurface = text,
            surfaceVariant = containerHigh, onSurfaceVariant = palette.muted,
            outline = palette.muted.copy(alpha = 0.40f),
            surfaceContainerLowest = top, surfaceContainerLow = lerp(top, surface, 0.5f),
            surfaceContainer = container, surfaceContainerHigh = containerHigh, surfaceContainerHighest = containerHighest
        )
    }
}

/** Ajustes de Vinyl (independientes de los ajustes principales y de cualquier otra experiencia). */
class VinylSettings(private val manager: ExperienceManager) {
    private fun get(key: String, default: String) = manager.getSetting(VinylExperience.ID, key, default)
    private fun set(key: String, value: String) = manager.setSetting(VinylExperience.ID, key, value)

    val palette: VinylPalette get() = VinylPalette.fromId(get(VinylExperience.KEY_PALETTE, VinylPalette.MIDNIGHT.id))
    fun setPalette(value: VinylPalette) = set(VinylExperience.KEY_PALETTE, value.id)

    /** Modo de visualización recordado: vertical u horizontal. */
    val horizontal: Boolean get() = get(VinylExperience.KEY_MODE, VinylExperience.MODE_VERTICAL) == VinylExperience.MODE_HORIZONTAL
    fun setHorizontal(value: Boolean) =
        set(VinylExperience.KEY_MODE, if (value) VinylExperience.MODE_HORIZONTAL else VinylExperience.MODE_VERTICAL)

    /** Perfil de velocidad visual del disco. */
    val speed: VinylSpeed get() = VinylSpeed.fromStored(get(VinylExperience.KEY_SPEED, VinylSpeed.NORMAL.id))
    fun setSpeed(value: VinylSpeed) = set(VinylExperience.KEY_SPEED, value.id)

    /** Velocidad del perfil «Libre». */
    val customRpm: Float
        get() = (get(VinylExperience.KEY_CUSTOM_RPM, "33.5").toFloatOrNull() ?: 33.5f)
            .coerceIn(VinylExperience.RPM_MIN, VinylExperience.RPM_MAX)

    fun setCustomRpm(value: Float) =
        set(VinylExperience.KEY_CUSTOM_RPM, value.coerceIn(VinylExperience.RPM_MIN, VinylExperience.RPM_MAX).toString())

    /** Revoluciones por minuto con las que gira el disco en pantalla. */
    val rpm: Float get() = if (speed == VinylSpeed.CUSTOM) customRpm else speed.rpm

    /** true = el fondo del reproductor toma el color de la portada; false = usa la paleta elegida tal cual. */
    val adaptiveBackground: Boolean get() = get(VinylExperience.KEY_ADAPTIVE, "true") == "true"
    fun setAdaptiveBackground(value: Boolean) = set(VinylExperience.KEY_ADAPTIVE, value.toString())

    val tonearm: Boolean get() = get(VinylExperience.KEY_TONEARM, "true") == "true"
    fun setTonearm(value: Boolean) = set(VinylExperience.KEY_TONEARM, value.toString())

    /** true = la etiqueta central muestra la portada; false = muestra el título sobre un color liso. */
    val labelShowsCover: Boolean get() = get(VinylExperience.KEY_LABEL, VinylExperience.LABEL_COVER) == VinylExperience.LABEL_COVER
    fun setLabelShowsCover(value: Boolean) =
        set(VinylExperience.KEY_LABEL, if (value) VinylExperience.LABEL_COVER else VinylExperience.LABEL_TITLE)
}
