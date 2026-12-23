package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsarrm.nativeplayer.ArtSize
import com.pulsarrm.nativeplayer.MusicGroups
import com.pulsarrm.nativeplayer.MusicTrack
import com.pulsarrm.nativeplayer.PlayerViewModel

/**
 * Tratamiento visual de un álbum, elegido según su portada (sin cambiar el tema general de la app):
 *  - vivid = true  → «Colores intensos»: fondo con el color dominante de la portada.
 *  - vivid = false → «Inmersiva»: fondo oscuro teñido por la portada, con la portada difuminada arriba.
 * Se elige «intensos» cuando el color dominante es saturado y luminoso; si no, «inmersiva».
 */
data class AlbumStyle(
    val vivid: Boolean,
    val top: Color,
    val bottom: Color,
    val ink: Color,
    val subInk: Color,
    val accent: Color
)

@Composable
fun rememberAlbumStyle(track: MusicTrack?): AlbumStyle {
    val art = rememberArtwork(track, ArtSize.LARGE)
    val fallback = MaterialTheme.colorScheme.primary
    return remember(art, fallback) {
        val dominant = art?.accent?.let { Color(it) }
        val accent = dominant ?: fallback
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(accent.toArgb(), hsv)
        val vivid = dominant != null && hsv[1] >= 0.5f && hsv[2] in 0.4f..0.97f
        if (vivid) {
            val darkText = accent.luminance() > 0.42f
            val ink = if (darkText) Color(0xFF0F1012) else Color.White
            // El degradado conserva la luminancia del acento para que la tinta mantenga contraste en toda la pantalla.
            val bottom = lerp(accent, Color.Black, if (darkText) 0.12f else 0.5f)
            AlbumStyle(true, accent, bottom, ink, ink.copy(alpha = 0.74f), accent)
        } else {
            val base = Color(0xFF0C0C11)
            AlbumStyle(false, lerp(base, accent, 0.34f), base, Color.White, Color.White.copy(alpha = 0.68f), accent)
        }
    }
}

/** Año más frecuente entre las canciones del álbum, solo si las etiquetas lo traen. */
fun albumYear(tracks: List<MusicTrack>): Int? =
    tracks.map { it.year }.filter { it > 0 }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

private fun extensionOf(track: MusicTrack): String? {
    val raw = track.path ?: return null
    val clean = Uri.decode(raw).substringBefore('?').substringBefore('#')
    val extension = clean.substringAfterLast('.', "").lowercase()
    return extension.takeIf { it.length in 2..5 && it.all { c -> c.isLetterOrDigit() } }
}

/**
 * Formato de audio verificable por la extensión del archivo. Solo FLAC se declara «sin pérdida»;
 * no se inventan tasas de bits ni frecuencias de muestreo que la app no ha leído.
 */
fun audioFormatLabel(tracks: List<MusicTrack>): String? {
    val labels = tracks.mapNotNull { extensionOf(it) }.map {
        when (it) {
            "flac" -> tr("FLAC · sin pérdida")
            "mp3" -> "MP3"
            "m4a", "aac", "mp4" -> tr("AAC / M4A")
            "ogg", "oga" -> "OGG"
            "opus" -> tr("Opus")
            "wav" -> "WAV"
            "aif", "aiff" -> "AIFF"
            else -> it.uppercase()
        }
    }.distinct()
    return when {
        labels.isEmpty() -> null
        labels.size == 1 -> labels.first()
        else -> tr("Varios formatos")
    }
}

@Composable
fun ProfileBackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.30f))
            .clickable(role = Role.Button, onClickLabel = tr("Volver"), onClick = onBack),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Volver"), tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun ProfileActions(
    vm: PlayerViewModel,
    tracks: List<MusicTrack>,
    playContainer: Color,
    playContent: Color,
    secondaryContainer: Color,
    secondaryContent: Color,
    modifier: Modifier = Modifier
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(50.dp).clip(CircleShape).background(secondaryContainer)
                .clickable(enabled = tracks.isNotEmpty(), role = Role.Button, onClickLabel = tr("Reproducir en aleatorio")) {
                    vm.playCollection(tracks, shuffle = true)
                },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.Shuffle, contentDescription = tr("Aleatorio"), tint = secondaryContent) }
        Button(
            onClick = { vm.playCollection(tracks) },
            enabled = tracks.isNotEmpty(),
            modifier = Modifier.weight(1f).height(50.dp),
            shape = RoundedCornerShape(26.dp),
            colors = ButtonDefaults.buttonColors(containerColor = playContainer, contentColor = playContent)
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
            Text(tr("Reproducir"), fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp))
        }
        Box(
            Modifier.size(50.dp).clip(CircleShape).background(secondaryContainer)
                .clickable(enabled = tracks.isNotEmpty(), role = Role.Button, onClickLabel = tr("Añadir a la cola")) {
                    tracks.forEach(vm::addToQueue)
                },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.Add, contentDescription = tr("Añadir a la cola"), tint = secondaryContent) }
    }
}

/**
 * Perfil de artista: imagen grande arriba (collage de portadas reales, porque la biblioteca no trae fotos
 * de artistas), degradado para legibilidad, nombre destacado y acciones. Sin biografías ni datos inventados.
 */
