package com.pulsarrm.nativeplayer

import android.net.Uri

data class MusicTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val duration: Long,
    val uri: Uri,
    val dateAdded: Long,
    val path: String? = null,
    val trackNumber: Int = 0,
    val discNumber: Int = 0,
    /** El nombre del álbum fue cambiado por la persona dentro de la app. */
    val albumEdited: Boolean = false,
    /** Año de lanzamiento de las etiquetas del archivo; 0 cuando no existe. */
    val year: Int = 0
)
