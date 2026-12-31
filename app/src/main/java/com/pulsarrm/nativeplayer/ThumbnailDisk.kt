package com.pulsarrm.nativeplayer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/** Miniaturas guardadas en el almacenamiento privado, con un tope de tamaño (se borran las menos usadas). */
class ThumbnailDisk(private val folder: File, private val maxBytes: Long = 80L * 1024 * 1024) {
    private var written = 0

    private fun file(id: Long, px: Int, stamp: String) = File(folder, "${id}_${px}_$stamp.jpg")

    fun read(id: Long, px: Int, stamp: String, compact: Boolean): Bitmap? {
        val source = file(id, px, stamp)
        if (!source.exists()) return null
        // Las filas usan 16 bits por píxel: la mitad de memoria, así caben el doble de carátulas.
        val options = BitmapFactory.Options().apply { if (compact) inPreferredConfig = Bitmap.Config.RGB_565 }
        val bitmap = BitmapFactory.decodeFile(source.path, options)
        if (bitmap == null) source.delete() else source.setLastModified(System.currentTimeMillis())
        return bitmap
    }

    @Synchronized
    fun write(id: Long, px: Int, stamp: String, bitmap: Bitmap) {
        runCatching {
            if (!folder.exists() && !folder.mkdirs()) return
            val target = file(id, px, stamp)
            val temp = File(folder, target.name + ".tmp")
            temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            if (!temp.renameTo(target)) temp.delete()
            if (++written % 100 == 0) prune()
        }
    }

    fun remove(id: Long) {
        folder.listFiles { f -> f.name.startsWith("${id}_") }?.forEach { it.delete() }
    }

    private fun prune() {
        val files = folder.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        var total = 0L
        files.forEach { total += it.length(); if (total > maxBytes) it.delete() }
    }
}
