package com.pulsarrm.nativeplayer

import android.content.Context
import android.net.Uri
import android.util.Xml
import java.io.File
import org.xmlpull.v1.XmlPullParser

/** Exporta e importa los datos de la app (ajustes, listas, favoritos, estadísticas y biblioteca guardada). No incluye música. */
object BackupManager {
    fun export(context: Context, destination: Uri) {
        val base = context.dataDir
        val entries = listOf("files", "shared_prefs").flatMap { folder ->
            File(base, folder).walkTopDown()
                .filter { it.isFile && !it.name.endsWith(".tmp") && it.parentFile?.name != "artwork_thumbs" }
                .map { it.relativeTo(base).invariantSeparatorsPath to it }
                .toList()
        }
        val output = context.contentResolver.openOutputStream(destination, "wt") ?: error("No se pudo escribir la copia")
        output.buffered().use { BackupArchive.write(it, entries) }
    }

    /** Extrae toda la copia aparte y solo entonces reemplaza los datos. Los ajustes se cargan con SharedPreferences. */
    fun import(context: Context, source: Uri) {
        val staging = File(context.cacheDir, "restore")
        staging.deleteRecursively()
        try {
            val names = context.contentResolver.openInputStream(source)?.use { BackupArchive.extract(it.buffered(), staging) }
                ?: error("No se pudo leer la copia")
            require(names.isNotEmpty()) { "La copia está vacía" }
            for (name in names) {
                val staged = File(staging, name)
                if (name.startsWith("shared_prefs/") && name.endsWith(".xml")) {
                    restorePreferences(context, name.substringAfterLast('/').removeSuffix(".xml"), staged.readBytes())
                } else if (name.startsWith("files/")) {
                    val target = File(context.dataDir, name)
                    target.parentFile?.mkdirs()
                    staged.copyTo(target, overwrite = true)
                }
            }
        } finally {
            staging.deleteRecursively()
        }
    }

    private fun restorePreferences(context: Context, name: String, data: ByteArray) {
        val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
        val parser = Xml.newPullParser().apply { setInput(data.inputStream(), "utf-8") }
        var setName: String? = null
        val set = LinkedHashSet<String>()
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.END_TAG && parser.name == "set") {
                editor.putStringSet(setName, LinkedHashSet(set)); setName = null
                continue
            }
            if (parser.eventType != XmlPullParser.START_TAG) continue
            val key = parser.getAttributeValue(null, "name")
            val value = parser.getAttributeValue(null, "value")
            when (parser.name) {
                "string" -> if (setName != null) set += parser.nextText() else editor.putString(key, parser.nextText())
                "set" -> { setName = key; set.clear() }
                "int" -> editor.putInt(key, value.toInt())
                "long" -> editor.putLong(key, value.toLong())
                "float" -> editor.putFloat(key, value.toFloat())
                "boolean" -> editor.putBoolean(key, value.toBoolean())
            }
        }
        check(editor.commit()) { "No se pudieron guardar los ajustes" }
    }
}
