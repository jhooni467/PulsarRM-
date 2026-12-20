package com.pulsarrm.nativeplayer

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.Locale

/**
 * Extrae letras incrustadas en las etiquetas del propio archivo de audio, sin dependencias nuevas:
 *  - MP3 (ID3v2.2/2.3/2.4): fotogramas USLT (texto) y SYLT (sincronizado, convertido a LRC).
 *  - FLAC, OGG Vorbis y Opus: comentarios Vorbis LYRICS / UNSYNCEDLYRICS / SYNCEDLYRICS.
 *  - MP4/M4A/AAC: átomo ©lyr.
 * Devuelve el texto tal como está guardado (LRC, texto plano, Apple Music…); LyricsParser lo interpreta después.
 * Si el formato no admite letras, o el archivo no las tiene, devuelve null.
 */
object EmbeddedLyricsReader {
    private const val TAG = "PulsarLyrics"
    private const val MAX_TEXT_CHARS = 2 * 1024 * 1024
    private const val MAX_TAG_BYTES = 24 * 1024 * 1024
    private const val MAX_OGG_PAGES = 600
    private val timedLine = Regex("""\[\d{1,3}:\d{2}""")

    fun read(context: Context, uri: Uri): String? {
        return try {
            val descriptor = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
            val text = ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
                val source = Source(input.channel)
                val head = source.read(0, 12)
                when {
                    head == null || head.size < 8 -> null
                    head.startsWithAscii("ID3") -> readId3(source)
                    head.startsWithAscii("fLaC") -> readFlac(source)
                    head.startsWithAscii("OggS") -> readOgg(source)
                    String(head, 4, 4, Charsets.ISO_8859_1) == "ftyp" -> readMp4(source)
                    else -> null
                }
            }
            text?.trim()?.takeIf { it.isNotBlank() && it.length <= MAX_TEXT_CHARS }
        } catch (error: Throwable) {
            Log.w(TAG, "No se pudieron leer las letras incrustadas de $uri", error)
            null
        }
    }

    // ---------------------------------------------------------------- acceso aleatorio

    private class Source(private val channel: FileChannel) {
        val size: Long = channel.size()

        fun read(position: Long, length: Int): ByteArray? {
            if (length < 0 || position < 0L) return null
            if (length == 0) return ByteArray(0)
            if (position >= size) return null
            val count = minOf(length.toLong(), size - position).toInt()
            val buffer = ByteBuffer.allocate(count)
            var offset = position
            while (buffer.hasRemaining()) {
                val read = channel.read(buffer, offset)
                if (read < 0) break
                offset += read
            }
            return buffer.array().copyOf(buffer.position())
        }
    }

    private fun ByteArray.startsWithAscii(prefix: String): Boolean =
        size >= prefix.length && prefix.indices.all { this[it].toInt() == prefix[it].code }

    // ---------------------------------------------------------------- ID3v2

    private fun readId3(source: Source): String? {
        val header = source.read(0, 10) ?: return null
        if (header.size < 10) return null
        val major = header[3].toInt() and 0xFF
        if (major !in 2..4) return null
        val flags = header[5].toInt() and 0xFF
        val tagSize = synchsafe(header, 6)
        if (tagSize <= 0 || tagSize > MAX_TAG_BYTES) return null
        var data = source.read(10L, tagSize) ?: return null
        val headerUnsync = (flags and 0x80) != 0
        if (headerUnsync && major < 4) data = deunsync(data)

        var position = 0
        if (major >= 3 && (flags and 0x40) != 0 && data.size >= 4) {
            val extendedSize = if (major == 3) bigEndian(data, 0, 4) else synchsafe(data, 0)
            if (extendedSize < 0) return null
            position = if (major == 3) 4 + extendedSize else extendedSize
        }

        val idLength = if (major == 2) 3 else 4
        val headLength = if (major == 2) 6 else 10
        val plain = ArrayList<String>()
        val synced = ArrayList<String>()

        while (position + headLength <= data.size) {
            if (data[position].toInt() == 0) break
            val id = String(data, position, idLength, Charsets.ISO_8859_1)
            val size = when (major) {
                2 -> bigEndian(data, position + 3, 3)
                3 -> bigEndian(data, position + 4, 4)
                else -> synchsafe(data, position + 4)
            }
            val start = position + headLength
            if (size < 0 || start + size > data.size) break
            position = start + size

            val wanted = id == "USLT" || id == "ULT" || id == "SYLT" || id == "SLT"
            if (!wanted) continue

            var body = data.copyOfRange(start, start + size)
            if (major >= 3) {
                val formatFlags = data[start - 1].toInt() and 0xFF
                if (major == 3) {
                    if ((formatFlags and 0xC0) != 0) continue
                    if ((formatFlags and 0x20) != 0 && body.isNotEmpty()) body = body.copyOfRange(1, body.size)
                } else {
                    if ((formatFlags and 0x0C) != 0) continue
                    if ((formatFlags and 0x40) != 0 && body.isNotEmpty()) body = body.copyOfRange(1, body.size)
                    if ((formatFlags and 0x01) != 0 && body.size >= 4) body = body.copyOfRange(4, body.size)
                    if (headerUnsync || (formatFlags and 0x02) != 0) body = deunsync(body)
                }
            }

            when (id) {
                "USLT", "ULT" -> parseUslt(body)?.let { plain += it }
                else -> parseSylt(body)?.let { synced += it }
            }
        }

        return plain.firstOrNull { timedLine.containsMatchIn(it) }
            ?: synced.firstOrNull { it.isNotBlank() }
            ?: plain.firstOrNull { it.isNotBlank() }
    }

    private fun parseUslt(body: ByteArray): String? {
        if (body.size < 5) return null
        val encoding = body[0].toInt() and 0xFF
        val textStart = skipTerminated(body, 4, encoding)
        return decodeText(body, textStart, body.size, encoding).takeIf { it.isNotBlank() }
    }

    private fun parseSylt(body: ByteArray): String? {
        if (body.size < 7) return null
        val encoding = body[0].toInt() and 0xFF
        val timestampFormat = body[4].toInt() and 0xFF
        // Solo se pueden convertir marcas en milisegundos; las marcas por fotograma MPEG no se inventan.
        if (timestampFormat != 2) return null
        var index = skipTerminated(body, 6, encoding)
        val entries = ArrayList<Pair<Long, String>>()
        while (index < body.size) {
            val end = findTerminator(body, index, encoding)
            val text = decodeText(body, index, end, encoding)
            index = end + terminatorLength(encoding)
            if (index + 4 > body.size) break
            val time = bigEndian(body, index, 4).toLong() and 0xFFFFFFFFL
            index += 4
            entries += time to text
        }
        if (entries.isEmpty()) return null

        val hasBreaks = entries.any { it.second.contains('\n') || it.second.contains('\r') }
        val lines = ArrayList<Pair<Long, String>>()
        if (!hasBreaks) {
            entries.forEach { (time, text) -> if (text.isNotBlank()) lines += time to text.trim() }
        } else {
            val current = StringBuilder()
            var lineStart = -1L
            fun flush() {
                val value = current.toString().trim()
                if (value.isNotEmpty() && lineStart >= 0L) lines += lineStart to value
                current.setLength(0)
                lineStart = -1L
            }
            for ((time, text) in entries) {
                if (text.startsWith("\n") || text.startsWith("\r")) flush()
                if (lineStart < 0L) lineStart = time
                current.append(text.replace("\r", "").replace("\n", ""))
                if (text.endsWith("\n") || text.endsWith("\r")) flush()
            }
            flush()
        }
        if (lines.isEmpty()) return null
        return lines.joinToString("\n") { (time, text) -> "[" + lrcTime(time) + "]" + text }
    }

    private fun lrcTime(ms: Long): String {
        val minutes = ms / 60_000L
        val seconds = (ms / 1_000L) % 60L
        val hundredths = (ms % 1_000L) / 10L
        return String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, hundredths)
    }

    private fun terminatorLength(encoding: Int): Int = if (encoding == 1 || encoding == 2) 2 else 1

    /** Índice del terminador (o del final de los datos si no hay). */
    private fun findTerminator(data: ByteArray, from: Int, encoding: Int): Int {
        var index = from
        if (terminatorLength(encoding) == 2) {
            while (index + 1 < data.size) {
                if (data[index].toInt() == 0 && data[index + 1].toInt() == 0) return index
                index += 2
            }
            return data.size
        }
        while (index < data.size) {
            if (data[index].toInt() == 0) return index
            index++
        }
        return data.size
    }

    private fun skipTerminated(data: ByteArray, from: Int, encoding: Int): Int =
        minOf(findTerminator(data, from, encoding) + terminatorLength(encoding), data.size)

    private fun decodeText(data: ByteArray, start: Int, end: Int, encoding: Int): String {
        if (start >= end) return ""
        val slice = data.copyOfRange(start, minOf(end, data.size))
        val text = when (encoding) {
            1 -> when {
                slice.size >= 2 && slice[0] == 0xFF.toByte() && slice[1] == 0xFE.toByte() ->
                    String(slice, 2, slice.size - 2, Charsets.UTF_16LE)
                slice.size >= 2 && slice[0] == 0xFE.toByte() && slice[1] == 0xFF.toByte() ->
                    String(slice, 2, slice.size - 2, Charsets.UTF_16BE)
                else -> String(slice, Charsets.UTF_16LE)
            }
            2 -> String(slice, Charsets.UTF_16BE)
            3 -> String(slice, Charsets.UTF_8)
            // Muchas etiquetas «ISO-8859-1» realmente guardan UTF-8: se prueba UTF-8 y se cae a Windows-1252.
            else -> LyricsParser.decode(slice)
        }
        return text.replace("\u0000", "")
    }

    private fun deunsync(data: ByteArray): ByteArray {
        val output = ByteArrayOutputStream(data.size)
        var index = 0
        while (index < data.size) {
            val value = data[index]
            output.write(value.toInt())
            index += if (value == 0xFF.toByte() && index + 1 < data.size && data[index + 1].toInt() == 0) 2 else 1
        }
        return output.toByteArray()
    }

    private fun synchsafe(data: ByteArray, offset: Int): Int {
        if (offset < 0 || offset + 4 > data.size) return -1
        return ((data[offset].toInt() and 0x7F) shl 21) or
            ((data[offset + 1].toInt() and 0x7F) shl 14) or
            ((data[offset + 2].toInt() and 0x7F) shl 7) or
            (data[offset + 3].toInt() and 0x7F)
    }

    private fun bigEndian(data: ByteArray, offset: Int, length: Int): Int {
        if (offset < 0 || offset + length > data.size) return -1
        var value = 0
        for (i in 0 until length) value = (value shl 8) or (data[offset + i].toInt() and 0xFF)
        return value
    }

    // ---------------------------------------------------------------- FLAC / Vorbis / Opus

    private fun readFlac(source: Source): String? {
        var position = 4L
        while (true) {
            val header = source.read(position, 4) ?: return null
            if (header.size < 4) return null
            val last = (header[0].toInt() and 0x80) != 0
            val type = header[0].toInt() and 0x7F
            val length = bigEndian(header, 1, 3)
            if (length < 0) return null
            if (type == 4) {
                if (length > MAX_TAG_BYTES) return null
                val block = source.read(position + 4L, length) ?: return null
                return vorbisLyrics(block, 0)
            }
            position += 4L + length
            if (last) return null
        }
    }

    private fun readOgg(source: Source): String? {
        var position = 0L
        val packet = ByteArrayOutputStream()
        var packets = 0
        var pages = 0
        while (pages < MAX_OGG_PAGES) {
            val header = source.read(position, 27) ?: return null
            if (header.size < 27 || !header.startsWithAscii("OggS")) return null
            val segmentCount = header[26].toInt() and 0xFF
            val lacing = source.read(position + 27L, segmentCount) ?: return null
            if (lacing.size < segmentCount) return null
            val bodyLength = lacing.sumOf { it.toInt() and 0xFF }
            val bodyStart = position + 27L + segmentCount
            val body = source.read(bodyStart, bodyLength) ?: return null
            if (body.size < bodyLength) return null

            var offset = 0
            for (value in lacing) {
                val length = value.toInt() and 0xFF
                packet.write(body, offset, length)
                offset += length
                if (length < 255) {
                    val bytes = packet.toByteArray()
                    packet.reset()
                    packets++
                    val commentsOffset = when {
                        bytes.size > 7 && bytes[0].toInt() == 3 && String(bytes, 1, 6, Charsets.ISO_8859_1) == "vorbis" -> 7
                        bytes.size > 8 && String(bytes, 0, 8, Charsets.ISO_8859_1) == "OpusTags" -> 8
                        packets >= 2 && bytes.size > 4 && (bytes[0].toInt() and 0x7F) == 4 -> 4 // Ogg FLAC
                        else -> -1
                    }
                    if (commentsOffset > 0) return vorbisLyrics(bytes, commentsOffset)
                    if (packets >= 3) return null
                } else if (packet.size() > MAX_TAG_BYTES) {
                    return null
                }
            }
            position = bodyStart + bodyLength
            pages++
        }
        return null
    }

    private fun vorbisLyrics(block: ByteArray, offset: Int): String? {
        fun littleEndian(at: Int): Int {
            if (at < 0 || at + 4 > block.size) return -1
            return (block[at].toInt() and 0xFF) or
                ((block[at + 1].toInt() and 0xFF) shl 8) or
                ((block[at + 2].toInt() and 0xFF) shl 16) or
                ((block[at + 3].toInt() and 0xFF) shl 24)
        }

        var position = offset
        val vendorLength = littleEndian(position)
        if (vendorLength < 0) return null
        position += 4 + vendorLength
        val count = littleEndian(position)
        if (count < 0) return null
        position += 4

        val candidates = ArrayList<String>()
        for (index in 0 until count) {
            val length = littleEndian(position)
            if (length < 0 || position + 4 + length > block.size) break
            val entry = String(block, position + 4, length, Charsets.UTF_8)
            position += 4 + length
            val separator = entry.indexOf('=')
            if (separator <= 0) continue
            val key = entry.substring(0, separator).trim().uppercase(Locale.ROOT)
            if (key in LYRIC_KEYS) {
                val value = entry.substring(separator + 1)
                if (value.isNotBlank()) candidates += value
            }
        }
        return candidates.firstOrNull { timedLine.containsMatchIn(it) } ?: candidates.firstOrNull()
    }

    private val LYRIC_KEYS = setOf(
        "LYRICS", "UNSYNCEDLYRICS", "UNSYNCED LYRICS", "SYNCEDLYRICS", "SYNCED LYRICS", "LYRICS_SYNCED", "LYRICS-SYNCED"
    )

    // ---------------------------------------------------------------- MP4 / M4A

    private fun readMp4(source: Source): String? {
        val moov = findAtom(source, 0L, source.size, "moov") ?: return null
        val udta = findAtom(source, moov.first, moov.second, "udta") ?: return null
        val meta = findAtom(source, udta.first, udta.second, "meta") ?: return null
        // «meta» es una caja completa: 4 bytes de versión/banderas antes de sus hijos.
        val ilst = findAtom(source, meta.first + 4L, meta.second, "ilst") ?: return null
        val lyrics = findAtom(source, ilst.first, ilst.second, "\u00A9lyr") ?: return null
        val data = findAtom(source, lyrics.first, lyrics.second, "data") ?: return null
        val length = data.second - data.first - 8L
        if (length <= 0L || length > MAX_TAG_BYTES) return null
        val bytes = source.read(data.first + 8L, length.toInt()) ?: return null
        return String(bytes, Charsets.UTF_8)
    }

    /** Devuelve (inicio, fin) del contenido del primer átomo hijo con ese tipo dentro de [start, end). */
    private fun findAtom(source: Source, start: Long, end: Long, type: String): Pair<Long, Long>? {
        var position = start
        while (position + 8L <= end) {
            val header = source.read(position, 16) ?: return null
            if (header.size < 8) return null
            var size = bigEndian(header, 0, 4).toLong() and 0xFFFFFFFFL
            val name = String(header, 4, 4, Charsets.ISO_8859_1)
            var headerLength = 8L
            if (size == 1L) {
                if (header.size < 16) return null
                size = (bigEndian(header, 8, 4).toLong() shl 32) or (bigEndian(header, 12, 4).toLong() and 0xFFFFFFFFL)
                headerLength = 16L
            } else if (size == 0L) {
                size = end - position
            }
            if (size < headerLength) return null
            if (name == type) return (position + headerLength) to minOf(position + size, end)
            position += size
        }
        return null
    }
}
