package com.pulsarrm.nativeplayer

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningTest {
    private fun play(q: PlayQualifier, id: String, seconds: Int, duration: Long = 200_000): Int =
        (1..seconds * 2).count { q.listened(id, 500, duration) != null }

    @Test fun aListenCountsOnceAfterThirtyRealSeconds() {
        val q = PlayQualifier()
        assertTrue(play(q, "1", 29) == 0)
        assertTrue(play(q, "1", 100) == 1)
    }

    @Test fun skippingOrTappingPlayDoesNotCount() {
        val q = PlayQualifier()
        repeat(20) { q.start("1"); assertTrue(play(q, "1", 3) == 0) }
        assertTrue(q.listened("1", 0, 200_000) == null)
        assertTrue(q.listened("1", 3_600_000, 200_000) == null) // salto de reloj
    }

    @Test fun shortSongsNeedHalfAndRepeatsAreNewListens() {
        val q = PlayQualifier()
        assertTrue(play(q, "1", 21, 40_000) == 1)
        q.start("1")
        assertTrue(play(q, "1", 21, 40_000) == 1)
    }

    @Test fun mostPlayedNeedsMoreThanThreeListens() {
        val songs = mapOf(1L to "a", 2L to "b", 3L to "c")
        assertTrue(mostPlayed(mapOf(1L to 3, 2L to 4, 3L to 9, 8L to 50), songs) == listOf("c", "b"))
    }

    @Test fun playlistsAvoidDuplicatesAndKeepOrder() {
        var p = UserPlaylist("x", "Mi lista")
        p = Playlists.add(p, listOf(1, 2, 3))
        p = Playlists.add(p, listOf(3, 4))
        assertTrue(p.trackIds == listOf(1L, 2L, 3L, 4L))
        assertTrue(Playlists.move(p, 4, 1).trackIds == listOf(4L, 1L, 2L, 3L))
        assertTrue(Playlists.move(p, 1, 3).trackIds == listOf(2L, 3L, 1L, 4L))
        assertTrue(Playlists.remove(p, 2).trackIds == listOf(1L, 3L, 4L))
    }

    private val library = (1L..30L).map { SongInfo(it, "artista${it % 3}", "album${it % 5}", it) }

    @Test fun coldStartShowsRecentThenNewestNeverMoreThanFive() {
        val picks = Recommender.recommend(library, mapOf(3L to 2), listOf(3L, 99L), emptySet(), emptyList(), 1)
        assertTrue(picks.size == 5)
        assertTrue(picks.first().key == "3" && picks.first().reason == PickReason.RECENT)
        assertTrue(picks[1].key == "30" && picks[1].reason == PickReason.ADDED)
        assertTrue(picks.none { it.key == "99" })
    }

    @Test fun withHistoryItRecommendsDifferentKindsAndOnlyAvailableSongs() {
        val counts = mapOf(1L to 9, 4L to 6, 7L to 5, 999L to 50)
        val list = UserPlaylist("p", "Mía", listOf(1L, 2L))
        val picks = Recommender.recommend(library, counts, listOf(2L), setOf(10L), listOf(list), 5)
        assertTrue(picks.size in 3..5 && picks.distinct().size == picks.size)
        assertTrue(picks.map { it.kind }.containsAll(listOf(PickKind.ARTIST, PickKind.ALBUM, PickKind.PLAYLIST)))
        assertTrue(picks.none { it.key == "999" })
        assertTrue(Recommender.recommend(emptyList(), counts, listOf(1L), emptySet(), listOf(list), 0).isEmpty())
    }

    @Test fun backupRoundTripAndRejectsOtherPaths() {
        val dir = java.nio.file.Files.createTempDirectory("copia").toFile()
        val prefs = java.io.File(dir, "a.xml").apply { writeText("<map/>") }
        val big = java.io.File(dir, "v.bin").apply { writeBytes(ByteArray(200_000) { 7 }) }
        val entries = listOf("shared_prefs/pulsar_prefs.xml" to prefs, "files/video.bin" to big)
        val out = ByteArrayOutputStream().also { BackupArchive.write(it, entries + ("../fuera" to prefs)) }
        val staging = java.io.File(dir, "out")
        val names = BackupArchive.extract(ByteArrayInputStream(out.toByteArray()), staging)
        assertTrue(names == entries.map { it.first })
        assertTrue(java.io.File(staging, "files/video.bin").readBytes().contentEquals(big.readBytes()))
        assertTrue(BackupArchive.safeName("files/../x") == null && BackupArchive.safeName("databases/a") == null)
        assertTrue(BackupArchive.safeName("./files/a") == "files/a")
        assertTrue(runCatching { BackupArchive.extract(ByteArrayInputStream(ByteArray(600) { 9 }), staging) }.isFailure)
        assertTrue(runCatching { BackupArchive.extract(ByteArrayInputStream(out.toByteArray().copyOf(2_000)), staging) }.isFailure)
        dir.deleteRecursively()
    }
}
