package com.pulsarrm.nativeplayer

data class SyncedLyricWord(
    val text: String,
    val startMs: Long,
    val endMs: Long? = null
)

data class SyncedLyricLine(
    val startMs: Long,
    val text: String,
    val side: LyricSide,
    val words: List<SyncedLyricWord>,
    val endMs: Long? = null,
    val isBackground: Boolean = false,
    val agent: String? = null
)

/**
 * Deja cada fragmento sincronizado con sus propios espacios, para que unir los textos tal cual dé la línea correcta.
 *
 * Los tiempos «por palabra» pueden ir por palabra, por sílaba o por letra: el espacio entre palabras solo lo decide el archivo.
 * Si algún fragmento del documento trae espacios, se respeta exactamente lo escrito (nunca se inventan espacios). Si ninguno
 * trae (archivos que omiten los espacios entre palabras), solo se separan cuando los fragmentos tienen tamaño de palabra
 * (media de 3 caracteres o más); las sílabas sueltas y las letras sueltas se unen.
 */
internal fun normalizeWordSpacing(lines: List<SyncedLyricLine>): List<SyncedLyricLine> {
    fun spaced(words: List<SyncedLyricWord>) = words.indices.any { i ->
        (i > 0 && words[i].text.firstOrNull()?.isWhitespace() == true) ||
            (i < words.lastIndex && words[i].text.lastOrNull()?.isWhitespace() == true)
    }
    if (lines.none { spaced(it.words) }) {
        val fragments = lines.flatMap { it.words }.map { it.text.trim() }.filter { it.isNotEmpty() }
        if (fragments.isEmpty() || fragments.sumOf { it.length }.toDouble() / fragments.size < 3.0) return lines
        return lines.map { line ->
            if (line.words.size < 2) line else {
                val words = line.words.mapIndexed { i, w -> if (i < line.words.lastIndex) w.copy(text = w.text.trim() + " ") else w }
                line.copy(words = words, text = words.joinToString("") { it.text }.trim())
            }
        }
    }
    return lines
}

/** Texto visible de una línea y el rango de caracteres de cada fragmento sincronizado (vacío si no hay tiempos). */
internal fun buildLineText(line: SyncedLyricLine): Pair<String, List<IntRange>> {
    if (line.words.isEmpty()) return line.text to emptyList()
    val builder = StringBuilder()
    val ranges = ArrayList<IntRange>(line.words.size)
    var pendingSpace = false
    line.words.forEach { word ->
        val core = word.text.trim()
        if (core.isEmpty()) {
            ranges += IntRange.EMPTY
            if (word.text.isNotEmpty()) pendingSpace = true
        } else {
            if (builder.isNotEmpty() && (pendingSpace || word.text.first().isWhitespace())) builder.append(' ')
            val start = builder.length
            builder.append(core)
            ranges += start until builder.length
            pendingSpace = word.text.last().isWhitespace()
        }
    }
    return builder.toString() to ranges
}
