package com.pulsarrm.nativeplayer

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream

/** Tipo de vídeo en bucle que se puede asociar a una canción. */
enum class MotionMediaKind(val prefix: String, private val labelKey: String) {
    /** Vídeo vertical a pantalla completa detrás del reproductor. */
    CANVAS("canvas", "Canvas"),

    /** Vídeo corto que sustituye a la portada cuadrada. */
    COVER("cover", "Portada animada");

    val label: String get() = tr(labelKey)
}

/**
 * Canvas y portadas animadas por canción. Los vídeos se copian al almacenamiento privado de la app
 * (nunca se modifica el audio ni se suben a ningún servicio) y se reproducen en bucle y sin sonido.
 */
object MotionMediaStore {
    private const val DIRECTORY = "motion-media"
    const val MAX_BYTES = 200L * 1024L * 1024L
    private const val MAX_DURATION_MS = 5L * 60L * 1000L

    // Los contenedores que Media3 sabe leer; la extensión solo es una pista, ExoPlayer detecta el formato real.
    private val extensionsByMime = mapOf(
        "video/mp4" to "mp4",
        "video/mpeg4" to "mp4",
        "video/x-m4v" to "m4v",
        "video/webm" to "webm",
        "video/x-matroska" to "mkv",
        "video/quicktime" to "mov",
        "video/3gpp" to "3gp",
        "video/3gpp2" to "3g2",
        "video/mp2ts" to "ts",
        "video/avi" to "avi",
        "video/x-msvideo" to "avi",
        "video/mpeg" to "mpg",
        "video/ogg" to "ogv",
        "video/x-flv" to "flv"
    )
    private val knownExtensions = extensionsByMime.values.toSet() + setOf("m2ts", "mts", "hevc", "h264")

    private fun directory(context: Context): File = File(context.filesDir, DIRECTORY)

    /** Zona temporal: los vídeos elegidos en el editor esperan aquí hasta pulsar «Guardar». */
    fun stagingDirectory(context: Context): File = File(context.cacheDir, "motion-staging")

    /** Pasa un vídeo de la zona temporal al definitivo, sustituyendo el anterior. */
    fun commit(context: Context, kind: MotionMediaKind, trackId: Long, staged: File): Boolean {
        val dir = directory(context)
        if (!staged.exists() || !(dir.exists() || dir.mkdirs()) || !remove(context, kind, trackId)) return false
        val target = File(dir, staged.name)
        if (!staged.renameTo(target)) {
            runCatching { staged.copyTo(target, overwrite = true) }.onFailure { target.delete(); return false }
            staged.delete()
        }
        return true
    }

    fun file(context: Context, kind: MotionMediaKind, trackId: Long): File? =
        directory(context).listFiles { candidate ->
            candidate.isFile && candidate.name.startsWith("${kind.prefix}-$trackId.")
        }?.firstOrNull()

    /** Borra el vídeo de la canción. Devuelve false si algún archivo no se pudo borrar. */
    fun remove(context: Context, kind: MotionMediaKind, trackId: Long, folder: File = directory(context)): Boolean {
        val files = folder.listFiles { candidate -> candidate.name.startsWith("${kind.prefix}-$trackId.") }
            ?: return true
        var allDeleted = true
        files.forEach { if (!it.delete() && it.exists()) allDeleted = false }
        return allDeleted
    }

    /** Copia y valida un vídeo. Lanza IllegalArgumentException/IllegalStateException con un mensaje apto para mostrar. */
    fun import(context: Context, kind: MotionMediaKind, trackId: Long, uri: Uri, into: File = directory(context)): File {
        val resolver = context.contentResolver
        val displayName = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull().orEmpty()
        val mime = runCatching { resolver.getType(uri) }.getOrNull().orEmpty().lowercase()
        val nameExtension = displayName.substringAfterLast('.', "").lowercase().takeIf { it.length in 2..5 && it.all(Char::isLetterOrDigit) }
        val looksLikeVideo = mime.startsWith("video/") || nameExtension in knownExtensions
        val extension = nameExtension?.takeIf { it in knownExtensions }
            ?: extensionsByMime[mime]
            ?: if (looksLikeVideo) "mp4" else null

        val dir = into
        check(dir.exists() || dir.mkdirs()) { tr("No se pudo crear la carpeta de vídeos.") }
        // El temporal NO puede empezar por «canvas-<id>.» o «cover-<id>.»: remove() lo borraría antes de renombrarlo.
        val partial = File(dir, ".import-${kind.prefix}-$trackId.tmp")
        try {
            var total = 0L
            val input = resolver.openInputStream(uri) ?: error(tr("No se pudo abrir el archivo seleccionado."))
            input.use { source ->
                FileOutputStream(partial).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_BYTES) { tr("El vídeo supera el límite de 200 MB. Usa un clip más corto.") }
                        output.write(buffer, 0, count)
                    }
                }
            }
            require(total > 0L) { tr("El archivo está vacío.") }
            val verdict = inspect(partial)
            if (verdict == Verdict.NO_VIDEO) throw IllegalArgumentException(tr("El archivo no contiene una pista de vídeo."))
            if (verdict == Verdict.UNREADABLE && !looksLikeVideo) {
                throw IllegalArgumentException(tr("El archivo no parece un vídeo. Elige otro archivo."))
            }
            if (verdict == Verdict.TOO_LONG) throw IllegalArgumentException(tr("El vídeo dura más de 5 minutos. Usa un clip corto en bucle."))
            remove(context, kind, trackId, dir)
            val destination = File(dir, "${kind.prefix}-$trackId.${extension ?: "mp4"}")
            if (!partial.renameTo(destination)) {
                // Si renombrar falla (p. ej. otro volumen), se copia y se borra el temporal.
                partial.copyTo(destination, overwrite = true)
                partial.delete()
            }
            check(destination.isFile && destination.length() > 0L) { tr("No se pudo guardar el vídeo.") }
            return destination
        } catch (error: Throwable) {
            partial.delete()
            throw error
        }
    }

    private enum class Verdict { OK, NO_VIDEO, TOO_LONG, UNREADABLE }

    private fun inspect(file: File): Verdict {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            when {
                hasVideo != null && hasVideo != "yes" -> Verdict.NO_VIDEO
                duration > MAX_DURATION_MS -> Verdict.TOO_LONG
                else -> Verdict.OK
            }
        } catch (error: Exception) {
            // MediaMetadataRetriever no lee algunos contenedores que ExoPlayer sí reproduce (MKV, TS…).
            Verdict.UNREADABLE
        } finally {
            runCatching { retriever.release() }
        }
    }
}
