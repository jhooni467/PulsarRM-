package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.ArtistNames
import com.pulsarrm.nativeplayer.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulsarrm.nativeplayer.ArtSize
import com.pulsarrm.nativeplayer.MusicTrack
import com.pulsarrm.nativeplayer.Pick
import com.pulsarrm.nativeplayer.PickKind
import com.pulsarrm.nativeplayer.PickReason
import com.pulsarrm.nativeplayer.PlayerViewModel

private class PickCard(val pick: Pick, val title: String, val subtitle: String, val art: MusicTrack?, val cover: String?, val play: Boolean, val action: () -> Unit)

/** «Selecciones para ti»: hasta 5 tarjetas grandes, calculadas en el teléfono a partir de lo que se escucha. */
@Composable
fun RecommendationsRow(vm: PlayerViewModel, onOpenCollection: (String, String) -> Unit) {
    val picks by androidx.compose.runtime.produceState(emptyList<Pick>(), vm.tracks, vm.playCounts, vm.recentlyPlayedIds, vm.favoriteIds, vm.playlists, vm.albumGroups) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { vm.recommendations() }
    }
    val byId = remember(vm.tracks) { vm.tracks.associateBy { it.id } }
    val songQueue = picks.filter { it.kind == PickKind.SONG }.mapNotNull { byId[it.key.toLongOrNull()] }

    val cards = picks.mapNotNull { pick ->
        when (pick.kind) {
            PickKind.SONG -> byId[pick.key.toLongOrNull()]?.let { t -> PickCard(pick, t.title, ArtistNames.display(t.artist), t, null, true) { vm.play(t, songQueue) } }
            PickKind.ALBUM -> vm.albumGroups.firstOrNull { it.key == pick.key }?.let { a ->
                PickCard(pick, a.title, a.artist, a.tracks.firstOrNull(), null, false) { onOpenCollection(KIND_ALBUM, a.key) }
            }
            PickKind.ARTIST -> vm.artistGroups.firstOrNull { it.key == pick.key }?.let { a ->
                PickCard(pick, a.name, songCount(a.tracks.size), a.tracks.firstOrNull(), null, false) { onOpenCollection(KIND_ARTIST, a.key) }
            }
            PickKind.PLAYLIST -> vm.playlists.firstOrNull { it.id == pick.key }?.let { p ->
                val tracks = vm.playlistTracks(p.id)
                PickCard(pick, p.name, songCount(tracks.size), tracks.firstOrNull(), p.cover, false) { onOpenCollection(KIND_USER_LIST, p.id) }
            }
        }
    }

    val width = adaptiveCardWidth(0.78f, 250.dp, 340.dp)
    LazyRow(Modifier.fullBleed(20.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), contentPadding = PaddingValues(vertical = 14.dp, horizontal = 20.dp)) {
        items(cards, key = { "${it.pick.kind}-${it.pick.key}" }) { card -> RecommendationCard(card, Modifier.width(width).height(width * 1.18f)) }
    }
}

/** Carátula a sangre, con luz superior, sombra del color del tema y sin marcos. */
@Composable
private fun RecommendationCard(card: PickCard, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val effects = LocalVisualEffects.current
    val shape = RoundedCornerShape(30.dp)
    val deep = lerp(Color(0xFF07070C), scheme.primary, 0.22f)
    val label = when (card.pick.reason) {
        PickReason.RECENT -> tr("Escuchada recientemente")
        PickReason.ADDED -> tr("Añadida hace poco")
        PickReason.TOP_ARTIST -> tr("Artista que más escuchas")
        PickReason.TOP_ALBUM -> tr("Álbum que más escuchas")
        PickReason.REDISCOVER -> tr("Vuelve a escucharla")
        PickReason.DISCOVER -> tr("Por descubrir")
        PickReason.YOUR_PLAYLIST -> tr("Tu lista")
    }
    Box(
        modifier.shadow(if (effects) 14.dp else 2.dp, shape, ambientColor = scheme.primary, spotColor = scheme.primary)
            .clip(shape).background(deep).clickable(onClick = card.action)
    ) {
        if (card.cover != null) PlaylistCover(card.cover, Modifier.fillMaxSize(), 0.dp)
        else Cover(card.art, Modifier.fillMaxSize(), 0.dp, ArtSize.LARGE)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (effects) 0.14f else 0f),
                    0.22f to Color.Transparent,
                    0.48f to Color.Transparent,
                    0.72f to deep.copy(alpha = 0.78f),
                    1f to deep.copy(alpha = 0.97f)
                )
            )
        )
        Row(
            Modifier.align(Alignment.BottomStart).padding(18.dp),
            verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, color = lerp(scheme.primary, Color.White, 0.55f), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(card.title, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(card.subtitle, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.size(52.dp).shadow(8.dp, CircleShape).clip(CircleShape).background(scheme.primary), contentAlignment = Alignment.Center) {
                Icon(
                    if (card.play) PulsarIcons.PlayArrow else PulsarIcons.ChevronRight,
                    if (card.play) tr("Reproducir") else tr("Abrir"), Modifier.size(30.dp), tint = scheme.onPrimary
                )
            }
        }
    }
}
