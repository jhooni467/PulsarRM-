package com.pulsarrm.nativeplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Listas propias en files/playlists.json; las portadas se copian recortadas a la app (no dependen del archivo original). */
object PlaylistStore {
    private const val FILE = "playlists.json"
    private const val COVERS = "playlist_covers"

    fun load(context: Context): List<UserPlaylist> {
        val array = runCatching { JSONArray(File(context.filesDir, FILE).readText()) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val ids = o.optJSONArray("tracks") ?: JSONArray()
            UserPlaylist(
                o.optString("id"), o.optString("name"), (0 until ids.length()).map { ids.getLong(it) },
                o.optString("cover").takeIf { it.isNotBlank() }
            )
        }
    }

    fun save(context: Context, playlists: List<UserPlaylist>) {
        val array = JSONArray()
        playlists.forEach { p ->
            array.put(
                JSONObject().put("id", p.id).put("name", p.name).put("cover", p.cover ?: "")
                    .put("tracks", JSONArray().apply { p.trackIds.forEach { put(it) } })
            )
        }
        val temp = File(context.filesDir, "$FILE.tmp")
        temp.writeText(array.toString())
        check(temp.renameTo(File(context.filesDir, FILE))) { tr("No se pudieron guardar las listas") }
    }

    fun newId(): String = UUID.randomUUID().toString()
    fun coverFile(context: Context, name: String): File = File(File(context.filesDir, COVERS), name)

    /** Imagen reducida (máx. ~1600 px) y ya girada según sus datos EXIF; null si no se puede leer. */
    fun decode(context: Context, uri: Uri): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1600) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: return@runCatching null
        val degrees = context.contentResolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        if (degrees == 0f) bitmap
        else Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true)
    }.getOrNull()

    /**
     * Guarda el recorte cuadrado elegido. [zoom] ≥ 1 sobre el encaje que cubre el cuadrado; [offsetX]/[offsetY] son el
     * desplazamiento como fracción del lado del cuadrado.
     */
    fun saveCover(context: Context, source: Bitmap, zoom: Float, offsetX: Float, offsetY: Float): String {
        val side = 720
        val output = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val scale = side.toFloat() / minOf(source.width, source.height) * zoom
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postTranslate((side - source.width * scale) / 2f + offsetX * side, (side - source.height * scale) / 2f + offsetY * side)
        }
        Canvas(output).drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        val name = "${newId()}.jpg"
        val target = coverFile(context, name)
        target.parentFile?.mkdirs()
        target.outputStream().use { check(output.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
        return name
    }

    fun deleteCover(context: Context, name: String?) {
        if (name != null) coverFile(context, name).delete()
    }
}
