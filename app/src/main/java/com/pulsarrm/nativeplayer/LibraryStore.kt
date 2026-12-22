package com.pulsarrm.nativeplayer

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/** Canción en caché con su origen («m» MediaStore, «i» importada, «f:<carpeta>») y la huella del archivo. */
data class CachedTrack(val track: MusicTrack, val source: String, val size: Long = 0L, val modified: Long = 0L)

data class LibraryRefresh(
    val entries: List<CachedTrack>,
    /** Carpetas que Android ya no deja leer: hay que volver a elegirlas. */
    val lostPermission: List<String>,
    /** Carpetas que no se pudieron revisar esta vez (se conserva lo que ya se conocía). */
    val failed: List<String>,
    /** Canciones que ya no están en su carpeta. */
    val removed: List<MusicTrack>
)

/**
 * Biblioteca guardada en el teléfono. Al abrir la app se muestra al instante; después se revisa de forma incremental. La caché
 * solo se sustituye cuando una revisión termina, y un fallo o un permiso perdido nunca borran lo ya conocido.
 */
object LibraryStore {
    private const val FILE = "library_cache.json"
    private const val TAG = "PulsarRM-Library"
    const val MEDIA = "m"
    const val IMPORT = "i"
    private const val FOLDER = "f:"
    private const val MAX_DEPTH = 16
    private const val MAX_FILES = 12_000
    private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "flac", "ogg", "oga", "opus", "wav", "wma", "amr", "mka")

    fun folderSource(uri: String) = FOLDER + uri

    @Synchronized
    fun load(context: Context): List<CachedTrack> {
        val array = runCatching { JSONArray(File(context.filesDir, FILE).readText()) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val uri = o.optString("uri").takeIf { it.isNotBlank() } ?: continue
                add(
                    CachedTrack(
                        MusicTrack(
                            id = o.optLong("id"), title = o.optString("title"), artist = o.optString("artist"),
                            album = o.optString("album"), albumId = o.optLong("albumId"), duration = o.optLong("duration"),
                            uri = Uri.parse(uri), dateAdded = o.optLong("added"), path = o.optString("path").takeIf { it.isNotBlank() },
                            trackNumber = o.optInt("track"), discNumber = o.optInt("disc"), year = o.optInt("year")
                        ),
                        o.optString("source", MEDIA), o.optLong("size"), o.optLong("modified")
                    )
                )
            }
        }
    }

    /** Escritura atómica: o queda la biblioteca nueva entera o la anterior. */
    @Synchronized
    fun save(context: Context, entries: List<CachedTrack>) {
        val array = JSONArray()
        entries.forEach { e ->
            val t = e.track
            array.put(
                JSONObject().put("id", t.id).put("title", t.title).put("artist", t.artist).put("album", t.album)
                    .put("albumId", t.albumId).put("duration", t.duration).put("uri", t.uri.toString()).put("added", t.dateAdded)
                    .put("path", t.path ?: "").put("track", t.trackNumber).put("disc", t.discNumber).put("year", t.year)
                    .put("source", e.source).put("size", e.size).put("modified", e.modified)
            )
        }
        val target = File(context.filesDir, FILE)
        val temp = File(context.filesDir, "$FILE.tmp")
        temp.writeText(array.toString())
        if (!temp.renameTo(target)) { target.writeText(array.toString()); temp.delete() }
    }

    fun hasMediaPermission(context: Context): Boolean = ContextCompat.checkSelfPermission(
        context,
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    ) == PackageManager.PERMISSION_GRANTED

    fun hasFolderPermission(context: Context, treeUri: String): Boolean =
        context.contentResolver.persistedUriPermissions.any { it.isReadPermission && it.uri.toString() == treeUri }

    fun refresh(context: Context, cached: List<CachedTrack>): LibraryRefresh {
        val lost = mutableListOf<String>()
        val failed = mutableListOf<String>()
        val removed = mutableListOf<MusicTrack>()
        val result = ArrayList<CachedTrack>()
        val cachedByUri = cached.associateBy { it.track.uri.toString() }

        if (NativeLibrarySources.usesFoldersOnly(context)) {
            for (folder in NativeLibrarySources.folders(context)) {
                val source = folderSource(folder.uri)
                val known = cached.filter { it.source == source }
                if (!hasFolderPermission(context, folder.uri)) {
                    lost += folder.name; result += known; continue
                }
                val listing = runCatching { listFolder(context, folder.uri) }
                    .onFailure { Log.w(TAG, "No se pudo revisar ${folder.name}", it) }.getOrNull()
                if (listing == null) { failed += folder.name; result += known; continue }
                val plan = LibraryLogic.plan(
                    known.associate { it.track.uri.toString() to LibraryLogic.FileStamp(it.size, it.modified) }, listing
                )
                for ((uri, stamp) in listing) {
                    val old = cachedByUri[uri]
                    if (uri in plan.reuse && old != null) { result += old.copy(source = source); continue }
                    val track = NativeLibrarySources.readTrack(context, uri)
                    if (track != null) result += CachedTrack(track, source, stamp.size, stamp.modified)
                    else if (old != null) result += old
                }
                removed += known.filter { it.track.uri.toString() in plan.removed }.map { it.track }
                NativeLibrarySources.saveFolderTrackUris(context, folder.uri, listing.keys.toList())
            }
        } else {
            val known = cached.filter { it.source == MEDIA }
            // Sin permiso MediaStore devuelve una lista vacía: no se toca lo que ya se conocía.
            val fresh = if (!hasMediaPermission(context)) null
            else runCatching { MusicRepository.getTracks(context) }
                .onFailure { Log.w(TAG, "No se pudo consultar MediaStore", it) }.getOrNull()
            if (fresh == null) result += known else fresh.forEach { result += CachedTrack(it, MEDIA) }
        }

        for (uri in NativeLibrarySources.importedUris(context)) {
            val old = cachedByUri[uri]
            val stamp = runCatching { documentStamp(context, Uri.parse(uri)) }.getOrNull()
            when {
                stamp == null -> if (old != null) result += old.copy(source = IMPORT)
                old != null && LibraryLogic.FileStamp(old.size, old.modified) == stamp -> result += old.copy(source = IMPORT)
                else -> NativeLibrarySources.readTrack(context, uri)?.let { result += CachedTrack(it, IMPORT, stamp.size, stamp.modified) }
            }
        }
        // La misma canción alcanzada por dos carpetas (una dentro de otra) o importada además aparece una sola vez.
        return LibraryRefresh(result.distinctBy { identity(it.track.uri) }, lost, failed, removed)
    }

    fun identity(uri: Uri): String = runCatching {
        "${uri.authority}|${DocumentsContract.getDocumentId(uri)}"
    }.getOrDefault(uri.toString())

    private fun documentStamp(context: Context, uri: Uri): LibraryLogic.FileStamp? =
        context.contentResolver.query(
            uri, arrayOf(DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null
        )?.use { c -> if (c.moveToFirst()) LibraryLogic.FileStamp(c.getLong(0), c.getLong(1)) else null }

    /**
     * Lista los audios de una carpeta con una sola consulta por directorio (sin abrir los archivos). Cualquier fallo lanza una
     * excepción para que no se confunda una lista incompleta con archivos borrados.
     */
    private fun listFolder(context: Context, treeUri: String): Map<String, LibraryLogic.FileStamp> {
        val tree = Uri.parse(treeUri)
        val found = LinkedHashMap<String, LibraryLogic.FileStamp>()
        val visited = HashSet<String>()
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        fun walk(documentId: String, depth: Int) {
            if (depth > MAX_DEPTH || !visited.add(documentId)) return
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, documentId)
            val cursor = context.contentResolver.query(children, columns, null, null, null)
                ?: throw IllegalStateException("La carpeta no respondió")
            val folders = ArrayList<String>()
            cursor.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1).orEmpty()
                    val mime = c.getString(2).orEmpty()
                    if (name.startsWith(".")) continue
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) folders += id
                    else if (found.size < MAX_FILES && isAudio(name, mime)) {
                        found[DocumentsContract.buildDocumentUriUsingTree(tree, id).toString()] =
                            LibraryLogic.FileStamp(c.getLong(3), c.getLong(4))
                    }
                }
            }
            folders.forEach { walk(it, depth + 1) }
        }

        walk(DocumentsContract.getTreeDocumentId(tree), 0)
        return found
    }

    private fun isAudio(name: String, mime: String): Boolean =
        mime.startsWith("audio/") || mime == "application/ogg" ||
            name.substringAfterLast('.', "").lowercase(Locale.ROOT) in AUDIO_EXTENSIONS

    fun releasePermission(context: Context, uri: String) {
        runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }
}
