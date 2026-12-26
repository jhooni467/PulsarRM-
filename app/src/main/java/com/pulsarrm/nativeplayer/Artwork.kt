package com.pulsarrm.nativeplayer

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

enum class ArtSize(val px: Int) { SMALL(192), MEDIUM(480), LARGE(1080) }

class Artwork(val bitmap: Bitmap, val accent: Int?, val seed: CoverSeed?)
class SeedResult(val seed: CoverSeed?)

object ArtworkLoader {
    private const val SYSTEM_PX = 720
    private const val TAG = "PulsarArtwork"
    private val cache = object : LruCache<String, Artwork>((Runtime.getRuntime().maxMemory() / 8 / 1024).toInt()) {
        override fun sizeOf(key: String, value: Artwork): Int = value.bitmap.byteCount / 1024
    }
    private val seedCache = LruCache<Long, SeedResult>(512)
    private val missing = java.util.Collections.synchronizedSet(HashSet<Long>())
    private val decodeGate = Semaphore(3)
    private fun key(trackId: Long, size: ArtSize) = "${trackId}@${size.px}"

    /** Sube cuando cambia alguna portada, para que las pantallas vuelvan a cargarla. */
    var revision by mutableIntStateOf(0)
        private set

    /** Descarta lo guardado en memoria de esta canción (portada editada o quitada). */
    fun invalidate(trackId: Long) {
        for (size in ArtSize.values()) cache.remove(key(trackId, size))
        missing.remove(trackId)
        seedCache.remove(trackId)
        revision += 1
    }

    fun peek(trackId: Long, size: ArtSize = ArtSize.MEDIUM): Artwork? = cache.get(key(trackId, size))

    fun peekBest(trackId: Long, size: ArtSize): Artwork? {
        peek(trackId, size)?.let { return it }
        for (candidate in ArtSize.values().sortedByDescending { it.px }) {
            if (candidate == size) continue
            peek(trackId, candidate)?.let { return it }
        }
        return null
    }

    fun peekSeed(trackId: Long): SeedResult? = seedCache.get(trackId)

    suspend fun seedFor(context: Context, track: MusicTrack): CoverSeed? {
        seedCache.get(track.id)?.let { return it.seed }
        return load(context, track, ArtSize.SMALL)?.seed
    }

    suspend fun load(context: Context, track: MusicTrack, size: ArtSize = ArtSize.MEDIUM): Artwork? =
        withContext(Dispatchers.IO) {
            cache.get(key(track.id, size))?.let { return@withContext it }
            if (track.id in missing) return@withContext null
            var failed = false
            val bitmap = decodeGate.withPermit {
                cache.get(key(track.id, size))?.let { return@withPermit null }
                try {
                    decode(context, track, size.px)
                } catch (error: Exception) {
                    failed = true
                    Log.w(TAG, "No se pudo leer la portada de ${track.id}", error)
                    null
                } catch (error: OutOfMemoryError) {
                    failed = true
                    Log.w(TAG, "Sin memoria para la portada de ${track.id}", error)
                    null
                }
            }
            cache.get(key(track.id, size))?.let { return@withContext it }
            if (bitmap == null) {
                if (failed) return@withContext null // se volverá a intentar: no es lo mismo que «no tiene portada»
                missing.add(track.id)
                if (seedCache.get(track.id) == null) seedCache.put(track.id, SeedResult(null))
                return@withContext null
            }
            val seed = seedCache.get(track.id)?.seed ?: extractSeed(bitmap)
            seedCache.put(track.id, SeedResult(seed))
            val accent = runCatching {
                val palette = Palette.from(bitmap).maximumColorCount(16).generate()
                (palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: palette.dominantSwatch)?.rgb
            }.getOrNull() ?: seed?.let { CoverColors.accentArgb(it) }
            Artwork(bitmap, accent, seed).also { cache.put(key(track.id, size), it) }
        }

    private fun decode(context: Context, track: MusicTrack, targetPx: Int): Bitmap? {
        // La portada elegida por la persona tiene prioridad; si la quitó, no se muestra ninguna.
        TrackMetadataStore.coverFile(context, track.id)?.let { file ->
            runCatching { file.readBytes() }.getOrNull()?.let { bytes ->
                decodeSampled(bytes, targetPx)?.let { return it }
            }
        }
        if (TrackMetadataStore.isCoverRemoved(context, track.id)) return null
        // Filas pequeñas: la miniatura de MediaStore basta y es rápida. En tamaños grandes se usa siempre el original,
        // porque la miniatura del sistema puede tener mucha menos resolución y verse borrosa.
        if (Build.VERSION.SDK_INT >= 29 && targetPx <= ArtSize.SMALL.px) {
            thumbnail(context, track.uri, targetPx)?.let { return it }
        }
        embeddedPicture(context, track.uri)?.let { bytes -> decodeSampled(bytes, targetPx)?.let { return it } }
        runCatching { loadLegacy(context, track, targetPx) }.getOrNull()?.let { return it }
        if (Build.VERSION.SDK_INT >= 29) {
            thumbnail(context, track.uri, targetPx)?.let { return it }
            if (track.albumId > 0L) {
                thumbnail(context, ContentUris.withAppendedId(MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI, track.albumId), targetPx)
                    ?.let { return it }
            }
        }
        return null
    }

    private fun thumbnail(context: Context, uri: Uri, targetPx: Int): Bitmap? =
        if (Build.VERSION.SDK_INT >= 29) {
            runCatching { context.contentResolver.loadThumbnail(uri, Size(targetPx, targetPx), null) }.getOrNull()
        } else null

    /** Carga síncrona para la notificación y la pantalla de bloqueo (llamar fuera del hilo principal). */
    fun loadForSystem(context: Context, track: MusicTrack): Bitmap? =
        cache.get(key(track.id, ArtSize.LARGE))?.bitmap ?: cache.get(key(track.id, ArtSize.MEDIUM))?.bitmap
            ?: decode(context, track, SYSTEM_PX)

    private fun embeddedPicture(context: Context, uri: Uri): ByteArray? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.embeddedPicture
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeSampled(bytes: ByteArray, targetPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetPx && bounds.outHeight / (sample * 2) >= targetPx) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun loadLegacy(context: Context, track: MusicTrack, targetPx: Int): Bitmap? {
        if (track.albumId <= 0L) return null
        val artUri = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), track.albumId)
        val bytes = context.contentResolver.openInputStream(artUri)?.use { it.readBytes() } ?: return null
        return decodeSampled(bytes, targetPx)
    }

    private fun extractSeed(bitmap: Bitmap): CoverSeed? = runCatching {
        val size = CoverColors.SAMPLE_SIZE
        val source = if (Build.VERSION.SDK_INT >= 26 && bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
        } else bitmap
        val small = Bitmap.createScaledBitmap(source, size, size, true)
        val pixels = IntArray(size * size)
        small.getPixels(pixels, 0, size, 0, 0, size, size)
        if (small !== source) small.recycle()
        if (source !== bitmap) source.recycle()
        CoverColors.pick(pixels)
    }.onFailure { Log.w(TAG, "No se pudo analizar el color de la portada", it) }.getOrNull()
}
