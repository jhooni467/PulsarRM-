package com.pulsarrm.nativeplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * Carátula para la notificación, la pantalla de bloqueo y el reproductor del sistema. Lee la imagen incrustada o elegida del
 * propio archivo (también en carpetas autorizadas, donde la antigua ruta «albumart» no existe).
 */
@UnstableApi
class SystemArtwork(context: Context) : BitmapLoader {
    private val app = context.applicationContext
    private val executor = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor { task ->
        Thread(task, "pulsar-artwork").apply { priority = Thread.MIN_PRIORITY }
    })

    override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = submit {
        BitmapFactory.decodeByteArray(data, 0, data.size)
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = submit {
        if (uri.scheme == SCHEME) {
            val file = Uri.parse(uri.getQueryParameter("u") ?: return@submit null)
            ArtworkLoader.loadForSystem(
                app,
                MusicTrack(
                    id = uri.getQueryParameter("id")?.toLongOrNull() ?: 0L, title = "", artist = "", album = "",
                    albumId = uri.getQueryParameter("album")?.toLongOrNull() ?: 0L, duration = 0L, uri = file,
                    dateAdded = 0L, path = null, trackNumber = 0, discNumber = 0, year = 0
                )
            )
        } else {
            app.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        }
    }

    private fun submit(block: () -> Bitmap?): ListenableFuture<Bitmap> =
        Futures.submit(Callable { block() ?: error("Sin carátula") }, executor)

    companion object {
        private const val SCHEME = "pulsar-art"

        fun uriFor(id: Long, albumId: Long, file: Uri): Uri = Uri.Builder().scheme(SCHEME).authority("track")
            .appendQueryParameter("u", file.toString())
            .appendQueryParameter("id", id.toString())
            .appendQueryParameter("album", albumId.toString())
            .build()
    }
}
