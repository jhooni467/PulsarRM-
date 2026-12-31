package com.pulsarrm.nativeplayer.ui

import kotlinx.coroutines.flow.collectLatest
import com.pulsarrm.nativeplayer.ArtworkLoader
import com.pulsarrm.nativeplayer.ArtSize
import com.pulsarrm.nativeplayer.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pulsarrm.nativeplayer.MusicTrack
import com.pulsarrm.nativeplayer.PlayerViewModel

@Composable
fun LibraryScreen(
    vm: PlayerViewModel,
    hasPermission: Boolean,
    padding: PaddingValues,
    onRequestPermission: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenArtist: (String) -> Unit = {},
    focusSearch: Boolean = false,
    onSearchHandled: () -> Unit = {}
) {
    val scheme = MaterialTheme.colorScheme
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(focusSearch) {
        if (focusSearch) {
            if (hasPermission) {
                searchFocusRequester.requestFocus()
                keyboardController?.show()
            }
            onSearchHandled()
        }
    }
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableIntStateOf(0) } // 0 título • 1 artista • 2 añadidas
    var libraryFilter by rememberSaveable { mutableIntStateOf(0) } // todas • favoritas • escuchadas • más escuchadas
    var showOptions by rememberSaveable { mutableStateOf(false) }

    val shown = remember(vm.tracks, query, sort, libraryFilter, vm.favoriteIds, vm.recentlyPlayedIds, vm.playCounts) {
        val q = query.trim()
        val searched = if (q.isEmpty()) vm.tracks else vm.tracks.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.artist.contains(q, ignoreCase = true) ||
                it.album.contains(q, ignoreCase = true)
        }
        when (libraryFilter) {
            1 -> {
                val favorites = searched.filter { vm.isFavorite(it.id) }
                when (sort) {
                    1 -> favorites.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
                    2 -> favorites.sortedByDescending { it.dateAdded }
                    else -> favorites.sortedBy { it.title.lowercase() }
                }
            }
            2 -> vm.recentlyPlayedIds.mapNotNull { id -> searched.firstOrNull { it.id == id } }
            3 -> searched.filter { (vm.playCounts[it.id] ?: 0) > 0 }
                .sortedWith(compareByDescending<MusicTrack> { vm.playCounts[it.id] ?: 0 }.thenBy { it.title.lowercase() })
            else -> when (sort) {
                1 -> searched.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
                2 -> searched.sortedByDescending { it.dateAdded }
                else -> searched.sortedBy { it.title.lowercase() }
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(
                top = padding.calculateTopPadding() + 12.dp,
                bottom = padding.calculateBottomPadding()
            )
            .padding(horizontal = 20.dp)
    ) {
        // Sin cabecera: la biblioteca empieza directamente con su contenido (Inicio conserva la suya).
        if (!hasPermission && !vm.foldersOnly && vm.tracks.isEmpty() && vm.authorizedFolders.isEmpty()) {
            PermissionCard(onRequestPermission, onOpenSystemSettings)
            return@Column
        }
        if (!hasPermission && !vm.foldersOnly) {
            Text(
                tr("Sin permiso de biblioteca del sistema. Se muestran las carpetas y archivos que autorizaste manualmente."),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        TextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text(tr("Buscar canciones o artistas…")) },
            leadingIcon = { Icon(PulsarIcons.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(PulsarIcons.Close, contentDescription = tr("Borrar búsqueda"))
                    }
                }
            },
            shape = RoundedCornerShape(18.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = scheme.surface,
                unfocusedContainerColor = scheme.surface,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent
            ),
            modifier = Modifier.fillMaxWidth().focusRequester(searchFocusRequester)
        )
        Spacer(Modifier.height(18.dp))

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SectionTitle(tr("Tu biblioteca"))
                Text(
                    tr("{0} canciones • {1}", shown.size, when (libraryFilter) { 1 -> tr("Favoritas"); 2 -> tr("Escuchadas"); 3 -> tr("Más escuchadas"); else -> tr("Todas") }),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
            // Un solo botón reemplaza las dos filas de chips: abre la ventana de filtros y orden.
            IconButton(onClick = { showOptions = true }) {
                val customized = libraryFilter != 0 || sort != 0
                BadgedBox(badge = { if (customized) Badge() }) {
                    Icon(PulsarIcons.Tune, contentDescription = tr("Filtros y orden"), tint = scheme.primary)
                }
            }
            IconButton(onClick = { vm.playShuffled(shown) }, enabled = shown.isNotEmpty()) {
                Icon(PulsarIcons.Shuffle, contentDescription = tr("Reproducir aleatorio"), tint = scheme.primary)
            }
        }
        Spacer(Modifier.height(10.dp))

        if (shown.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    if (query.isNotBlank()) tr("Sin resultados para «{0}»", query.trim())
                    else if (vm.libraryLoading) tr("Buscando tu música…")
                    else when (libraryFilter) {
                        1 -> tr("Todavía no tienes canciones favoritas.")
                        2 -> tr("Aún no has escuchado canciones.")
                        3 -> tr("Todavía no hay estadísticas de reproducción.")
                        else -> tr("Todavía no hay canciones para mostrar.")
                    },
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            val listState = androidx.compose.foundation.lazy.rememberLazyListState()
            val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
            // Prepara las carátulas de las filas que vienen a continuación; se cancela al seguir desplazando.
            androidx.compose.runtime.LaunchedEffect(shown, listState) {
                androidx.compose.runtime.snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
                    .collectLatest { last ->
                        kotlinx.coroutines.delay(80)
                        shown.drop(last + 1).take(10).forEach { ArtworkLoader.load(appContext, it, ArtSize.SMALL) }
                    }
            }
            LazyColumn(
                Modifier.weight(1f),
                state = listState,
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(shown, key = { it.id }, contentType = { "cancion" }) { track ->
                    TrackRow(
                        track = track,
                        isCurrent = vm.currentTrack?.id == track.id,
                        isPlaying = vm.isPlaying,
                        isFavorite = vm.isFavorite(track.id),
                        onToggleFavorite = { vm.toggleFavorite(track.id) },
                        onClick = { vm.play(track, shown) },
                        onPlayNext = { vm.playNext(track) },
                        onAddToQueue = { vm.addToQueue(track) },
                        onRemoveFromLibrary = { vm.ignoreTrack(track) },
                        onOpenArtist = onOpenArtist
                    )
                }
            }
        }
    }

    if (showOptions) {
        LibraryOptionsPopup(
            filter = libraryFilter,
            sort = sort,
            onFilterChange = { libraryFilter = it },
            onSortChange = { sort = it },
            onDismissed = { showOptions = false }
        )
    }
}
