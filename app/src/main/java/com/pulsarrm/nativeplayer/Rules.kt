package com.pulsarrm.nativeplayer

import kotlin.random.Random

/** Reglas sin Android, con pruebas propias. */

/**
 * Estilo de reproductor al arrancar. Native es el predeterminado. La 0.11.0 guardaba «immersive» sin que nadie lo eligiera:
 * se deshace una sola vez, respetando cualquier elección explícita.
 */
fun initialPlayerStyle(stored: String?, chosenByUser: Boolean, alreadyRestored: Boolean): String {
    val valid = stored?.takeIf { it == "native" || it == "original" || it == "immersive" } ?: return "native"
    return if (!chosenByUser && !alreadyRestored && valid == "immersive") "native" else valid
}

/**
 * Orden aleatorio completo que empieza por la canción actual, de modo que suenan todas las demás antes de terminar el ciclo.
 * Con el orden al azar de Media3, empezar en una pista cualquiera dejaba a veces solo unas pocas por delante y la música se
 * paraba.
 */
fun shuffleStartingAt(count: Int, current: Int, random: Random): IntArray {
    if (count <= 0) return IntArray(0)
    val first = current.coerceIn(0, count - 1)
    val rest = (0 until count).filter { it != first }.shuffled(random)
    return IntArray(count) { if (it == 0) first else rest[it - 1] }
}

/** El saludo navideño se muestra del 1 de diciembre al 6 de enero. */
fun isChristmasSeason(month: Int, day: Int): Boolean = month == 12 || (month == 1 && day <= 6)

/**
 * «Letra por letra»: instante en que empieza a elevarse cada carácter. Con tiempos por palabra, las letras de cada palabra
 * se reparten dentro de su tramo; con tiempo solo por línea se reparten a lo largo de la línea (sin fingir precisión).
 * [ranges] son los caracteres de cada palabra y [wordTimes] sus inicios y finales.
 */
fun letterStarts(length: Int, lineStart: Long, lineEnd: Long, ranges: List<IntRange>, wordTimes: List<Pair<Long, Long>>): LongArray {
    if (length <= 0) return LongArray(0)
    // Se reserva el último tramo para que la última letra termine de subir antes de que cambie la línea.
    val span = ((lineEnd - lineStart).coerceAtLeast(200L) * 0.85).toLong()
    val starts = LongArray(length) { lineStart + span * it / length }
    ranges.forEachIndexed { word, range ->
        val (from, to) = wordTimes.getOrNull(word) ?: return@forEachIndexed
        val count = range.last - range.first + 1
        if (count <= 0) return@forEachIndexed
        for (i in range) if (i in 0 until length) starts[i] = from + (to - from).coerceAtLeast(0L) * (i - range.first) / count
    }
    // Nunca retrocede (espacios y signos entre palabras).
    for (i in 1 until length) if (starts[i] < starts[i - 1]) starts[i] = starts[i - 1]
    return starts
}

/** Ajustes de letra propios de cada estilo de reproductor, con sus valores de fábrica. */
val LYRIC_DEFAULTS: Map<String, Any> = mapOf(
    "lyrics_background" to "theme", "lyric_font" to "pulsar", "lyric_size" to "medium", "lyrics_duet" to true,
    "lyrics_blur" to true, "lyrics_auto_scroll" to true, "lyrics_view" to "sync", "lyrics_spacing" to "normal"
)

/**
 * Cambios a escribir al pasar del estilo [from] al [to]: se guarda el aspecto del que se deja y se recupera el del nuevo
 * (si nunca se configuró, empieza con una copia del actual).
 */
fun swapLyricProfile(current: Map<String, *>, from: String, to: String): Map<String, Any> {
    val changes = LinkedHashMap<String, Any>()
    LYRIC_DEFAULTS.forEach { (key, default) ->
        val active: Any = current[key] ?: default
        changes["$key@$from"] = active
        val stored: Any = current["$key@$to"] ?: active
        changes["$key@$to"] = stored
        changes[key] = stored
    }
    return changes
}
