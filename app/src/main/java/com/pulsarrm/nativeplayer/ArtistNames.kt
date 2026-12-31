package com.pulsarrm.nativeplayer

/**
 * Colaboraciones: cómo se muestran varios artistas. Solo cambia lo que se ve; los metadatos no se tocan.
 *
 * «feat.», «ft.», «featuring», «with», «×», « x », «;» y « / » separan siempre. «,», «&», «and» e «y» forman parte de muchos
 * nombres reales, así que solo separan si alguna de las partes aparece como artista en solitario en la biblioteca, y nunca
 * en los grupos conocidos de la lista.
 */
object ArtistNames {
    private val strong = Regex("\\s*(?:;|\\s/\\s|\\s×\\s|\\s[xX]\\s|[\\s(\\[]+(?:feat\\.?|ft\\.?|featuring|with)\\s+)\\s*", RegexOption.IGNORE_CASE)
    private val weak = Regex("\\s*(?:,|\\s&\\s|\\sand\\s|\\sy\\s)\\s*", RegexOption.IGNORE_CASE)
    private val bands = setOf(
        "earth, wind & fire", "simon & garfunkel", "tyler, the creator", "marina and the diamonds", "florence and the machine",
        "florence + the machine", "mumford & sons", "hall & oates", "crosby, stills & nash", "crosby, stills, nash & young",
        "kool & the gang", "sly and the family stone", "belle and sebastian", "angus & julia stone", "chase & status",
        "above & beyond", "ha*ash", "pimpinela", "jesse & joy", "wisin & yandel", "zion & lennox", "rvssian", "andy y lucas"
    )

    /** Artistas que aparecen solos en la biblioteca (en minúsculas). */
    @Volatile var known: Set<String> = emptySet()
        private set

    fun learn(artists: Collection<String>) {
        known = artists.asSequence().map { it.trim() }
            .filter { it.isNotEmpty() && !strong.containsMatchIn(it) && !weak.containsMatchIn(it) }
            .map { it.lowercase() }.toSet()
    }

    fun split(raw: String, solo: Set<String> = known): List<String> {
        val whole = raw.trim()
        if (whole.lowercase() in bands) return listOf(whole)
        return whole.split(strong).map { it.trim().trimEnd(')', ']').trim() }.filter { it.isNotEmpty() }
            .flatMap { part ->
                if (part.lowercase() in bands) return@flatMap listOf(part)
                val pieces = part.split(weak).map { it.trim() }.filter { it.isNotEmpty() }
                if (pieces.size > 1 && pieces.any { it.lowercase() in solo }) pieces else listOf(part)
            }.ifEmpty { listOf(whole) }
    }

    fun display(raw: String, solo: Set<String> = known): String = split(raw, solo).joinToString(", ")
}
