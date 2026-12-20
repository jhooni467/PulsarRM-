package com.pulsarrm.nativeplayer

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File

enum class LyricSide { CENTER, LEFT, RIGHT }

enum class LyricsSource { USER, EMBEDDED, EXTERNAL }

data class LoadedLyrics(val text: String, val source: LyricsSource)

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

object LocalLyricsRepository {
    private const val PREFS = "pulsar_lyrics"
    private const val MAX_LYRICS_BYTES = 2 * 1024 * 1024

    /**
     * Prioridad: 1) letras importadas o editadas por el usuario, 2) letras incrustadas en el audio,
     * 3) archivos externos junto a la canción. Una fuente de menor prioridad nunca reemplaza a una mayor.
     */
    fun loadWithSource(context: Context, track: MusicTrack): LoadedLyrics? {
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        preferences.getString(key(track.id), null)?.let { saved ->
            if (saved.toByteArray(Charsets.UTF_8).size <= MAX_LYRICS_BYTES) {
                if (saved.isNotBlank()) return LoadedLyrics(saved, LyricsSource.USER)
            } else {
                preferences.edit().remove(key(track.id)).apply()
            }
        }

        val embedded = runCatching { EmbeddedLyricsReader.read(context, track.uri) }.getOrNull()
        if (!embedded.isNullOrBlank()) return LoadedLyrics(embedded, LyricsSource.EMBEDDED)

        val external = loadSidecar(track)
        if (!external.isNullOrBlank()) return LoadedLyrics(external, LyricsSource.EXTERNAL)
        return null
    }

    fun load(context: Context, track: MusicTrack): String? = loadWithSource(context, track)?.text

    private fun loadSidecar(track: MusicTrack): String? {
        val path = track.path?.takeIf { it.isNotBlank() && !it.contains("://") } ?: return null
        val audio = File(path)
        val base = audio.nameWithoutExtension
        val candidates = listOf(
            File(audio.parentFile, base + ".lrc"),
            File(audio.parentFile, base + ".ttml"),
            File(audio.parentFile, base + ".srt"),
            File(audio.parentFile, base + ".vtt"),
            File(audio.parentFile, base + ".xml"),
            File(audio.parentFile, base + ".txt"),
            File(audio.parentFile, base + ".lyrics.lrc")
        )
        val sidecar = candidates.firstOrNull { it.isFile && it.canRead() && it.length() <= MAX_LYRICS_BYTES }
            ?: return null
        return runCatching { LyricsParser.decode(sidecar.readBytes()) }.getOrNull()
    }

    /** Guarda las letras del usuario solo para esta canción. commit(): no se pierden si se cierra la app. */
    fun save(context: Context, trackId: Long, source: String): Boolean {
        if (source.toByteArray(Charsets.UTF_8).size > MAX_LYRICS_BYTES) return false
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(key(trackId), source)
            .commit()
    }

    /** Descarta las letras del usuario de esta canción; vuelven a aplicarse las incrustadas o externas. */
    fun clearManual(context: Context, trackId: Long): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(key(trackId))
            .commit()

    fun hasManual(context: Context, trackId: Long): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(key(trackId))

    fun readUri(context: Context, uri: Uri): String {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("No se pudo leer el archivo de letras.")
        val output = ByteArrayOutputStream()
        input.use { stream ->
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                total += count
                require(total <= MAX_LYRICS_BYTES) {
                    "El archivo de letras supera el límite de 2 MB."
                }
                output.write(buffer, 0, count)
            }
        }
        return LyricsParser.decode(output.toByteArray())
    }

    fun parse(source: String): List<SyncedLyricLine> {
        if (source.toByteArray(Charsets.UTF_8).size > MAX_LYRICS_BYTES) return emptyList()
        return LyricsParser.parse(source)
    }

    fun parseDocument(source: String): LyricsDocument =
        if (source.toByteArray(Charsets.UTF_8).size > MAX_LYRICS_BYTES) LyricsDocument.EMPTY
        else LyricsParser.parseDocument(source)

    private fun key(trackId: Long) = "lyrics_" + trackId
}
