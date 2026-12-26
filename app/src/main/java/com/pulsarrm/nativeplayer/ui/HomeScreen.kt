package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsarrm.nativeplayer.MusicGroups
import com.pulsarrm.nativeplayer.MusicTrack
import com.pulsarrm.nativeplayer.PlayerViewModel

/** Cabecera de Inicio: en temporada navideña se muestra el Winter Header; el resto del año, la clásica. */
private val HOME_MARGIN = 20.dp

@Composable
fun AppHeader(onOpenSettings: () -> Unit, onRefresh: (() -> Unit)? = null) {
    if (remember { WinterSeason.isActive() }) WinterHeader(onOpenSettings, onRefresh)
    else ClassicAppHeader(onOpenSettings, onRefresh)
}

@Composable
private fun ClassicAppHeader(onOpenSettings: () -> Unit, onRefresh: (() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PulsarStar(Modifier.size(25.dp))
        Spacer(Modifier.width(9.dp))
        Text("PULSAR", letterSpacing = 2.5.sp, color = scheme.onBackground, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(5.dp))
        Text("RM", letterSpacing = 2.sp, color = scheme.primary, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.weight(1f))
        if (onRefresh != null) {
            IconButton(onClick = onRefresh) {
                Icon(PulsarIcons.Refresh, contentDescription = tr("Actualizar biblioteca"), tint = scheme.onSurfaceVariant)
            }
        }
        IconButton(onClick = onOpenSettings) {
            Icon(PulsarIcons.Settings, contentDescription = tr("Ajustes"), tint = scheme.onBackground)
        }
    }
}

