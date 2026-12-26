package com.pulsarrm.nativeplayer

/**
 * Cuenta una escucha solo cuando la canción ha sonado de verdad: 30 segundos, o la mitad si dura menos de un minuto. Saltar
 * por la barra, pausar y reanudar o pulsar reproducir varias veces no suman. Cada vez que la pista vuelve a empezar es otra
 * escucha posible.
 */
class PlayQualifier {
    private var id: String? = null
    private var listenedMs = 0L
    private var counted = false

    fun start(mediaId: String?) {
        id = mediaId; listenedMs = 0L; counted = false
    }

    /** Suma tiempo realmente sonando; devuelve el ID justo cuando la escucha pasa a contar. */
    fun listened(mediaId: String?, deltaMs: Long, durationMs: Long): String? {
        if (mediaId != id) start(mediaId)
        if (counted || mediaId == null || deltaMs <= 0) return null
        listenedMs += deltaMs.coerceAtMost(2_000L) // un salto del reloj no regala escuchas
        val needed = if (durationMs > 0) (durationMs / 2).coerceIn(5_000L, 30_000L) else 30_000L
        if (listenedMs < needed) return null
        counted = true
        return mediaId
    }
}

/** «Más escuchadas»: solo canciones con más de 3 escuchas. */
const val MOST_PLAYED_MIN = 4

fun <T> mostPlayed(counts: Map<Long, Int>, byId: Map<Long, T>): List<T> =
    counts.entries.filter { it.value >= MOST_PLAYED_MIN }.sortedByDescending { it.value }.mapNotNull { byId[it.key] }

enum class BackgroundKind { DEFAULT, COLOR, GRADIENT, IMAGE, VIDEO }

/**
 * Fondo propio de una lista. [media] es un archivo copiado dentro de la app; [zoom], [x] e [y] (−1…1) encuadran;
 * [blur] y [dim] (0…1) y [opacity] controlan la intensidad.
 */
data class PlaylistBackground(
    val kind: BackgroundKind = BackgroundKind.DEFAULT,
    val color: Long = 0xFF3B2A78,
    val color2: Long = 0xFF0B0D1C,
    val media: String? = null,
    val zoom: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
    val blur: Float = 0f,
    val dim: Float = 0.35f,
    val opacity: Float = 1f
) {
    /** Valores siempre dentro de rango; imagen o vídeo sin archivo vuelven al fondo predeterminado. */
    fun sanitized(): PlaylistBackground {
        fun f(v: Float, low: Float, high: Float, default: Float) = if (v.isFinite()) v.coerceIn(low, high) else default
        val usable = if ((kind == BackgroundKind.IMAGE || kind == BackgroundKind.VIDEO) && media.isNullOrBlank()) BackgroundKind.DEFAULT else kind
        return copy(
            kind = usable, zoom = f(zoom, 1f, 4f, 1f), x = f(x, -1f, 1f, 0f), y = f(y, -1f, 1f, 0f),
            blur = f(blur, 0f, 1f, 0f), dim = f(dim, 0f, 0.85f, 0.35f), opacity = f(opacity, 0.1f, 1f, 1f)
        )
    }
}

data class UserPlaylist(
    val id: String, val name: String, val trackIds: List<Long> = emptyList(), val cover: String? = null,
    val background: PlaylistBackground = PlaylistBackground()
)

/** Operaciones de las listas propias, sin Android. */
object Playlists {
    fun add(list: UserPlaylist, ids: List<Long>): UserPlaylist = list.copy(trackIds = (list.trackIds + ids).distinct())
    fun remove(list: UserPlaylist, id: Long): UserPlaylist = list.copy(trackIds = list.trackIds - id)

    /** Coloca [id] donde está [target] (las pistas no visibles conservan su sitio relativo). */
    fun move(list: UserPlaylist, id: Long, target: Long): UserPlaylist {
        val from = list.trackIds.indexOf(id)
        val to = list.trackIds.indexOf(target)
        if (from < 0 || to < 0 || from == to) return list
        return list.copy(trackIds = list.trackIds.toMutableList().apply { add(to, removeAt(from)) })
    }
}

enum class PickKind { SONG, ALBUM, ARTIST, PLAYLIST }
enum class PickReason { RECENT, ADDED, TOP_ARTIST, TOP_ALBUM, REDISCOVER, DISCOVER, YOUR_PLAYLIST }

/** [key]: id de canción, clave de álbum o artista, o id de lista. */
data class Pick(val kind: PickKind, val key: String, val reason: PickReason)

data class SongInfo(val id: Long, val artist: String, val album: String, val added: Long)

/** Recomendaciones locales, como mucho 5. [songs] son solo las disponibles y visibles en la biblioteca. */
object Recommender {
    const val MAX = 5
    const val HISTORY_NEEDED = 10

    fun recommend(
        songs: List<SongInfo>, counts: Map<Long, Int>, recent: List<Long>, favorites: Set<Long>,
        playlists: List<UserPlaylist>, day: Long
    ): List<Pick> {
        if (songs.isEmpty()) return emptyList()
        val byId = songs.associateBy { it.id }
        fun song(id: Long, reason: PickReason) = Pick(PickKind.SONG, id.toString(), reason)
        val recentPicks = recent.filter { it in byId }.map { song(it, PickReason.RECENT) }
        val addedPicks = songs.sortedByDescending { it.added }.map { song(it.id, PickReason.ADDED) }
        val fallback = (recentPicks + addedPicks).distinctBy { it.key }
        val played = counts.filterKeys { it in byId }
        if (played.values.sum() < HISTORY_NEEDED) return fallback.take(MAX)

        /** Alterna cada día entre los tres mejores candidatos, para no repetir siempre lo mismo. */
        fun <T> rotate(options: List<T>, salt: Int): T? =
            options.take(3).let { if (it.isEmpty()) null else it[((day + salt) % it.size).toInt()] }

        fun ranked(group: (SongInfo) -> String): List<String> =
            songs.filter { group(it).isNotBlank() }.groupBy(group)
                .map { (key, list) -> key to list.sumOf { (played[it.id] ?: 0) } }
                .filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }

        val result = ArrayList<Pick>()
        rotate(ranked { it.artist }, 0)?.let { result += Pick(PickKind.ARTIST, it, PickReason.TOP_ARTIST) }
        val albums = songs.groupingBy { it.album }.eachCount()
        rotate(ranked { it.album }.filter { (albums[it] ?: 0) > 1 }, 1)
            ?.let { result += Pick(PickKind.ALBUM, it, PickReason.TOP_ALBUM) }
        rotate(
            playlists.filter { list -> list.trackIds.any { it in byId } }
                .sortedByDescending { list -> list.trackIds.sumOf { played[it] ?: 0 } }, 2
        )?.let { result += Pick(PickKind.PLAYLIST, it.id, PickReason.YOUR_PLAYLIST) }

        val justHeard = recent.take(15).toSet()
        val loved = songs.filter { it.id !in justHeard && ((played[it.id] ?: 0) > 1 || it.id in favorites) }
            .sortedByDescending { (played[it.id] ?: 0) + if (it.id in favorites) 3 else 0 }
        rotate(loved, 0)?.let { result += song(it.id, PickReason.REDISCOVER) }

        val topArtists = ranked { it.artist }.take(3).toSet()
        val unheard = songs.filter { it.artist in topArtists && (played[it.id] ?: 0) == 0 && it.id !in justHeard }
            .sortedByDescending { it.added }
        rotate(unheard, 1)?.let { result += song(it.id, PickReason.DISCOVER) }

        return (result + fallback).distinctBy { it.kind to it.key }.take(MAX)
    }
}
