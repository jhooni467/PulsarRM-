package com.pulsarrm.nativeplayer

/** Reglas de la biblioteca sin dependencias de Android, para poder probarlas. */
object LibraryLogic {
    const val SHORT_TRACK_MS = 60_000L

    /** Corta = duración conocida y menor de un minuto. Una duración desconocida (0) no es «corta»: no se oculta. */
    fun isShortTrack(durationMs: Long): Boolean = durationMs in 1 until SHORT_TRACK_MS

    /** Huella de un archivo tal como lo anuncia su proveedor. */
    data class FileStamp(val size: Long, val modified: Long)

    data class ScanPlan(val reuse: Set<String>, val read: Set<String>, val removed: Set<String>)

    /**
     * Escaneo incremental: solo se vuelven a leer los archivos nuevos o cuyo tamaño o fecha cambiaron.
     * [cached] y [listed] van indexados por la misma clave (la URI del documento).
     */
    fun plan(cached: Map<String, FileStamp>, listed: Map<String, FileStamp>): ScanPlan {
        val reuse = LinkedHashSet<String>()
        val read = LinkedHashSet<String>()
        for ((key, stamp) in listed) if (cached[key] == stamp) reuse += key else read += key
        return ScanPlan(reuse, read, cached.keys - listed.keys)
    }
}
