package com.pulsarrm.nativeplayer

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.CharacterCodingException
import java.util.Locale

data class LyricsDocument(
    val lines: List<SyncedLyricLine>,
    val synced: Boolean,
    val format: String,
    val hasWordTiming: Boolean,
    val hasVoices: Boolean,
    val hasBackground: Boolean
) {
    companion object {
        val EMPTY = LyricsDocument(emptyList(), false, "", false, false, false)
    }
}

/** Parser local para LRC, LRC por palabra, voces Apple Music, SRT, WebVTT, TTML y texto plano. */
object LyricsParser {
    private val lineTag = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:,](\d{1,3}))?\]""")
    private val inlineTag = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:,](\d{1,3}))?>|\[(\d{1,3}):(\d{1,2})(?:[.:,](\d{1,3}))?\]""")
    private val offsetTag = Regex("""\[offset:\s*([+-]?\d+)\s*\]""", RegexOption.IGNORE_CASE)
    private val agentTag = Regex("""^\(?\s*(v\d+|bg|bgv)\s*[:\]]\s*""", RegexOption.IGNORE_CASE)
    private val sideTag = Regex("""^\{(L|LEFT|R|RIGHT)\}\s*""", RegexOption.IGNORE_CASE)
    private val cueTime = Regex("""(?:(\d{1,2}):)?(\d{1,2}):(\d{2})[,.](\d{1,3})""")
    private val markup = Regex("""</?[A-Za-z][^>]*>|\{\\[^\}]*\}""")
    private val voiceNumber = Regex("""v(\d{1,4})""", RegexOption.IGNORE_CASE)

    fun decode(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        fun read(charset: Charset, skip: Int = 0): String =
            String(bytes, skip, bytes.size - skip, charset)
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return read(Charsets.UTF_8, 3)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) return read(Charsets.UTF_16LE, 2)
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) return read(Charsets.UTF_16BE, 2)

        val sample = minOf(bytes.size, 400)
        var evenZeros = 0
        var oddZeros = 0
        for (index in 0 until sample) {
            if (bytes[index] == 0.toByte()) {
                if (index % 2 == 0) evenZeros++ else oddZeros++
            }
        }
        if (oddZeros > sample / 4) return read(Charsets.UTF_16LE)
        if (evenZeros > sample / 4) return read(Charsets.UTF_16BE)

        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            read(Charset.forName("windows-1252"))
        }
    }

    fun parse(source: String): List<SyncedLyricLine> = parseDocument(source).lines

    fun parseDocument(source: String): LyricsDocument {
        val text = source.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        if (text.isBlank()) return LyricsDocument.EMPTY

        val trimmed = text.trimStart()
        val (format, parsed) = when {
            trimmed.startsWith("WEBVTT", ignoreCase = true) -> "WebVTT" to parseCues(text)
            trimmed.startsWith("<") && Regex("""<(\w+:)?tt[\s>]""", RegexOption.IGNORE_CASE)
                .containsMatchIn(trimmed.take(2000)) -> "TTML" to runCatching { parseTtml(text) }.getOrDefault(emptyList())
            else -> {
                val lrc = parseLrc(text)
                if (lrc.isNotEmpty()) {
                    val wordTimed = lrc.any { it.words.isNotEmpty() }
                    val apple = lrc.any { it.agent != null || it.isBackground }
                    val label = when {
                        apple -> tr("LRC · estilo Apple Music")
                        wordTimed -> tr("LRC enriquecido")
                        else -> "LRC"
                    }
                    label to lrc
                } else {
                    val cues = parseCues(text)
                    if (cues.isNotEmpty()) "SRT" to cues else tr("Texto") to parsePlain(text)
                }
            }
        }

        if (parsed.isEmpty()) {
            // Un archivo que no se pueda sincronizar no es inválido: se muestra su contenido como texto normal.
            val fallback = fallbackPlain(text)
            if (fallback.isEmpty()) return LyricsDocument.EMPTY
            return LyricsDocument(fallback, false, tr("Texto sin sincronizar"), false, false, false)
        }
        val synced = format != tr("Texto")
        val finalized = if (synced) finalizeLines(assignSides(normalizeWordSpacing(parsed))) else parsed
        return LyricsDocument(
            lines = finalized,
            synced = synced,
            format = if (synced) format else tr("Texto sin sincronizar"),
            hasWordTiming = finalized.any { it.words.isNotEmpty() },
            hasVoices = finalized.any { it.side != LyricSide.CENTER },
            hasBackground = finalized.any { it.isBackground }
        )
    }

    private fun parseLrc(text: String): List<SyncedLyricLine> {
        val offset = offsetTag.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val result = ArrayList<SyncedLyricLine>()
        val blankMarks = ArrayList<Long>()

        for (original in text.lineSequence()) {
            var rest = original.trim()
            if (rest.isEmpty()) continue
            val times = ArrayList<Long>()
            while (true) {
                val match = lineTag.find(rest) ?: break
                if (match.range.first != 0) break
                times += (timeMs(match.groupValues[1], match.groupValues[2], match.groupValues[3]) - offset).coerceAtLeast(0L)
                rest = rest.substring(match.range.last + 1).trimStart()
            }
            if (times.isEmpty()) continue
            if (rest.isBlank()) {
                blankMarks.addAll(times)
                continue
            }

            var agent: String? = null
            var background = false
            var side = LyricSide.CENTER
            repeat(2) {
                val prefix = agentTag.find(rest) ?: return@repeat
                val key = prefix.groupValues[1].lowercase(Locale.ROOT)
                if (key == "bg" || key == "bgv") background = true else agent = key
                rest = rest.substring(prefix.range.last + 1)
            }
            val lane = sideTag.find(rest)
            if (lane != null) {
                side = if (lane.groupValues[1].uppercase(Locale.ROOT).startsWith("L")) LyricSide.LEFT else LyricSide.RIGHT
                rest = rest.substring(lane.range.last + 1)
            }

            for (start in times) {
                val words = extractWords(rest, start, offset)
                val cleanText = if (words.isNotEmpty()) words.joinToString("") { it.text }.trim() else stripTags(rest).trim()
                if (cleanText.isNotBlank()) {
                    result += SyncedLyricLine(
                        startMs = start,
                        text = cleanText,
                        side = side,
                        words = words,
                        isBackground = background,
                        agent = agent
                    )
                }
            }
        }

        if (blankMarks.isNotEmpty()) {
            val marks = blankMarks.sorted()
            return result.map { line ->
                val end = marks.firstOrNull { it > line.startMs }
                if (line.endMs == null && end != null) line.copy(endMs = end) else line
            }
        }
        return result
    }

    private fun extractWords(text: String, lineStart: Long, offset: Long): List<SyncedLyricWord> {
        val markers = inlineTag.findAll(text).toList()
        if (markers.isEmpty()) return emptyList()

        fun markerTime(match: MatchResult): Long {
            val groups = match.groupValues
            return if (groups[1].isNotEmpty()) timeMs(groups[1], groups[2], groups[3]) - offset
            else timeMs(groups[4], groups[5], groups[6]) - offset
        }

        val result = ArrayList<SyncedLyricWord>()
        val before = text.substring(0, markers.first().range.first)
        if (before.isNotEmpty()) result += SyncedLyricWord(before, lineStart.coerceAtLeast(0L))
        markers.forEachIndexed { index, marker ->
            val endIndex = markers.getOrNull(index + 1)?.range?.first ?: text.length
            val value = text.substring(marker.range.last + 1, endIndex)
            val start = markerTime(marker).coerceAtLeast(lineStart).coerceAtLeast(0L)
            if (value.isBlank()) {
                if (result.isNotEmpty()) {
                    val previous = result.removeAt(result.lastIndex)
                    result.add(previous.copy(text = previous.text + value, endMs = start))
                }
            } else {
                result.add(SyncedLyricWord(value, start))
            }
        }
        return result
    }

    private fun parseCues(text: String): List<SyncedLyricLine> {
        val result = ArrayList<SyncedLyricLine>()
        val blocks = text.split(Regex("\n{2,}"))
        for (block in blocks) {
            val rows = block.lines().map { it.trim().trim('\uFEFF') }.filter { it.isNotBlank() }
            val timeIndex = rows.indexOfFirst { it.contains("-->") }
            if (timeIndex < 0) continue
            val parts = rows[timeIndex].split("-->")
            if (parts.size < 2) continue
            val start = cueMs(parts[0]) ?: continue
            val end = cueMs(parts[1].trim().substringBefore(' '))
            val rawBody = rows.drop(timeIndex + 1).joinToString(" ")
            val body = stripTags(rawBody)
            if (body.isBlank()) continue
            val words = extractWords(rawBody, start, 0L)
            val value = if (words.isNotEmpty()) words.joinToString("") { it.text }.trim() else body
            if (value.isNotBlank()) result += SyncedLyricLine(start, value, LyricSide.CENTER, words, end)
        }
        return result
    }

    private fun cueMs(raw: String): Long? {
        val match = cueTime.find(raw.trim()) ?: return null
        val hours = match.groupValues[1].toLongOrNull() ?: 0L
        val minutes = match.groupValues[2].toLongOrNull() ?: 0L
        val seconds = match.groupValues[3].toLongOrNull() ?: 0L
        return ((hours * 60 + minutes) * 60 + seconds) * 1000L + fraction(match.groupValues[4])
    }

    private fun parseTtml(text: String): List<SyncedLyricLine> {
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(StringReader(text))
        val result = ArrayList<SyncedLyricLine>()
        data class Span(val begin: Long?, val end: Long?, val background: Boolean, val skip: Boolean)
        val spans = ArrayList<Span>()
        var insideParagraph = false
        var pBegin: Long? = null
        var pEnd: Long? = null
        var agent: String? = null
        val foreground = ArrayList<SyncedLyricWord>()
        val background = ArrayList<SyncedLyricWord>()
        val plain = StringBuilder()

        fun flushParagraph() {
            val mainText = foreground.joinToString("") { it.text }.trim()
            if (mainText.isNotBlank() || plain.isNotBlank()) {
                val start = pBegin ?: foreground.firstOrNull()?.startMs ?: 0L
                val textValue = if (mainText.isNotBlank()) mainText else plain.toString().trim()
                val end = pEnd ?: foreground.lastOrNull()?.endMs
                if (textValue.isNotBlank()) result += SyncedLyricLine(start, textValue, LyricSide.CENTER, foreground.toList(), end, false, agent)
            }
            val backgroundText = background.joinToString("") { it.text }.trim()
            if (backgroundText.isNotBlank()) {
                result += SyncedLyricLine(
                    background.firstOrNull()?.startMs ?: pBegin ?: 0L,
                    backgroundText, LyricSide.CENTER, background.toList(),
                    background.lastOrNull()?.endMs ?: pEnd, true, agent
                )
            }
            foreground.clear()
            background.clear()
            plain.setLength(0)
        }

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name.substringAfter(':').lowercase(Locale.ROOT)
                    if (name == "p") {
                        insideParagraph = true
                        pBegin = ttmlTime(parser.getAttributeValue(null, "begin"))
                        pEnd = ttmlTime(parser.getAttributeValue(null, "end"))
                        agent = parser.getAttributeValue("http://www.w3.org/ns/ttml#metadata", "agent")
                            ?: parser.getAttributeValue(null, "ttm:agent")
                        spans.clear()
                    } else if (name == "span" && insideParagraph) {
                        val role = parser.getAttributeValue("http://www.w3.org/ns/ttml#styling", "role")
                            ?: parser.getAttributeValue(null, "ttm:role")
                        spans.add(
                            Span(
                                ttmlTime(parser.getAttributeValue(null, "begin")),
                                ttmlTime(parser.getAttributeValue(null, "end")),
                                role.equals("x-bg", true),
                                role.equals("x-translation", true) || role.equals("x-roman", true)
                            )
                        )
                    } else if (name == "br" && insideParagraph) {
                        plain.append(' ')
                    }
                }
                XmlPullParser.TEXT -> if (insideParagraph && spans.none { it.skip }) {
                    val value = parser.text.orEmpty().replace(Regex("[\\r\\n\\t]+"), " ")
                    if (value.isNotEmpty()) {
                        val isBackground = spans.any { it.background }
                        val timed = spans.lastOrNull { it.begin != null }
                        val destination = if (isBackground) background else foreground
                        if (timed?.begin != null) {
                            destination.add(SyncedLyricWord(value, timed.begin, timed.end))
                        } else if (destination.isNotEmpty()) {
                            val last = destination.removeAt(destination.lastIndex)
                            destination.add(last.copy(text = last.text + value))
                        } else if (!isBackground && value.isNotBlank()) {
                            plain.append(value)
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = parser.name.substringAfter(':').lowercase(Locale.ROOT)
                    if (name == "span" && insideParagraph && spans.isNotEmpty()) spans.removeAt(spans.lastIndex)
                    else if (name == "p" && insideParagraph) {
                        flushParagraph()
                        insideParagraph = false
                        spans.clear()
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun ttmlTime(raw: String?): Long? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        if (value.endsWith("ms")) return value.removeSuffix("ms").toDoubleOrNull()?.toLong()
        if (value.endsWith("s")) return value.removeSuffix("s").toDoubleOrNull()?.let { (it * 1000.0).toLong() }
        val parts = value.split(":")
        var seconds = 0.0
        for (part in parts) seconds = seconds * 60.0 + (part.toDoubleOrNull() ?: return null)
        return (seconds * 1000.0).toLong()
    }

    /** Texto visible de un archivo cuya sincronización no se pudo interpretar (marcas, etiquetas y tiempos fuera). */
    private fun fallbackPlain(text: String): List<SyncedLyricLine> =
        text.lineSequence()
            .map { inlineTag.replace(it, "").replace(markup, "").trim() }
            .filter { line ->
                line.isNotBlank() &&
                    !line.contains("-->") &&
                    !line.equals("WEBVTT", ignoreCase = true) &&
                    !line.all { it.isDigit() }
            }
            .map { SyncedLyricLine(0L, it, LyricSide.CENTER, emptyList()) }
            .toList()

    private fun parsePlain(text: String): List<SyncedLyricLine> =
        text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() && !Regex("""^\[[A-Za-z]+:.*\]$""").matches(it) }
            .map { SyncedLyricLine(0L, it, LyricSide.CENTER, emptyList()) }
            .toList()

    /** Número de voz individual de un agente («v1» → 1). Los coros (v1000…) no son una voz individual. */
    private fun voiceOf(agent: String?): Int? =
        agent?.let { voiceNumber.matchEntire(it)?.groupValues?.get(1)?.toIntOrNull() }?.takeIf { it in 1 until 100 }

    /**
     * Posición fija por voz, sin depender de quién canta primero: V1 (artista principal) a la izquierda y
     * V2 (invitado) a la derecha; las voces siguientes alternan igual (impares izquierda, pares derecha).
     * Solo hay dueto cuando existen al menos dos voces individuales distintas; si no, la letra sigue centrada.
     */
    private fun assignSides(lines: List<SyncedLyricLine>): List<SyncedLyricLine> {
        val voices = lines.mapNotNull { voiceOf(it.agent) }.distinct()
        if (voices.size < 2) return lines
        return lines.map { line ->
            val number = voiceOf(line.agent)
            if (number == null || line.side != LyricSide.CENTER) line
            else line.copy(side = if (number % 2 == 1) LyricSide.LEFT else LyricSide.RIGHT)
        }
    }

    private fun finalizeLines(lines: List<SyncedLyricLine>): List<SyncedLyricLine> {
        val sorted = lines.sortedBy { it.startMs }
        val mainStarts = sorted.filter { !it.isBackground }.map { it.startMs }.distinct().sorted()
        return sorted.map { line ->
            val nextStart = mainStarts.firstOrNull { it > line.startMs }
            val lineEnd = line.endMs ?: line.words.lastOrNull()?.endMs ?: nextStart ?: (line.startMs + 5000L)
            val words = line.words.mapIndexed { index, word ->
                val end = word.endMs ?: line.words.getOrNull(index + 1)?.startMs ?: lineEnd
                word.copy(endMs = maxOf(end, word.startMs + 1L))
            }
            line.copy(endMs = maxOf(lineEnd, line.startMs + 1L), words = words)
        }
    }

    private fun stripTags(text: String): String = inlineTag.replace(text, "").replace(markup, "").replace(Regex("\\s+"), " ").trim()

    private fun timeMs(minutes: String, seconds: String, fraction: String): Long =
        (minutes.toLongOrNull() ?: 0L) * 60_000L + (seconds.toLongOrNull() ?: 0L) * 1_000L + fraction(fraction)

    private fun fraction(value: String): Long = when (value.length) {
        0 -> 0L
        1 -> (value.toLongOrNull() ?: 0L) * 100L
        2 -> (value.toLongOrNull() ?: 0L) * 10L
        else -> value.take(3).toLongOrNull() ?: 0L
    }
}