@Composable
fun ArtistHero(vm: PlayerViewModel, content: CollectionContent, topInset: Dp, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val covers = remember(content.albums, content.tracks) {
        val fromAlbums = content.albums.mapNotNull { it.tracks.firstOrNull() }
        (if (fromAlbums.isNotEmpty()) fromAlbums else content.tracks.distinctBy { it.albumId }).take(4)
    }
    Box(Modifier.fillMaxWidth().height(440.dp).background(scheme.surfaceContainerHigh)) {
        when {
            covers.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                PulsarStar(Modifier.size(72.dp), scheme.primary.copy(alpha = 0.6f))
            }
            covers.size == 1 -> Cover(covers[0], Modifier.fillMaxSize(), 0.dp, ArtSize.LARGE)
            covers.size < 4 -> Row(Modifier.fillMaxSize()) {
                covers.forEach { Cover(it, Modifier.weight(1f).fillMaxHeight(), 0.dp, ArtSize.LARGE) }
            }
            else -> Column(Modifier.fillMaxSize()) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    Cover(covers[0], Modifier.weight(1f).fillMaxHeight(), 0.dp, ArtSize.LARGE)
                    Cover(covers[1], Modifier.weight(1f).fillMaxHeight(), 0.dp, ArtSize.LARGE)
                }
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    Cover(covers[2], Modifier.weight(1f).fillMaxHeight(), 0.dp, ArtSize.LARGE)
                    Cover(covers[3], Modifier.weight(1f).fillMaxHeight(), 0.dp, ArtSize.LARGE)
                }
            }
        }
        // Degradado: protege el botón superior y funde la imagen con el fondo para leer el nombre.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to scheme.background.copy(alpha = 0.55f),
                    0.25f to Color.Transparent,
                    0.5f to scheme.background.copy(alpha = 0.30f),
                    0.82f to scheme.background.copy(alpha = 0.92f),
                    1f to scheme.background
                )
            )
        )
        ProfileBackButton(onBack, Modifier.align(Alignment.TopStart).padding(top = topInset + 8.dp, start = 14.dp))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)) {
            Text(
                content.title,
                color = scheme.onBackground,
                fontSize = 36.sp,
                lineHeight = 40.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(content.subtitle, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(16.dp))
            ProfileActions(
                vm, content.tracks,
                playContainer = scheme.primary, playContent = scheme.onPrimary,
                secondaryContainer = scheme.surfaceContainerHigh.copy(alpha = 0.92f), secondaryContent = scheme.onSurface
            )
            Spacer(Modifier.height(14.dp))
        }
    }
}

/**
 * Perfil de álbum: portada protagonista, título, artista (pulsable), metadatos reales y acciones.
 * El tratamiento (intenso o inmersivo) lo decide [AlbumStyle] según la portada.
 */
@Composable
fun AlbumHero(
    vm: PlayerViewModel,
    content: CollectionContent,
    style: AlbumStyle,
    topInset: Dp,
    onBack: () -> Unit,
    onOpenArtist: (String) -> Unit
) {
    val coverTrack = content.tracks.firstOrNull()
    val effects = LocalVisualEffects.current
    val side = minOf(LocalConfiguration.current.screenWidthDp * 0.72f, 320f).dp
    val radius = if (style.vivid) 12.dp else 20.dp
    val meta = remember(content.tracks) {
        listOfNotNull(
            albumYear(content.tracks)?.toString(),
            songsLabel(content.tracks.size),
            totalDurationLabel(content.tracks.sumOf { it.duration }),
            audioFormatLabel(content.tracks)
        ).joinToString(" · ")
    }
    Box(Modifier.fillMaxWidth()) {
        if (!style.vivid && effects && coverTrack != null) {
            // Inmersiva: la portada difuminada da profundidad detrás del encabezado.
            Cover(
                coverTrack,
                Modifier.fillMaxWidth().height(560.dp).blur(46.dp).graphicsLayer { alpha = 0.5f },
                0.dp, ArtSize.LARGE
            )
            Box(
                Modifier.fillMaxWidth().height(560.dp).background(
                    Brush.verticalGradient(0f to Color.Transparent, 1f to style.bottom)
                )
            )
        }
        Column(Modifier.fillMaxWidth().padding(top = topInset + 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) { ProfileBackButton(onBack) }
            Spacer(Modifier.height(6.dp))
            Cover(
                coverTrack,
                Modifier.size(side).shadow(if (style.vivid) 10.dp else 26.dp, RoundedCornerShape(radius), clip = false),
                radius, ArtSize.LARGE
            )
            Spacer(Modifier.height(22.dp))
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    content.title,
                    color = style.ink,
                    fontSize = 27.sp,
                    lineHeight = 31.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                ArtistNames(
                    content.subtitle,
                    onOpenArtist = onOpenArtist,
                    style = MaterialTheme.typography.titleMedium,
                    color = style.ink.copy(alpha = 0.92f),
                    linkColor = style.ink
                )
                if (meta.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(meta, color = style.subInk, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(18.dp))
                ProfileActions(
                    vm, content.tracks,
                    playContainer = if (style.vivid) style.ink else Color.White,
                    playContent = if (style.vivid) style.top else Color(0xFF101014),
                    secondaryContainer = style.ink.copy(alpha = 0.16f),
                    secondaryContent = style.ink
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}