@Composable
fun HomeScreen(
    vm: PlayerViewModel,
    hasPermission: Boolean,
    padding: PaddingValues,
    onRequestPermission: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenCollection: (String, String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var selectedMoodId by rememberSaveable { mutableStateOf<String?>(null) }

    val recentAdded = remember(vm.tracks) { vm.autoPlaylistTracks("added") }
    val recentlyPlayed = remember(vm.tracks, vm.recentlyPlayedIds) { vm.autoPlaylistTracks("recent") }
    val mostPlayed = remember(vm.tracks, vm.playCounts) { vm.autoPlaylistTracks("most") }
    val favorites = remember(vm.tracks, vm.favoriteIds) { vm.autoPlaylistTracks("liked") }
    val albums = vm.albumGroups
    val artists = vm.artistGroups
    val selectedMood = localMoods.firstOrNull { it.id == selectedMoodId }
    val moodContent = if (selectedMood != null) rememberCollectionContent(vm, collectionRoute(KIND_MOOD, selectedMood.id)) else null
    val moodTracks = moodContent?.tracks.orEmpty()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = HOME_MARGIN,
            end = HOME_MARGIN,
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 28.dp
        )
    ) {
        item { AppHeader(onOpenSettings, onRefresh = vm::loadLibrary) }

        if (!hasPermission && !vm.foldersOnly && vm.tracks.isEmpty()) {
            item {
                Spacer(Modifier.height(24.dp))
                PermissionCard(onRequestPermission, onOpenSystemSettings)
            }
        } else if (vm.tracks.isEmpty()) {
            item {
                Spacer(Modifier.height(24.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = scheme.surface),
                    shape = RoundedCornerShape(25.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Icon(PulsarIcons.MusicNote, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(36.dp))
                        Text(if (vm.libraryLoading) tr("Buscando tu música…") else tr("Tu música. Tu universo."),
                            fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, color = scheme.onBackground)
                        Text(tr("Tu biblioteca local aparecerá aquí. No necesitas una cuenta ni conexión a internet."),
                            color = scheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
                        vm.libraryProblem?.let { Text(it, color = scheme.primary, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall) }
                        if (vm.ignoredTrackCount > 0) {
                            Button(onClick = vm::restoreIgnoredTracks) { Text(tr("Restaurar canciones quitadas")) }
                        }
                        Button(onClick = vm::loadLibrary,
                            colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)) {
                            Text(tr("Actualizar biblioteca"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            item {
                Spacer(Modifier.height(17.dp))
                Text(tr("Tu música.\nTu universo."), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold,
                    color = scheme.onBackground, lineHeight = 38.sp)
                Spacer(Modifier.height(5.dp))
                Text(tr("{0} canciones en tu biblioteca", vm.tracks.size), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(23.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        SectionTitle(tr("Selecciones para ti"))
                        Text(tr("Selecciones de tu música local"), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    Text("PULSAR", color = scheme.primary, fontSize = 10.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                RecommendationsRow(vm, onOpenCollection)
                TextButton(onClick = { vm.playShuffled(vm.tracks) }) {
                    Icon(PulsarIcons.Shuffle, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Toda tu música en aleatorio"))
                }
            }

            item {
                Spacer(Modifier.height(25.dp))
                PlaylistsSection(vm, onOpenCollection)
                Spacer(Modifier.height(25.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(tr("Playlists automáticas"))
                    Spacer(Modifier.weight(1f))
                    Text(tr("EN TU DISPOSITIVO"), color = scheme.onSurfaceVariant, fontSize = 9.sp, letterSpacing = 1.sp)
                }
                Text(tr("Se actualizan mientras escuchas y organizas tu música."),
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(11.dp))
                val playlistWidth = adaptiveCardWidth(0.48f, 170.dp, 230.dp)
                LazyRow(Modifier.fullBleed(HOME_MARGIN), contentPadding = PaddingValues(horizontal = HOME_MARGIN), horizontalArrangement = Arrangement.spacedBy(15.dp)) {
                    items(autoPlaylists, key = { "auto-" + it.id }) { info ->
                        val count = when (info.id) {
                            "recent" -> recentlyPlayed.size
                            "most" -> mostPlayed.size
                            "liked" -> favorites.size
                            else -> recentAdded.size
                        }
                        PlaylistCard(info.art, info.title, info.tagline, count, playlistWidth) {
                            onOpenCollection(KIND_PLAYLIST, info.id)
                        }
                    }
                }
            }

            if (albums.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(30.dp))
                    SectionTitle(tr("Álbumes"))
                    Text(tr("Toca un álbum para ver sus canciones."), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(12.dp))
                    val albumWidth = adaptiveCardWidth(0.47f, 164.dp, 242.dp)
                    LazyRow(Modifier.fullBleed(HOME_MARGIN), contentPadding = PaddingValues(horizontal = HOME_MARGIN), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        items(albums.take(24), key = { it.key }) { album ->
                            AlbumCard(album, albumWidth) { onOpenCollection(KIND_ALBUM, album.key) }
                        }
                    }
                }
            }

            if (artists.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(30.dp))
                    SectionTitle(tr("Artistas"))
                    Text(tr("Su música disponible en tu dispositivo."), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(12.dp))
                    val artistSize = adaptiveCardWidth(0.36f, 128.dp, 180.dp)
                    LazyRow(Modifier.fullBleed(HOME_MARGIN), contentPadding = PaddingValues(horizontal = HOME_MARGIN), horizontalArrangement = Arrangement.spacedBy(17.dp)) {
                        items(artists.take(30), key = { it.key }) { artist ->
                            ArtistCard(artist, artistSize) { onOpenCollection(KIND_ARTIST, artist.key) }
                        }
                    }
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(tr("Find Your Mood"))
                    Spacer(Modifier.weight(1f))
                    if (selectedMoodId != null) {
                        Text(tr("Limpiar"), color = scheme.primary, style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.clickable { selectedMoodId = null })
                    }
                }
                Text(tr("Colecciones creadas con tempo, energía e intensidad analizados localmente."),
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                AnalysisStatusRow(vm)
                Spacer(Modifier.height(11.dp))
                LazyRow(Modifier.fullBleed(HOME_MARGIN), contentPadding = PaddingValues(horizontal = HOME_MARGIN), horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                    items(localMoods, key = { it.id }) { mood ->
                        MoodTile(mood = mood, modifier = Modifier.width(adaptiveCardWidth(0.42f, 150.dp, 190.dp)),
                            selected = selectedMoodId == mood.id,
                            onClick = { selectedMoodId = if (selectedMoodId == mood.id) null else mood.id })
                    }
                }
            }

            if (selectedMood != null && moodContent != null) {
                item {
                    Spacer(Modifier.height(18.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            SectionTitle(selectedMood.title)
                            Text(moodTracks.size.toString() + tr(" coincidencias por análisis local"),
                                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { onOpenCollection(KIND_MOOD, selectedMood.id) }) { Text(tr("Abrir colección")) }
                        IconButton(onClick = { vm.playCollection(moodTracks, shuffle = true) }, enabled = moodTracks.isNotEmpty()) {
                            Icon(PulsarIcons.Shuffle, contentDescription = tr("Mezclar mood"), tint = scheme.primary)
                        }
                    }
                    if (!moodContent.description.isNullOrBlank()) {
                        Text(moodContent.description.orEmpty(), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
                items(moodTracks.take(12), key = { "mood-" + it.id }) { track ->
                    TrackRow(track = track, isCurrent = vm.currentTrack?.id == track.id, isPlaying = vm.isPlaying,
                        isFavorite = vm.isFavorite(track.id), onToggleFavorite = { vm.toggleFavorite(track.id) },
                        onClick = { vm.play(track, moodTracks) }, onPlayNext = { vm.playNext(track) },
                        onAddToQueue = { vm.addToQueue(track) },
                        onOpenArtist = { onOpenCollection(KIND_ARTIST, MusicGroups.artistKey(it)) })
                }
            }

            item {
                Spacer(Modifier.height(25.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(tr("Recientes"))
                    Spacer(Modifier.weight(1f))
                    Text(tr("Ver biblioteca"), color = scheme.primary, style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.clickable(onClick = onOpenLibrary))
                }
                Spacer(Modifier.height(8.dp))
            }
            items(recentAdded.take(8), key = { "recent-${it.id}" }) { track ->
                TrackRow(track = track, isCurrent = vm.currentTrack?.id == track.id, isPlaying = vm.isPlaying,
                    isFavorite = vm.isFavorite(track.id), onToggleFavorite = { vm.toggleFavorite(track.id) },
                    onClick = { vm.play(track, recentAdded) }, onPlayNext = { vm.playNext(track) },
                    onAddToQueue = { vm.addToQueue(track) },
                    onOpenArtist = { onOpenCollection(KIND_ARTIST, MusicGroups.artistKey(it)) })
            }
            item {
                Spacer(Modifier.height(24.dp))
                Button(onClick = { vm.playShuffled(vm.tracks) },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)) {
                    Icon(PulsarIcons.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Mezclar toda mi música"))
                }
            }
        }
    }
}

@Composable
private fun AnalysisStatusRow(vm: PlayerViewModel) {
    val scheme = MaterialTheme.colorScheme
    val total = vm.tracks.size
    val done = vm.analysisAnalyzed.coerceAtMost(total)
    Row(Modifier.fillMaxWidth().padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            when {
                vm.analysisRunning -> tr("Analizando en el dispositivo: ") + done + tr(" de ") + total
                done >= total -> tr("Música analizada: ") + total + tr(" canciones")
                else -> done.toString() + tr(" de ") + total + tr(" canciones analizadas") +
                    (if (vm.analysisFailedCount > 0) " · " + vm.analysisFailedCount + tr(" sin poder analizar") else "") +
                    (vm.analysisNote?.let { " · $it" } ?: "")
            },
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.weight(1f)
        )
        if (vm.analysisRunning) TextButton(onClick = vm::stopAnalysis) { Text(tr("Pausar")) }
        else if (done < total) TextButton(onClick = vm::startAnalysis) { Text(tr("Analizar")) }
    }
}

