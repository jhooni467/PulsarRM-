package com.pulsarrm.nativeplayer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns

/** Tipo de fondo personalizado del reproductor grande. */
enum class PlayerBackgroundKind(val key: String, private val labelKey: String) {
    NONE("none", "Predeterminado"),
    IMAGE("image", "Imagen"),
    VIDEO("video", "Vídeo");

    val label: String get() = tr(labelKey)

    companion object {
        fun fromKey(key: String?): PlayerBackgroundKind = entries.firstOrNull { it.key == key } ?: NONE
    }
}

/**
 * Acceso a los archivos elegidos como fondo. No se copian al almacenamiento de la app: se conserva la URI con
 * un permiso persistente de lectura (selector nativo ACTION_OPEN_DOCUMENT) y se libera al quitar o cambiar el fondo.
 */
object PlayerBackgroundStore {
    const val DEFAULT_OPACITY = 70

    /** Intensidad inicial al activar el desenfoque (0 a 100). Por defecto el desenfoque está apagado. */
    const val DEFAULT_BLUR_LEVEL = 40

    /** Radio máximo (dp) con intensidad 100: suficiente para difuminar con claridad sin un coste excesivo. */
    const val MAX_BLUR_DP = 24f

    /** Convierte la intensidad 0–100 elegida en un radio de desenfoque en dp. */
    fun blurRadiusDp(level: Int): Float = level.coerceIn(0, 100) / 100f * MAX_BLUR_DP

    /** Tipos MIME que se ofrecen en el selector nativo. */
    val IMAGE_MIME_TYPES = arrayOf("image/*")
    val VIDEO_MIME_TYPES = arrayOf("video/*")

    /** El permiso persistente sigue concedido (se pierde si el archivo se borra o la app se reinstala). */
    fun hasPersistedAccess(context: Context, uri: Uri): Boolean =
        runCatching {
            context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
        }.getOrDefault(false)

    /** Conserva el acceso de lectura tras reiniciar. Devuelve false si el proveedor no lo permite. */
    fun takeAccess(context: Context, uri: Uri): Boolean =
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }.isSuccess

    fun releaseAccess(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /** null = el tipo es coherente (o el proveedor no lo informa); si no, mensaje para mostrar. */
    fun mimeProblem(context: Context, kind: PlayerBackgroundKind, uri: Uri): String? {
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty().lowercase()
        if (mime.isEmpty() || mime == "application/octet-stream") return null
        return when (kind) {
            PlayerBackgroundKind.IMAGE -> if (mime.startsWith("image/")) null else tr("El archivo elegido no es una imagen.")
            PlayerBackgroundKind.VIDEO -> if (mime.startsWith("video/")) null else tr("El archivo elegido no es un vídeo.")
            PlayerBackgroundKind.NONE -> null
        }
    }

    fun displayName(context: Context, uri: Uri): String? =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
}
