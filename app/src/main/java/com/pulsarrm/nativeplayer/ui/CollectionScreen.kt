package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulsarrm.nativeplayer.AlbumGroup
import com.pulsarrm.nativeplayer.ArtSize
import com.pulsarrm.nativeplayer.MoodEngine
import com.pulsarrm.nativeplayer.MusicTrack
import com.pulsarrm.nativeplayer.PlayerViewModel
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Surface
import androidx.compose.ui.unit.sp
import com.pulsarrm.nativeplayer.MusicGroups
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.ui.graphics.Brush

data class CollectionContent(
    val kind: String,
    val key: String,
    val title: String,
    val subtitle: String,
    val description: String?,
    val tracks: List<MusicTrack>,
    val albums: List<AlbumGroup> = emptyList(),
    val art: CoverArt? = null,
    val showAnalysis: Boolean = false
)

const val KIND_ALBUM = "album"
const val KIND_ARTIST = "artist"
const val KIND_PLAYLIST = "playlist"
const val KIND_MOOD = "mood"

data class AutoPlaylistInfo(val id: String, val title: String, val tagline: String, val description: String, val art: CoverArt)

val autoPlaylists get() = listOf(
    AutoPlaylistInfo("recent", tr("Reproducidas"), tr("Tu escucha reciente"), tr("Tus canciones escuchadas más recientemente."), CoverArt.RECENT),
    AutoPlaylistInfo("most", tr("Más escuchadas"), tr("Tus canciones frecuentes"), tr("Ordenadas por tus reproducciones locales."), CoverArt.MOST),
    AutoPlaylistInfo("liked", tr("Me gusta"), tr("Canciones guardadas"), tr("Las canciones que marcaste como favoritas."), CoverArt.LIKED),
    AutoPlaylistInfo("added", tr("Añadidas"), tr("Lo último en tu biblioteca"), tr("Tu música añadida más recientemente."), CoverArt.ADDED)
)

fun moodArt(moodId: String): CoverArt = when (moodId) {
    "energy" -> CoverArt.ENERGY
    "relax" -> CoverArt.RELAX
    "blue" -> CoverArt.BLUE
    "focus" -> CoverArt.FOCUS
    else -> CoverArt.NIGHT
}

fun collectionRoute(kind: String, key: String): String = kind + "::" + key

