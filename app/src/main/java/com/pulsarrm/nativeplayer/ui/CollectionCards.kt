package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pulsarrm.nativeplayer.AlbumGroup
import com.pulsarrm.nativeplayer.ArtSize
import com.pulsarrm.nativeplayer.ArtistGroup
import com.pulsarrm.nativeplayer.ArtworkLoader
import com.pulsarrm.nativeplayer.CoverColors
import com.pulsarrm.nativeplayer.MusicTrack

@Composable
fun adaptiveCardWidth(fraction: Float = 0.43f, min: Dp = 150.dp, max: Dp = 230.dp): Dp {
    val screen = LocalConfiguration.current.screenWidthDp.dp
    return (screen * fraction).coerceIn(min, max)
}

@Composable
fun rememberCoverTrack(tracks: List<MusicTrack>): MusicTrack? {
    val context = LocalContext.current.applicationContext
    val firstId = tracks.firstOrNull()?.id
    var chosen by remember(firstId) { mutableStateOf(tracks.firstOrNull()) }
    LaunchedEffect(firstId) {
        for (candidate in tracks.take(5)) {
            if (ArtworkLoader.load(context, candidate, ArtSize.SMALL) != null) {
                chosen = candidate
                return@LaunchedEffect
            }
        }
        chosen = tracks.firstOrNull()
    }
    return chosen
}

fun songsLabel(count: Int): String = if (count == 1) tr("1 canción") else tr("{0} canciones", count)

fun totalDurationLabel(ms: Long): String {
    val minutes = (ms / 60_000L).toInt()
    return if (minutes >= 60) (minutes / 60).toString() + " h " + (minutes % 60) + tr(" min") else maxOf(1, minutes).toString() + tr(" min")
}

@Composable
fun AlbumCard(album: AlbumGroup, width: Dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val coverTrack = rememberCoverTrack(album.tracks)
    Column(modifier.width(width).clickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(Modifier.size(width).pressScale().depthTilt()) {
            Cover(coverTrack, Modifier.size(width), 18.dp, if (width > 200.dp) ArtSize.LARGE else ArtSize.MEDIUM)
        }
        Spacer(Modifier.height(8.dp))
        Text(album.title, color = scheme.onBackground, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(album.artist, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(songsLabel(album.tracks.size), color = scheme.onSurfaceVariant.copy(alpha = 0.8f),
            style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun ArtistCard(artist: ArtistGroup, size: Dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val coverTrack = rememberCoverTrack(artist.albums.firstOrNull()?.tracks ?: artist.tracks)
    val ring = coverTrack?.let { ArtworkLoader.peekSeed(it.id)?.seed }?.let { Color(CoverColors.accentArgb(it)) } ?: scheme.primary
    Column(modifier.width(size).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(Modifier.size(size).pressScale().border(BorderStroke(2.dp, ring.copy(alpha = 0.75f)), CircleShape).padding(5.dp)) {
            Cover(coverTrack, Modifier.size(size - 10.dp).clip(CircleShape), size / 2,
                if (size > 150.dp) ArtSize.LARGE else ArtSize.MEDIUM)
        }
        Spacer(Modifier.height(8.dp))
        Text(artist.name, color = scheme.onBackground, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(artist.albums.size.toString() + if (artist.albums.size == 1) tr(" álbum") else tr(" álbumes"),
            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
    }
}

@Composable
fun PlaylistCard(art: CoverArt, title: String, subtitle: String, count: Int, width: Dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.width(width).clickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(Modifier.size(width).pressScale()) {
            AnimatedCover(art, Modifier.size(width), 22.dp)
        }
        Spacer(Modifier.height(8.dp))
        Text(title, color = scheme.onBackground, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(songsLabel(count), color = scheme.onSurfaceVariant.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
    }
}
