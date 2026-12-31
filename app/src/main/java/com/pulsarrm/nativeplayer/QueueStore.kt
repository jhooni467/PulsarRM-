package com.pulsarrm.nativeplayer

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Cola, pista y posición guardadas para recuperarlas si Android cierra el proceso en segundo plano. */
object QueueStore {
    private const val FILE = "playback_queue.json"
    private const val PREFS = "pulsar_playback_state"

    /** La lista completa solo se escribe cuando cambia la cola. */
    fun saveItems(context: Context, player: Player) {
        val array = JSONArray()
        for (i in 0 until player.mediaItemCount) {
            val item = player.getMediaItemAt(i)
            val uri = item.localConfiguration?.uri ?: continue
            val data = item.mediaMetadata
            array.put(
                JSONObject().put("id", item.mediaId).put("uri", uri.toString())
                    .put("title", data.title?.toString() ?: "").put("artist", data.artist?.toString() ?: "")
                    .put("album", data.albumTitle?.toString() ?: "").put("art", data.artworkUri?.toString() ?: "")
            )
        }
        val directory = context.filesDir
        writer.execute { writeItems(directory, array) }
    }

    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor()

    private fun writeItems(directory: File, array: JSONArray) {
        runCatching {
            val target = File(directory, FILE)
            val temp = File(directory, "$FILE.tmp")
            temp.writeText(array.toString())
            if (!temp.renameTo(target)) { target.writeText(array.toString()); temp.delete() }
        }
    }

    fun savePosition(context: Context, player: Player) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("index", player.currentMediaItemIndex)
            .putString("id", player.currentMediaItem?.mediaId)
            .putLong("position", player.currentPosition.coerceAtLeast(0L))
            .putBoolean("shuffle", player.shuffleModeEnabled)
            .putInt("repeat", player.repeatMode)
            .apply()
    }

    /** Recupera la cola en pausa y sin prepararla (no pide el foco de audio ni muestra notificación). */
    fun restore(context: Context, player: Player) {
        val saved = load(context) ?: return
        player.setMediaItems(saved.items, saved.index, saved.position)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        player.shuffleModeEnabled = prefs.getBoolean("shuffle", false)
        player.repeatMode = prefs.getInt("repeat", Player.REPEAT_MODE_OFF)
    }

    class Saved(val items: List<MediaItem>, val index: Int, val position: Long)

    /** Cola guardada, o null si no hay ninguna. */
    fun load(context: Context): Saved? {
        val array = runCatching { JSONArray(File(context.filesDir, FILE).readText()) }.getOrNull() ?: return null
        val items = buildList {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val uri = o.optString("uri").takeIf { it.isNotBlank() } ?: continue
                val metadata = MediaMetadata.Builder()
                    .setTitle(o.optString("title")).setArtist(o.optString("artist")).setAlbumTitle(o.optString("album"))
                    .setArtworkUri(o.optString("art").takeIf { it.isNotBlank() }?.let(Uri::parse))
                    .build()
                add(MediaItem.Builder().setMediaId(o.optString("id")).setUri(Uri.parse(uri)).setMediaMetadata(metadata).build())
            }
        }
        if (items.isEmpty()) return null
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val savedId = prefs.getString("id", null)
        var index = prefs.getInt("index", 0).coerceIn(0, items.lastIndex)
        if (items[index].mediaId != savedId) index = items.indexOfFirst { it.mediaId == savedId }.coerceAtLeast(0)
        val position = if (items[index].mediaId == savedId) prefs.getLong("position", 0L) else 0L
        return Saved(items, index, position)
    }
}