@Composable
fun rememberCollectionContent(vm: PlayerViewModel, route: String): CollectionContent? =
    remember(route, vm.albumGroups, vm.artistGroups, vm.tracks, vm.recentlyPlayedIds, vm.playCounts, vm.favoriteIds, vm.analysisRevision) {
        val kind = route.substringBefore("::")
        val key = route.substringAfter("::", "")
        when (kind) {
            KIND_ALBUM -> vm.albumGroup(key)?.let { album ->
                CollectionContent(KIND_ALBUM, key, album.title, album.artist,
                    songsLabel(album.tracks.size) + " · " + totalDurationLabel(album.durationMs), album.tracks)
            }
            KIND_ARTIST -> vm.artistGroup(key)?.let { artist ->
                CollectionContent(KIND_ARTIST, key, artist.name,
                    songsLabel(artist.tracks.size) + " · " + artist.albums.size + if (artist.albums.size == 1) tr(" álbum") else tr(" álbumes"),
                    tr("Solo se muestra la música local de este artista. ") + totalDurationLabel(artist.durationMs) + tr(" en total."),
                    artist.tracks, artist.albums)
            }
            KIND_PLAYLIST -> autoPlaylists.firstOrNull { it.id == key }?.let { playlist ->
                val list = vm.autoPlaylistTracks(playlist.id)
                CollectionContent(KIND_PLAYLIST, key, playlist.title, playlist.tagline,
                    if (list.isEmpty()) tr("Todavía no hay canciones en esta colección.") else playlist.description,
                    list, art = playlist.art)
            }
            KIND_MOOD -> localMoods.firstOrNull { it.id == key }?.let { mood ->
                val result = MoodEngine.find(mood.id, mood.keywords, vm.tracks, vm.analysisSnapshot())
                val description = when {
                    result.analyzedCount == 0 -> tr("Aún no se ha analizado tu música. Inicia el análisis local en Ajustes > Biblioteca musical.")
                    !result.enough -> tr("Solo ") + result.matches.size + tr(" de ") + result.analyzedCount +
                        tr(" canciones analizadas cumplen este mood. Analizar más música puede ampliar la colección.")
                    else -> mood.subtitle + tr(". Seleccionadas por tempo e intensidad estimados a partir de tu música local.")
                }
                CollectionContent(KIND_MOOD, key, mood.title, mood.subtitle, description,
                    result.matches.map { it.track }, art = moodArt(mood.id), showAnalysis = true)
            }
            else -> null
        }
    }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CollectionScreen(
    vm: PlayerViewModel,
    content: CollectionContent,
    padding: PaddingValues,
    onBack: () -> Unit,
    onOpenCollection: (String, String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var selected by remember(content.kind, content.key) { mutableStateOf(setOf<Long>()) }
    val selectionMode = selected.isNotEmpty()
    BackHandler(enabled = selectionMode && !LocalBaseCovered.current) { selected = emptySet() }
    val coverTrack = content.tracks.firstOrNull()
    val immersive = content.kind == KIND_ARTIST || content.kind == KIND_ALBUM
    val albumStyle = if (content.kind == KIND_ALBUM) rememberAlbumStyle(coverTrack) else null
    val ink = albumStyle?.ink ?: scheme.onBackground
    val subInk = albumStyle?.subInk ?: scheme.onSurfaceVariant
    val accentInk = albumStyle?.let { if (it.vivid) it.ink else it.accent } ?: scheme.primary
    val rowPad = if (immersive) 20.dp else 0.dp
    var menuFor by remember(content.kind, content.key) { mutableStateOf<String?>(null) }
    // Canciones destacadas: solo con datos reales (reproducciones o Me gusta); si no hay, la sección no se muestra.
    val featured = remember(content.kind, content.tracks, vm.playCounts, vm.favoriteIds) {
        if (content.kind != KIND_ARTIST) emptyList() else content.tracks
            .filter { (vm.playCounts[it.id] ?: 0) > 0 || it.id in vm.favoriteIds }
            .sortedWith(compareByDescending<MusicTrack> { vm.playCounts[it.id] ?: 0 }.thenByDescending { it.id in vm.favoriteIds })
            .take(5)
    }

    val trackLine: @Composable (Int, MusicTrack, List<MusicTrack>, String) -> Unit = { index, track, list, menuKey ->
        val chosen = track.id in selected
        val isCurrent = vm.currentTrack?.id == track.id
        val menuId = menuKey + "-" + track.id
        Row(
            Modifier.fillMaxWidth().padding(horizontal = rowPad).clip(RoundedCornerShape(14.dp))
                .background(if (chosen) accentInk.copy(alpha = 0.16f) else Color.Transparent)
                .combinedClickable(
                    onClick = {
                        if (selectionMode) selected = if (chosen) selected - track.id else selected + track.id
                        else vm.play(track, list)
                    },
                    onLongClick = { selected = if (chosen) selected - track.id else selected + track.id }
                ).padding(start = 7.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
                when {
                    selectionMode -> Icon(
                        if (chosen) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (chosen) tr("Seleccionada") else tr("No seleccionada"),
                        tint = if (chosen) accentInk else subInk, modifier = Modifier.size(22.dp)
                    )
                    isCurrent -> NowPlayingIndicator(vm.isPlaying, color = accentInk)
                    else -> Text((index + 1).toString(), color = subInk, style = MaterialTheme.typography.labelLarge)
                }
            }
            if (content.kind != KIND_ALBUM) {
                Spacer(Modifier.width(8.dp))
                Cover(track, Modifier.size(50.dp), 9.dp, ArtSize.SMALL)
            }
            Column(Modifier.weight(1f).padding(start = 11.dp)) {
                Text(
                    track.title,
                    color = if (isCurrent) accentInk else ink,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                when {
                    content.kind == KIND_ARTIST ->
                        Text(track.album, color = subInk, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    content.kind == KIND_ALBUM && !track.artist.equals(content.subtitle, ignoreCase = true) ->
                        ArtistNames(
                            track.artist, color = subInk, linkColor = ink,
                            onOpenArtist = if (selectionMode) null else { name -> onOpenCollection(KIND_ARTIST, MusicGroups.artistKey(name)) }
                        )
                    content.kind == KIND_ALBUM -> Unit
                    else -> ArtistNames(
                        track.artist,
                        onOpenArtist = if (selectionMode) null else { name -> onOpenCollection(KIND_ARTIST, MusicGroups.artistKey(name)) }
                    )
                }
            }
            if (vm.isFavorite(track.id)) {
                Icon(Icons.Rounded.Favorite, contentDescription = tr("Me gusta"), tint = accentInk,
                    modifier = Modifier.padding(horizontal = 4.dp).size(15.dp))
            }
            Text(formatDuration(track.duration), color = subInk, style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(start = 6.dp))
            Box {
                IconButton(onClick = { menuFor = menuId }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = tr("Más opciones"), tint = subInk, modifier = Modifier.size(20.dp))
                }
                PulsarMenu(expanded = menuFor == menuId, onDismissRequest = { menuFor = null }) {
                    PulsarMenuItem(tr("Reproducir a continuación"), Icons.AutoMirrored.Rounded.PlaylistPlay, { menuFor = null; vm.playNext(track) })
                    PulsarMenuItem(tr("Añadir a la cola"), Icons.AutoMirrored.Rounded.QueueMusic, { menuFor = null; vm.addToQueue(track) })
                    PulsarMenuItem(
                        if (vm.isFavorite(track.id)) tr("Quitar de Me gusta") else tr("Añadir a Me gusta"),
                        if (vm.isFavorite(track.id)) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        { menuFor = null; vm.toggleFavorite(track.id) },
                        selected = vm.isFavorite(track.id)
                    )
                    val primaryArtist = MusicGroups.splitArtists(track.artist).firstOrNull()
                    if (!primaryArtist.isNullOrBlank() && track.artist != MusicGroups.UNKNOWN_ARTIST &&
                        MusicGroups.artistKey(primaryArtist) != content.key
                    ) {
                        PulsarMenuItem(tr("Ir al artista"), Icons.Rounded.Person, {
                            menuFor = null
                            onOpenCollection(KIND_ARTIST, MusicGroups.artistKey(primaryArtist))
                        })
                    }
                }
            }
        }
    }

    val pageModifier = if (albumStyle != null) {
        Modifier.background(Brush.verticalGradient(listOf(albumStyle.top, albumStyle.bottom)))
    } else Modifier.background(scheme.background)

    Box(Modifier.fillMaxSize().then(pageModifier)) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = if (immersive) 0.dp else 20.dp, end = if (immersive) 0.dp else 20.dp,
                top = if (immersive) 0.dp else padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + if (selectionMode) 104.dp else 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (immersive) 2.dp else 7.dp)
        ) {
            if (immersive) {
                item(key = "profile-hero") {
                    if (content.kind == KIND_ARTIST) {
                        ArtistHero(vm, content, padding.calculateTopPadding()) { onBack() }
                    } else if (albumStyle != null) {
                        AlbumHero(vm, content, albumStyle, padding.calculateTopPadding(), { onBack() }) { name ->
                            onOpenCollection(KIND_ARTIST, MusicGroups.artistKey(name))
                        }
                    }
                }
            } else {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { if (selectionMode) selected = emptySet() else onBack() }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Volver"), tint = scheme.onBackground)
                        }
                        Text(
                            if (selectionMode) (if (selected.size == 1) tr("1 seleccionada") else selected.size.toString() + tr(" seleccionadas"))
                            else content.kind.replaceFirstChar { it.uppercase() },
                            color = if (selectionMode) scheme.onBackground else scheme.onSurfaceVariant,
                            fontWeight = if (selectionMode) FontWeight.SemiBold else FontWeight.Normal,
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(Modifier.weight(1f))
                        if (selectionMode) {
                            val allSelected = selected.size == content.tracks.size
                            TextButton(onClick = {
                                selected = if (allSelected) emptySet() else content.tracks.map { it.id }.toSet()
                            }) { Text(if (allSelected) tr("Ninguna") else tr("Todas")) }
                            TextButton(onClick = { selected = emptySet() }) { Text(tr("Cancelar")) }
                        }
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (content.art != null) {
                            AnimatedCover(content.art, Modifier.size(236.dp), 24.dp)
                        } else if (coverTrack != null) {
                            Cover(coverTrack, Modifier.size(236.dp), 24.dp, ArtSize.LARGE)
                        } else {
                            Box(Modifier.size(236.dp).clip(RoundedCornerShape(24.dp)).background(scheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                                PulsarStar(Modifier.size(64.dp), scheme.primary.copy(alpha = 0.6f))
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        Text(content.title, color = scheme.onBackground, style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(content.subtitle, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        if (!content.description.isNullOrBlank()) {
                            Text(content.description, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 7.dp))
                        }
                        Spacer(Modifier.height(17.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { vm.playCollection(content.tracks) }, enabled = content.tracks.isNotEmpty(),
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(5.dp)); Text(tr("Reproducir"))
                            }
                            Button(onClick = { vm.playCollection(content.tracks, shuffle = true) }, enabled = content.tracks.isNotEmpty(),
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = scheme.surfaceContainerHigh, contentColor = scheme.onSurface)) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = null)
                                Spacer(Modifier.width(5.dp)); Text(tr("Aleatorio"))
                            }
                        }
                    }
                }
            }

            if (content.kind == KIND_ARTIST) {
                if (featured.isNotEmpty()) {
                    item { Box(Modifier.padding(horizontal = rowPad)) { SectionTitle(tr("Canciones destacadas")) } }
                    itemsIndexed(featured, key = { _, track -> "featured-" + track.id }) { index, track ->
                        trackLine(index, track, featured, "top")
                    }
                }
                if (content.albums.isNotEmpty()) {
                    item {
                        Column {
                            Spacer(Modifier.height(14.dp))
                            Box(Modifier.padding(horizontal = rowPad)) { SectionTitle(tr("Álbumes")) }
                            Spacer(Modifier.height(10.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(content.albums, key = { "artist-album-" + it.key }) { album ->
                                    AlbumCard(album, 148.dp) { onOpenCollection(KIND_ALBUM, album.key) }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(14.dp)); Box(Modifier.padding(horizontal = rowPad)) { SectionTitle(tr("Todas las canciones")) } }
            }
            if (content.tracks.isEmpty()) {
                item {
                    Text(if (content.kind == KIND_MOOD) tr("Todavía no hay suficientes análisis para construir esta colección.")
                        else tr("Esta colección no tiene canciones disponibles."),
                        color = subInk, modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 20.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            } else {
                itemsIndexed(content.tracks, key = { _, track -> "collection-track-" + track.id }) { index, track ->
                    trackLine(index, track, content.tracks, "all")
                }
            }
        }

        // En perfiles inmersivos no hay fila superior fija: la selección muestra su propia barra.
        AnimatedVisibility(
            visible = selectionMode && immersive,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn(tween(160)) + slideInVertically(tween(200)) { -it },
            exit = fadeOut(tween(120)) + slideOutVertically(tween(140)) { -it }
        ) {
            Surface(
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = padding.calculateTopPadding() + 8.dp).fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = scheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 12.dp
            ) {
                Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (selected.size == 1) tr("1 seleccionada") else selected.size.toString() + tr(" seleccionadas"),
                        color = scheme.onSurface, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)
                    )
                    val allSelected = selected.size == content.tracks.size
                    TextButton(onClick = {
                        selected = if (allSelected) emptySet() else content.tracks.map { it.id }.toSet()
                    }) { Text(if (allSelected) tr("Ninguna") else tr("Todas")) }
                    TextButton(onClick = { selected = emptySet() }) { Text(tr("Cancelar")) }
                }
            }
        }
        AnimatedVisibility(
            visible = selectionMode,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(160)) + slideInVertically(tween(200)) { it / 2 },
            exit = fadeOut(tween(120)) + slideOutVertically(tween(140)) { it / 2 }
        ) {
            val chosenTracks = content.tracks.filter { it.id in selected }
            // La barra se coloca sobre el mini reproductor y la navegación inferior (padding del Scaffold).
            Surface(
                modifier = Modifier
                    .padding(start = 14.dp, end = 14.dp, bottom = padding.calculateBottomPadding() + 8.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                color = scheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 16.dp,
                border = BorderStroke(1.dp, scheme.outline.copy(alpha = 0.25f))
            ) {
                Row(
                    Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SelectionAction(tr("Reproducir"), Icons.Rounded.PlayArrow, Modifier.weight(1f)) {
                        vm.playCollection(chosenTracks); selected = emptySet()
                    }
                    SelectionAction(tr("Siguiente"), Icons.AutoMirrored.Rounded.PlaylistPlay, Modifier.weight(1f)) {
                        chosenTracks.asReversed().forEach(vm::playNext); selected = emptySet()
                    }
                    SelectionAction(tr("Cola"), Icons.AutoMirrored.Rounded.QueueMusic, Modifier.weight(1f)) {
                        chosenTracks.forEach(vm::addToQueue); selected = emptySet()
                    }
                    val allFavorite = chosenTracks.isNotEmpty() && chosenTracks.all { vm.isFavorite(it.id) }
                    SelectionAction(
                        if (allFavorite) tr("Quitar") else tr("Me gusta"),
                        if (allFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        Modifier.weight(1f)
                    ) {
                        chosenTracks.forEach { if (vm.isFavorite(it.id) == allFavorite) vm.toggleFavorite(it.id) }
                        selected = emptySet()
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(3.dp))
        Text(label, color = scheme.onSurface, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}
