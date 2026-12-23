package com.pulsarrm.nativeplayer

import android.content.Context
import android.util.Log
import org.json.JSONObject

/** Lee el catálogo del idioma guardado. El español es el idioma inicial y no necesita catálogo. */
object L10nLoader {
    private const val KEY = "app_language"

    fun load(context: Context) {
        val prefs = context.getSharedPreferences("pulsar_prefs", Context.MODE_PRIVATE)
        apply(context, AppLanguage.fromTag(prefs.getString(KEY, null)))
    }

    fun select(context: Context, language: AppLanguage) {
        context.getSharedPreferences("pulsar_prefs", Context.MODE_PRIVATE).edit().putString(KEY, language.tag).apply()
        apply(context, language)
    }

    private fun apply(context: Context, language: AppLanguage) {
        val catalog = if (language == AppLanguage.SPANISH) emptyMap() else runCatching {
            val json = JSONObject(context.assets.open("i18n/${language.tag}.json").bufferedReader().use { it.readText() })
            json.keys().asSequence().associateWith { json.getString(it) }
        }.onFailure { Log.e("PulsarRM-L10n", "No se pudo leer el idioma ${language.tag}", it) }.getOrDefault(emptyMap())
        L10n.use(language, catalog)
    }
}
