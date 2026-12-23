package com.pulsarrm.nativeplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import org.json.JSONObject
import java.io.File

/** Cambio de portada elegido en el editor. */
sealed interface CoverEdit {
    data object Keep : CoverEdit
    data object Remove : CoverEdit
    data class Replace(val uri: Uri) : CoverEdit
}

/**
 * Metadatos personalizados de una canción. Viven solo dentro de PulsarRM+:
 * el archivo de audio original nunca se modifica.
 */
data class TrackOverride(
    val title: String,
    val artist: String,
    val album: String,
    /** Ruta de la portada propia (copia dentro del almacenamiento privado de la app), si existe. */
    val coverPath: String? = null,
    /** La persona quitó la portada: no se debe mostrar la incrustada del archivo. */
    val coverRemoved: Boolean = false
)

object TrackMetadataStore {
    private const val PREFS = "pulsar_track_metadata"
    private const val KEY_OVERRIDES = "overrides_v1"
    private const val COVER_DIR = "track_covers"
    private const val MAX_COVER_SIDE = 1080

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Volatile private var cached: Map<Long, TrackOverride>? = null

    @Synchronized
    fun all(context: Context): Map<Long, TrackOverride> {
        cached?.let { return it }
        val json = runCatching { JSONObject(prefs(context).getString(KEY_OVERRIDES, "{}") ?: "{}") }
            .getOrDefault(JSONObject())
        val result = HashMap<Long, TrackOverride>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val id = key.toLongOrNull() ?: continue
            val item = json.optJSONObject(key) ?: continue
            result[id] = TrackOverride(
                title = item.optString("title"),
                artist = item.optString("artist"),
                album = item.optString("album"),
                coverPath = item.optString("coverPath").takeIf { it.isNotBlank() },
                coverRemoved = item.optBoolean("coverRemoved", false)
            )
        }
        cached = result
        return result
    }

    fun get(context: Context, trackId: Long): TrackOverride? = all(context)[trackId]

    @Synchronized
    fun save(context: Context, trackId: Long, value: TrackOverride) {
        val json = runCatching { JSONObject(prefs(context).getString(KEY_OVERRIDES, "{}") ?: "{}") }
            .getOrDefault(JSONObject())
        json.put(
            trackId.toString(),
            JSONObject()
                .put("title", value.title)
                .put("artist", value.artist)
                .put("album", value.album)
                .put("coverPath", value.coverPath ?: "")
                .put("coverRemoved", value.coverRemoved)
        )
        // commit() y no apply(): el cambio debe quedar guardado aunque el sistema cierre la app justo después.
        val saved = prefs(context).edit().putString(KEY_OVERRIDES, json.toString()).commit()
        cached = null
        if (!saved) throw IllegalStateException(tr("No se pudieron guardar los cambios."))
    }

    /** Portada propia de la canción, si la persona eligió una y el archivo sigue existiendo. */
    fun coverFile(context: Context, trackId: Long): File? {
        val path = get(context, trackId)?.coverPath ?: return null
        return File(path).takeIf { it.isFile && it.length() > 0L }
    }

    fun isCoverRemoved(context: Context, trackId: Long): Boolean =
        get(context, trackId)?.coverRemoved == true

    /** Copia la imagen elegida al almacenamiento privado, reducida y en JPEG. Devuelve la ruta final. */
    fun importCover(context: Context, trackId: Long, source: Uri): String {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = resolver.openInputStream(source)
            ?: throw IllegalStateException(tr("No se pudo abrir la imagen seleccionada."))
        // Con inJustDecodeBounds decodeStream devuelve null a propósito: solo se leen las dimensiones.
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalArgumentException(tr("El archivo seleccionado no es una imagen compatible."))
        }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MAX_COVER_SIDE && bounds.outHeight / (sample * 2) >= MAX_COVER_SIDE) {
            sample *= 2
        }
        val decoded = resolver.openInputStream(source)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw IllegalArgumentException(tr("No se pudo leer la imagen seleccionada."))

        val scale = minOf(1f, MAX_COVER_SIDE.toFloat() / maxOf(decoded.width, decoded.height))
        val finalBitmap = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else decoded

        val directory = File(context.filesDir, COVER_DIR).apply { mkdirs() }
        // Un nombre nuevo en cada cambio evita que cachés antiguas muestren la portada anterior.
        val target = File(directory, "cover_${trackId}_${System.currentTimeMillis()}.jpg")
        val temporary = File(directory, target.name + ".tmp")
        try {
            temporary.outputStream().use { finalBitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            if (temporary.length() <= 0L || !temporary.renameTo(target)) {
                throw IllegalStateException(tr("No se pudo guardar la portada."))
            }
        } finally {
            if (temporary.exists()) temporary.delete()
            if (finalBitmap !== decoded) finalBitmap.recycle()
            decoded.recycle()
        }
        // Se conserva solo la portada vigente de esta canción.
        directory.listFiles { file -> file.name.startsWith("cover_${trackId}_") && file != target }
            ?.forEach { it.delete() }
        return target.absolutePath
    }

    fun deleteCover(context: Context, trackId: Long) {
        File(context.filesDir, COVER_DIR)
            .listFiles { file -> file.name.startsWith("cover_${trackId}_") }
            ?.forEach { it.delete() }
    }
}
