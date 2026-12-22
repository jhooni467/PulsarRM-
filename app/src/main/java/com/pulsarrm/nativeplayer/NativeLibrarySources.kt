package com.pulsarrm.nativeplayer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.media.MediaMetadataRetriever
import androidx.documentfile.provider.DocumentFile
import org.json.JSONArray
import org.json.JSONObject

data class AuthorizedMusicFolder(val uri: String, val name: String)

/** Persisted SAF sources and exclusions. Nothing here deletes the user's original audio files. */
object NativeLibrarySources {
    private const val PREFS = "pulsar_library_sources"
    private const val KEY_FOLDERS = "authorized_folders"
    private const val KEY_FOLDER_TRACKS = "folder_track_uris"
    private const val KEY_IMPORTED = "imported_uris"
    private const val KEY_IGNORED = "ignored_track_ids"
    private const val KEY_MISSING = "missing_tracks"
    private const val KEY_FOLDERS_ONLY = "folders_only"
    private const val KEY_HIDE_SHORT = "hide_short_tracks"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun folders(context: Context): List<AuthorizedMusicFolder> {
        val array = runCatching { JSONArray(prefs(context).getString(KEY_FOLDERS, "[]")) }.getOrDefault(JSONArray())
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val uri = item.optString("uri").takeIf { it.isNotBlank() } ?: continue
                add(AuthorizedMusicFolder(uri, item.optString("name").ifBlank { "Carpeta musical" }))
            }
        }
    }

    /**
     * true: la biblioteca son solo las carpetas elegidas (y los archivos importados). Se recuerda; quitar la última carpeta no
     * vuelve a incluir toda la música por sí solo. Quien ya tenía carpetas antes de esta versión empieza en true.
     */
    fun usesFoldersOnly(context: Context): Boolean =
        prefs(context).getBoolean(KEY_FOLDERS_ONLY, folders(context).isNotEmpty())

    fun setFoldersOnly(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_FOLDERS_ONLY, enabled).apply()
    }

    fun hideShortTracks(context: Context): Boolean = prefs(context).getBoolean(KEY_HIDE_SHORT, false)

    fun setHideShortTracks(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_HIDE_SHORT, enabled).apply()
    }

    fun unignoreTrackIds(context: Context, ids: Collection<Long>) {
        val remove = ids.map(Long::toString).toSet()
        val updated = prefs(context).getStringSet(KEY_IGNORED, emptySet()).orEmpty().filterNot { it in remove }.toSet()
        prefs(context).edit().putStringSet(KEY_IGNORED, updated).apply()
    }

    fun addFolder(context: Context, folder: AuthorizedMusicFolder) {
        val updated = folders(context).filterNot { it.uri == folder.uri } + folder
        val json = JSONArray().apply {
            updated.forEach { put(JSONObject().put("uri", it.uri).put("name", it.name)) }
        }
        prefs(context).edit().putString(KEY_FOLDERS, json.toString()).apply()
    }

    fun removeFolder(context: Context, uri: String) {
        val updated = folders(context).filterNot { it.uri == uri }
        val json = JSONArray().apply {
            updated.forEach { put(JSONObject().put("uri", it.uri).put("name", it.name)) }
        }
        val trackMap = readFolderTrackMap(context).toMutableMap().apply { remove(uri) }
        saveFolderTrackMap(context, trackMap)
        prefs(context).edit().putString(KEY_FOLDERS, json.toString()).apply()
    }

    fun folderTrackUris(context: Context): List<String> =
        readFolderTrackMap(context).values.flatten().distinct()

    fun folderTrackUris(context: Context, folderUri: String): List<String> =
        readFolderTrackMap(context)[folderUri].orEmpty()

    fun saveFolderTrackUris(context: Context, folderUri: String, uris: List<String>) {
        val updated = readFolderTrackMap(context).toMutableMap()
        updated[folderUri] = uris.distinct()
        saveFolderTrackMap(context, updated)
    }

    private fun readFolderTrackMap(context: Context): Map<String, List<String>> {
        val json = runCatching { JSONObject(prefs(context).getString(KEY_FOLDER_TRACKS, "{}")) }
            .getOrDefault(JSONObject())
        val result = mutableMapOf<String, List<String>>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val array = json.optJSONArray(key) ?: continue
            result[key] = buildList {
                for (index in 0 until array.length()) {
                    array.optString(index).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }
        return result
    }

    private fun saveFolderTrackMap(context: Context, map: Map<String, List<String>>) {
        val json = JSONObject()
        map.forEach { (key, uris) -> json.put(key, JSONArray(uris)) }
        prefs(context).edit().putString(KEY_FOLDER_TRACKS, json.toString()).apply()
    }

    fun importedUris(context: Context): List<String> =
        prefs(context).getStringSet(KEY_IMPORTED, emptySet()).orEmpty().toList()

    fun addImportedUris(context: Context, uris: Collection<String>) {
        val updated = prefs(context).getStringSet(KEY_IMPORTED, emptySet()).orEmpty().toMutableSet()
        updated.addAll(uris.filter { it.isNotBlank() })
        prefs(context).edit().putStringSet(KEY_IMPORTED, updated).apply()
    }

    fun ignoredTrackIds(context: Context): Set<Long> =
        prefs(context).getStringSet(KEY_IGNORED, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

    fun ignoreTrackIds(context: Context, ids: Collection<Long>) {
        val updated = prefs(context).getStringSet(KEY_IGNORED, emptySet()).orEmpty().toMutableSet()
        updated.addAll(ids.map(Long::toString))
        prefs(context).edit().putStringSet(KEY_IGNORED, updated).apply()
    }

    fun restoreIgnored(context: Context) {
        prefs(context).edit().remove(KEY_IGNORED).apply()
    }

    fun saveMissingTracks(context: Context, tracks: List<MusicTrack>) {
        val json = JSONArray().apply {
            tracks.forEach { track ->
                put(
                    JSONObject()
                        .put("id", track.id)
                        .put("title", track.title)
                        .put("artist", track.artist)
                        .put("album", track.album)
                        .put("albumId", track.albumId)
                        .put("duration", track.duration)
                        .put("uri", track.uri.toString())
                        .put("dateAdded", track.dateAdded)
                        .put("path", track.path ?: "")
                        .put("trackNumber", track.trackNumber)
                        .put("discNumber", track.discNumber)
                )
            }
        }
        prefs(context).edit().putString(KEY_MISSING, json.toString()).apply()
    }

    fun missingTracks(context: Context): List<MusicTrack> {
        val array = runCatching { JSONArray(prefs(context).getString(KEY_MISSING, "[]")) }.getOrDefault(JSONArray())
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val uri = runCatching { Uri.parse(item.optString("uri")) }.getOrNull() ?: continue
                if (uri == Uri.EMPTY) continue
                add(
                    MusicTrack(
                        id = item.optLong("id", -1L),
                        title = item.optString("title", "Título desconocido"),
                        artist = item.optString("artist", "Artista desconocido"),
                        album = item.optString("album", "Álbum desconocido"),
                        albumId = item.optLong("albumId", 0L),
                        duration = item.optLong("duration", 0L),
                        uri = uri,
                        dateAdded = item.optLong("dateAdded", 0L),
                        path = item.optString("path").takeIf { it.isNotBlank() },
                        trackNumber = item.optInt("trackNumber", 0),
                        discNumber = item.optInt("discNumber", 0)
                    )
                )
            }
        }
    }

    fun clearMissing(context: Context) {
        prefs(context).edit().remove(KEY_MISSING).apply()
    }

    fun pruneMissingUris(context: Context, missing: Collection<MusicTrack>) {
        val uris = missing.map { it.uri.toString() }.toSet()
        val imports = prefs(context).getStringSet(KEY_IMPORTED, emptySet()).orEmpty().filterNot { it in uris }.toSet()
        prefs(context).edit().putStringSet(KEY_IMPORTED, imports).apply()
        val map = readFolderTrackMap(context).mapValues { (_, values) -> values.filterNot { it in uris } }
        saveFolderTrackMap(context, map)
        clearMissing(context)
    }

    fun readTrack(context: Context, uriString: String): MusicTrack? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull().orEmpty().ifBlank { uri.lastPathSegment.orEmpty() }
        val fileTitle = name.substringBeforeLast('.', name).ifBlank { "Título desconocido" }

        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var duration = 0L
        var trackNumber = 0
        var discNumber = 0
        var year = 0
        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                trackNumber = MusicRepository.parseLeadingNumber(
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                ).rem(1000)
                discNumber = MusicRepository.parseLeadingNumber(
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)
                )
                year = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
                    ?.trim()?.take(4)?.toIntOrNull()?.takeIf { it in 1000..3000 } ?: 0
            } finally {
                runCatching { retriever.release() }
            }
        }

        val stableId = stableId(uriString)
        val modified = runCatching { DocumentFile.fromSingleUri(context, uri)?.lastModified() ?: 0L }.getOrDefault(0L)
        return MusicTrack(
            id = stableId,
            title = title.cleanOrNull() ?: fileTitle,
            artist = artist.cleanOrNull() ?: "Artista desconocido",
            album = album.cleanOrNull() ?: "Álbum desconocido",
            albumId = 0L,
            duration = duration,
            uri = uri,
            dateAdded = modified / 1000L,
            path = uriString,
            trackNumber = trackNumber,
            discNumber = discNumber,
            year = year
        )
    }

    private fun String?.cleanOrNull(): String? =
        this?.trim()?.replace(Regex("\\s+"), " ")?.takeIf { it.isNotBlank() && !it.equals("<unknown>", true) }

    private fun stableId(uri: String): Long {
        var hash = -3750763034362895579L
        uri.toByteArray(Charsets.UTF_8).forEach { byte ->
            hash = (hash xor (byte.toLong() and 0xffL)) * 1099511628211L
        }
        return (hash or Long.MIN_VALUE).let { if (it == -1L) Long.MIN_VALUE else it }
    }

}
