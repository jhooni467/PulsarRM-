package com.pulsarrm.nativeplayer

data class AlbumGroup(val key: String, val title: String, val artist: String, val tracks: List<MusicTrack>) {
    val durationMs: Long get() = tracks.sumOf { it.duration }
}

data class ArtistGroup(val key: String, val name: String, val tracks: List<MusicTrack>, val albums: List<AlbumGroup>) {
    val durationMs: Long get() = tracks.sumOf { it.duration }
}

object MusicGroups {
    val UNKNOWN_ALBUM: String get() = tr("Álbum desconocido")
    val UNKNOWN_ARTIST: String get() = tr("Artista desconocido")
    val VARIOUS_ARTISTS: String get() = tr("Varios artistas")

    fun albumKey(track: MusicTrack): String =
        if (track.albumId > 0L && !track.albumEdited) "id:${track.albumId}" else "name:${track.album.lowercase()}|${track.artist.lowercase()}"

    fun artistKey(artist: String): String = artist.trim().lowercase()

    /** Claves de los artistas conocidos de la biblioteca; se actualiza en buildArtists. */
    @Volatile
    var knownArtistKeys: Set<String> = emptySet()

    private val collaborationSeparator = Regex(
        """\s*(?:,|;|\s&\s|\sx\s|\s+feat\.?\s+|\s+ft\.?\s+|\s+featuring\s+|\s+con\s+)\s*""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Separa «A, B», «A feat. B», «A & B»… en sus intérpretes. Para no partir nombres que son un solo artista
     * («Tyler, The Creator», «Simon & Garfunkel») solo se divide cuando alguna de las partes existe por sí misma
     * como artista de la biblioteca. Los artistas desconocidos nunca se dividen.
     */
    fun splitArtists(artist: String): List<String> {
        val whole = artist.trim()
        if (whole.isEmpty() || whole == UNKNOWN_ARTIST) return listOf(whole)
        val parts = collaborationSeparator.split(whole).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size < 2) return listOf(whole)
        return if (parts.any { artistKey(it) in knownArtistKeys }) parts else listOf(whole)
    }

    /** Perfil de un artista: sus canciones propias y las colaboraciones donde participa. */
    fun buildArtistProfile(key: String, tracks: List<MusicTrack>): ArtistGroup? {
        val own = tracks.filter { track ->
            track.artist != UNKNOWN_ARTIST && splitArtists(track.artist).any { artistKey(it) == key }
        }
        if (own.isEmpty()) return null
        val ordered = own.sortedBy { it.title.lowercase() }
        val name = ordered.asSequence()
            .flatMap { splitArtists(it.artist).asSequence() }
            .firstOrNull { artistKey(it) == key } ?: ordered.first().artist
        return ArtistGroup(key, name, ordered, buildAlbums(ordered))
    }

    /**
     * Orden de un álbum: primero número de disco (sin dato = disco 1), después número de pista.
     * Las pistas sin número van al final, ordenadas por título y luego por id para que el orden sea estable.
     * Solo se usa dentro de álbumes; no afecta playlists, cola ni biblioteca general.
     */
    fun albumOrder(tracks: List<MusicTrack>): List<MusicTrack> = tracks.sortedWith(
        compareBy<MusicTrack>(
            { if (it.discNumber > 0) it.discNumber else 1 },
            { if (it.trackNumber > 0) 0 else 1 },
            { it.trackNumber },
            { it.title.lowercase() },
            { it.id }
        )
    )

    fun buildAlbums(tracks: List<MusicTrack>): List<AlbumGroup> =
        tracks.filter { it.album.isNotBlank() && it.album != UNKNOWN_ALBUM }
            .groupBy { albumKey(it) }
            .map { (key, list) ->
                val ordered = albumOrder(list)
                val artists = ordered.map { artistKey(it.artist) }.distinct()
                val artist = if (artists.size == 1) ordered.first().artist else VARIOUS_ARTISTS
                AlbumGroup(key, ordered.first().album, artist, ordered)
            }
            .sortedBy { it.title.lowercase() }

    fun buildArtists(tracks: List<MusicTrack>): List<ArtistGroup> {
        val groups = tracks.filter { it.artist.isNotBlank() && it.artist != UNKNOWN_ARTIST }
            .groupBy { artistKey(it.artist) }
            .map { (key, list) ->
                val ordered = list.sortedBy { it.title.lowercase() }
                val name = list.groupingBy { it.artist }.eachCount().maxByOrNull { it.value }?.key ?: list.first().artist
                ArtistGroup(key, name, ordered, buildAlbums(ordered))
            }
            .sortedBy { it.name.lowercase() }
        knownArtistKeys = groups.map { it.key }.toSet()
        return groups
    }
}
