package com.pulsarrm.nativeplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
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
                o.optString("cover").takeIf { it.isNotBlank() },
                readBackground(o.optJSONObject("background"))
            )
        }
    }

    fun save(context: Context, playlists: List<UserPlaylist>) {
        val array = JSONArray()
        playlists.forEach { p ->
            array.put(
                JSONObject().put("id", p.id).put("name", p.name).put("cover", p.cover ?: "").put("background", writeBackground(p.background))
                    .put("tracks", JSONArray().apply { p.trackIds.forEach { put(it) } })
            )
        }
        val temp = File(context.filesDir, "$FILE.tmp")
        temp.writeText(array.toString())
        check(temp.renameTo(File(context.filesDir, FILE))) { tr("No se pudieron guardar las listas") }
    }

    private fun writeBackground(b: PlaylistBackground): JSONObject = JSONObject()
        .put("kind", b.kind.name).put("color", b.color).put("color2", b.color2).put("media", b.media ?: "")
        .put("zoom", b.zoom.toDouble()).put("x", b.x.toDouble()).put("y", b.y.toDouble())
        .put("blur", b.blur.toDouble()).put("dim", b.dim.toDouble()).put("opacity", b.opacity.toDouble())

    private fun readBackground(o: JSONObject?): PlaylistBackground {
        if (o == null) return PlaylistBackground()
        val d = PlaylistBackground()
        fun value(key: String, default: Float) = o.optDouble(key, default.toDouble()).toFloat()
        return PlaylistBackground(
            BackgroundKind.entries.firstOrNull { it.name == o.optString("kind") } ?: BackgroundKind.DEFAULT,
            o.optLong("color", d.color), o.optLong("color2", d.color2), o.optString("media").takeIf { it.isNotBlank() },
            value("zoom", d.zoom), value("x", d.x), value("y", d.y), value("blur", d.blur), value("dim", d.dim),
            value("opacity", d.opacity)
        ).sanitized()
    }

    private const val BACKGROUNDS = "playlist_backgrounds"
    private const val MAX_MEDIA = 200L * 1024 * 1024
    fun backgroundFile(context: Context, name: String): File = File(File(context.filesDir, BACKGROUNDS), name)
    fun posterFile(context: Context, name: String): File = backgroundFile(context, "$name.jpg")

    /**
     * Copia la imagen o el vídeo dentro de la app (así sigue disponible aunque se mueva el original o se pierda el permiso).
     * De un vídeo se guarda además un fotograma, que se muestra si no se puede reproducir. Devuelve el nombre o null.
     */
    fun importBackground(context: Context, uri: Uri, video: Boolean): String? {
        val name = newId() + if (video) ".vid" else ".img"
        val target = backgroundFile(context, name)
        return runCatching {
            target.parentFile?.mkdirs()
            val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        check(total <= MAX_MEDIA) { "Archivo demasiado grande" }
                        output.write(buffer, 0, n)
                    }
                    total
                }
            } ?: 0L
            check(copied > 0) { "Archivo vacío" }
            if (video) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(target.path)
                    val frame = checkNotNull(retriever.getFrameAtTime(0L)) { "Sin pista de vídeo" }
                    posterFile(context, name).outputStream().use { frame.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                } finally {
                    retriever.release()
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(target.path, bounds)
                check(bounds.outWidth > 0) { "No es una imagen" }
            }
            name
        }.onFailure { deleteBackground(context, name) }.getOrNull()
    }

    fun deleteBackground(context: Context, name: String?) {
        if (name == null) return
        backgroundFile(context, name).delete()
        posterFile(context, name).delete()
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
