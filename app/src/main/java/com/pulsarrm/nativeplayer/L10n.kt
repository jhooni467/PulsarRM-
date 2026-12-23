package com.pulsarrm.nativeplayer

import java.util.Locale

enum class AppLanguage(val tag: String, val displayName: String) {
    SPANISH("es", "Español"),
    ENGLISH_US("en-US", "English (Estados Unidos)"),
    ENGLISH_UK("en-GB", "English (Reino Unido)"),
    PORTUGUESE_BR("pt-BR", "Português (Brasil)"),
    PORTUGUESE_PT("pt-PT", "Português (Portugal)");

    companion object {
        fun fromTag(tag: String?): AppLanguage = entries.firstOrNull { it.tag == tag } ?: SPANISH
    }
}

/**
 * Textos de la app en el idioma elegido. El texto en español es la clave; cada idioma tiene su catálogo completo en
 * assets/i18n. Sin traducción se muestra el español. No usa red.
 */
object L10n {
    @Volatile var language = AppLanguage.SPANISH
        private set
    @Volatile private var catalog: Map<String, String> = emptyMap()
    private val deviceLocale: Locale = Locale.getDefault()

    fun use(language: AppLanguage, catalog: Map<String, String>) {
        this.language = language
        this.catalog = catalog
        // Decimales y fechas con el formato del idioma elegido.
        Locale.setDefault(
            when {
                language != AppLanguage.SPANISH -> Locale.forLanguageTag(language.tag)
                deviceLocale.language == "es" -> deviceLocale
                else -> Locale.forLanguageTag("es-ES")
            }
        )
    }

    fun text(spanish: String, args: Array<out Any?>): String {
        val template = catalog[spanish] ?: spanish
        if (args.isEmpty()) return template
        return PLACEHOLDER.replace(template) { match -> args.getOrNull(match.groupValues[1].toInt())?.toString() ?: "" }
    }

    private val PLACEHOLDER = Regex("\\{(\\d+)\\}")
}

fun tr(spanish: String, vararg args: Any?): String = L10n.text(spanish, args)
