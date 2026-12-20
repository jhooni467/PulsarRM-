package com.pulsarrm.nativeplayer.experience

import android.content.Context
import android.content.SharedPreferences

/**
 * Almacenamiento independiente del sistema de Experiencias.
 *
 * Vive en su propio archivo de preferencias («pulsar_experiences»), separado de los ajustes principales
 * («pulsar_prefs»), y sobrevive a cerrar la app, reiniciar el teléfono y actualizar Pulsar RM. Cada dato es una clave
 * propia (no hay un objeto único que una actualización pueda corromper) y los ajustes de cada experiencia tienen su
 * propio espacio de nombres (`exp.<id>.<clave>`), así que ninguna experiencia puede pisar a otra ni a los ajustes
 * principales.
 *
 * Claves:
 * - `enabled`, `selected`, `last_used`: estado general.
 * - `snap.<clave>`: copia de la configuración visual principal tomada al activar una experiencia.
 * - `exp.<id>.<clave>`: ajustes de una experiencia.
 */
class ExperienceStore(context: Context) {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) { prefs.edit().putBoolean(KEY_ENABLED, value).apply() }

    var selectedId: String?
        get() = prefs.getString(KEY_SELECTED, null)
        set(value) { prefs.edit().putString(KEY_SELECTED, value).apply() }

    var lastUsedId: String?
        get() = prefs.getString(KEY_LAST_USED, null)
        set(value) { prefs.edit().putString(KEY_LAST_USED, value).apply() }

    /** Activa una experiencia en una sola escritura: selección, última utilizada y estado general. */
    fun saveActivation(id: String) {
        prefs.edit().putString(KEY_SELECTED, id).putString(KEY_LAST_USED, id).putBoolean(KEY_ENABLED, true).commit()
    }

    // ---- Ajustes de cada experiencia ----

    fun getString(experienceId: String, key: String, default: String): String =
        prefs.getString(settingKey(experienceId, key), null) ?: default

    fun putString(experienceId: String, key: String, value: String) {
        prefs.edit().putString(settingKey(experienceId, key), value).apply()
    }

    /** Borra SOLO los ajustes de esta experiencia (no toca otras experiencias ni los ajustes principales). */
    fun clearSettings(experienceId: String) {
        val prefix = settingKey(experienceId, "")
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }
        editor.apply()
    }

    // ---- Copia de la configuración visual principal ----

    fun hasSnapshot(): Boolean = prefs.getBoolean(KEY_HAS_SNAPSHOT, false)

    /**
     * Guarda una copia exacta (con su tipo) de [keys] de [source]. Una clave que no existía se guarda como ausente para
     * que, al restaurar, vuelva a quedar sin definir en lugar de recibir un valor inventado.
     */
    fun saveSnapshot(source: SharedPreferences, keys: Collection<String>) {
        val all = source.all
        val editor = prefs.edit()
        keys.forEach { key ->
            editor.putString(SNAP_PREFIX + key, encode(all[key]))
        }
        editor.putBoolean(KEY_HAS_SNAPSHOT, true)
        editor.commit()
    }

    /** Devuelve [keys] de [target] exactamente a como estaban al guardar la copia. No hace nada si no hay copia. */
    fun restoreSnapshot(target: SharedPreferences, keys: Collection<String>) {
        if (!hasSnapshot()) return
        val editor = target.edit()
        keys.forEach { key ->
            val stored = prefs.getString(SNAP_PREFIX + key, null) ?: return@forEach
            decodeInto(editor, key, stored)
        }
        editor.commit()
    }

    private fun encode(value: Any?): String = when (value) {
        null -> "~"
        is String -> "s|$value"
        is Boolean -> "b|$value"
        is Int -> "i|$value"
        is Long -> "l|$value"
        is Float -> "f|$value"
        else -> "~"
    }

    private fun decodeInto(editor: SharedPreferences.Editor, key: String, stored: String) {
        if (stored == "~") {
            editor.remove(key)
            return
        }
        val value = stored.substringAfter('|', "")
        when (stored.substringBefore('|')) {
            "s" -> editor.putString(key, value)
            "b" -> editor.putBoolean(key, value.toBoolean())
            "i" -> value.toIntOrNull()?.let { editor.putInt(key, it) }
            "l" -> value.toLongOrNull()?.let { editor.putLong(key, it) }
            "f" -> value.toFloatOrNull()?.let { editor.putFloat(key, it) }
        }
    }

    private fun settingKey(experienceId: String, key: String) = "exp.$experienceId.$key"

    private companion object {
        const val FILE = "pulsar_experiences"
        const val KEY_ENABLED = "enabled"
        const val KEY_SELECTED = "selected"
        const val KEY_LAST_USED = "last_used"
        const val KEY_HAS_SNAPSHOT = "has_snapshot"
        const val SNAP_PREFIX = "snap."
    }
}
