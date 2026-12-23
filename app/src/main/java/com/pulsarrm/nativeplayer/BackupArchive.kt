package com.pulsarrm.nativeplayer

import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * Copia de seguridad en formato tar, el mismo que produce `adb exec-out run-as … tar c shared_prefs files`, para poder traer
 * los datos de una instalación firmada con otra clave. Trabaja en flujo (los vídeos pueden ser grandes). Sin Android.
 */
object BackupArchive {
    private const val BLOCK = 512
    private const val MAX_ENTRY = 512L * 1024 * 1024
    private const val MAX_TOTAL = 4L * 1024 * 1024 * 1024

    /** Solo se admiten archivos dentro de estas dos carpetas y sin subir de nivel. */
    fun safeName(name: String): String? {
        val clean = name.removePrefix("./")
        if (!(clean.startsWith("files/") || clean.startsWith("shared_prefs/"))) return null
        if (clean.endsWith("/") || clean.split('/').any { it.isEmpty() || it == ".." || it == "." }) return null
        return clean
    }

    /** Escribe los archivos de [entries] (nombre dentro de la copia y archivo de origen). */
    fun write(out: OutputStream, entries: List<Pair<String, File>>) {
        for ((name, file) in entries) {
            val bytes = name.toByteArray(Charsets.UTF_8)
            if (bytes.size > 99) continue
            val size = file.length()
            val header = ByteArray(BLOCK)
            bytes.copyInto(header)
            fun field(offset: Int, width: Int, value: Long) =
                value.toString(8).padStart(width - 1, '0').toByteArray().copyInto(header, offset)
            field(100, 8, 384) // 0600
            field(108, 8, 0); field(116, 8, 0)
            field(124, 12, size)
            field(136, 12, 0)
            header[156] = '0'.code.toByte()
            "ustar".toByteArray().copyInto(header, 257)
            header.fill(' '.code.toByte(), 148, 156)
            field(148, 7, header.sumOf { it.toInt() and 0xFF }.toLong())
            out.write(header)
            file.inputStream().use { check(copy(it, out, size) == size) { "El archivo cambió durante la copia" } }
            out.write(ByteArray(((BLOCK - size % BLOCK) % BLOCK).toInt()))
        }
        out.write(ByteArray(BLOCK * 2))
    }

    /**
     * Extrae en [staging] los archivos admitidos y devuelve sus nombres. Lanza una excepción si está cortado o no es un tar,
     * de modo que quien llama no toca los datos reales hasta que todo se ha leído.
     */
    fun extract(input: InputStream, staging: File): List<String> {
        val names = ArrayList<String>()
        var total = 0L
        while (true) {
            val header = readBlock(input) ?: break
            if (header.all { it == 0.toByte() }) break
            val stored = text(header, 148, 8).trim().toLongOrNull(8) ?: error("No es una copia de seguridad")
            val actual = header.indices.sumOf { if (it in 148..155) 32 else header[it].toInt() and 0xFF }
            require(stored == actual.toLong()) { "No es una copia de seguridad" }
            val size = text(header, 124, 12).trim().toLong(8)
            require(size in 0..MAX_ENTRY) { "Archivo demasiado grande" }
            total += size
            require(total <= MAX_TOTAL) { "Copia demasiado grande" }
            val type = header[156].toInt()
            val name = if (type == 0 || type == '0'.code) safeName(text(header, 0, 100)) else null
            val target = name?.let { File(staging, it).apply { parentFile?.mkdirs() } }
            val written = if (target == null) copy(input, null, size) else target.outputStream().use { copy(input, it, size) }
            require(written == size) { "Copia incompleta" }
            val padding = (BLOCK - size % BLOCK) % BLOCK
            require(copy(input, null, padding) == padding) { "Copia incompleta" }
            if (name != null) names += name
        }
        return names
    }

    /** Copia como mucho [count] bytes (o los descarta si [out] es null); devuelve cuántos había. */
    private fun copy(input: InputStream, out: OutputStream?, count: Long): Long {
        val chunk = ByteArray(64 * 1024)
        var done = 0L
        while (done < count) {
            val n = input.read(chunk, 0, minOf(count - done, chunk.size.toLong()).toInt())
            if (n < 0) break
            out?.write(chunk, 0, n)
            done += n
        }
        return done
    }

    private fun readBlock(input: InputStream): ByteArray? {
        val block = ByteArray(BLOCK)
        var done = 0
        while (done < BLOCK) {
            val n = input.read(block, done, BLOCK - done)
            if (n < 0) return null
            done += n
        }
        return block
    }

    private fun text(header: ByteArray, offset: Int, width: Int): String {
        var end = offset
        while (end < offset + width && header[end] != 0.toByte()) end++
        return String(header, offset, end - offset, Charsets.UTF_8)
    }
}
