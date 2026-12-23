package com.pulsarrm.nativeplayer

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore

object MusicRepository {
    fun getTracks(context: Context): List<MusicTrack> {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val hasDiscColumn = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.DATA)
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.YEAR)
            if (hasDiscColumn) add(MediaStore.Audio.Media.DISC_NUMBER)
        }.toTypedArray()
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val tracks = mutableListOf<MusicTrack>()

        val cursor = context.contentResolver.query(
            collection,
            projection,
            selection,
            null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        ) ?: throw IllegalStateException(tr("No se pudo leer la música del teléfono."))
        cursor.use {
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val displayNameColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val pathColumn = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
            val trackColumn = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
            val yearColumn = cursor.getColumnIndex(MediaStore.Audio.Media.YEAR)
            val discColumn = if (hasDiscColumn) cursor.getColumnIndex(MediaStore.Audio.Media.DISC_NUMBER) else -1

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val displayName = cursor.getString(displayNameColumn)
                val fileTitle = displayName
                    ?.substringBeforeLast('.', displayName)
                    ?.takeIf { it.isNotBlank() && !it.trim().all(Char::isDigit) }

                val title = normalizeMetadata(cursor.getString(titleColumn))
                    ?.takeUnless { it.equals("<unknown>", ignoreCase = true) }
                    ?: normalizeMetadata(fileTitle)
                    ?: "Título desconocido"

                val artist = normalizeMetadata(cursor.getString(artistColumn))
                    ?.takeUnless { it.equals("<unknown>", ignoreCase = true) }
                    ?: "Artista desconocido"

                val album = normalizeMetadata(cursor.getString(albumColumn))
                    ?.takeUnless { it.equals("<unknown>", ignoreCase = true) }
                    ?: "Álbum desconocido"

                // Android guarda disco * 1000 + pista en TRACK cuando la etiqueta trae ambos datos.
                val rawTrack = if (trackColumn >= 0) cursor.getInt(trackColumn) else 0
                val discFromTrack = if (rawTrack >= 1000) rawTrack / 1000 else 0
                val discFromColumn = if (discColumn >= 0) parseLeadingNumber(cursor.getString(discColumn)) else 0

                tracks += MusicTrack(
                    id = id,
                    title = title,
                    artist = artist,
                    album = album,
                    albumId = cursor.getLong(albumIdColumn),
                    duration = cursor.getLong(durationColumn),
                    uri = ContentUris.withAppendedId(collection, id),
                    dateAdded = cursor.getLong(dateColumn),
                    path = if (pathColumn >= 0) cursor.getString(pathColumn) else null,
                    trackNumber = rawTrack.rem(1000),
                    discNumber = if (discFromColumn > 0) discFromColumn else discFromTrack,
                    year = if (yearColumn >= 0) cursor.getInt(yearColumn).takeIf { it in 1000..3000 } ?: 0 else 0
                )
            }
        }
        return tracks
    }

    /** Convierte «3» o «3/12» en 3; cualquier otro valor se trata como ausente (0). */
    fun parseLeadingNumber(value: String?): Int =
        value?.trim()?.substringBefore('/')?.trim()?.toIntOrNull()?.takeIf { it > 0 } ?: 0

    private fun normalizeMetadata(value: String?): String? {
        return value
            ?.trim()
            ?.replace(Regex("\\s+"), " ")
            ?.takeIf { it.isNotEmpty() }
    }
}
