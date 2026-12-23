package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.RemoveCircle
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.pulsarrm.nativeplayer.MusicTrack
import com.pulsarrm.nativeplayer.PlayerViewModel
import com.pulsarrm.nativeplayer.PlaylistStore
import com.pulsarrm.nativeplayer.Playlists
import com.pulsarrm.nativeplayer.UserPlaylist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Portada propia o, si no hay (o el archivo falta), un degradado del tema con un icono. */
@Composable
fun PlaylistCover(cover: String?, modifier: Modifier, corner: Dp = 20.dp) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val bitmap by produceState<Bitmap?>(null, cover) {
        value = cover?.let { withContext(Dispatchers.IO) { BitmapFactory.decodeFile(PlaylistStore.coverFile(context, it).path) } }
    }
    Box(
        modifier.clip(RoundedCornerShape(corner))
            .background(Brush.linearGradient(listOf(scheme.primary.copy(alpha = 0.75f), scheme.surface))),
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        if (image != null) Image(image.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(Icons.Rounded.QueueMusic, null, Modifier.size(34.dp), tint = scheme.onBackground)
    }
}

/** Fila «Tus listas» con la tarjeta para crear una nueva. */
@Composable
fun PlaylistsSection(vm: PlayerViewModel) {
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(tr("Tus listas"))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            item(key = "new") {
                Column(Modifier.width(128.dp).clip(RoundedCornerShape(20.dp)).clickable { creating = true }) {
                    Box(
                        Modifier.size(128.dp).clip(RoundedCornerShape(20.dp)).background(scheme.surface),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Rounded.Add, null, Modifier.size(40.dp), tint = scheme.primary) }
                    Text(tr("Nueva lista"), color = scheme.onBackground, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(4.dp))
                }
            }
            items(vm.playlists, key = { it.id }) { list ->
                Column(Modifier.width(128.dp).clip(RoundedCornerShape(20.dp)).clickable { openId = list.id }) {
                    PlaylistCover(list.cover, Modifier.size(128.dp))
                    Text(list.name, color = scheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
                    Text(songCount(vm.playlistTracks(list.id).size), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
        }
    }
    if (creating) NameDialog(tr("Nueva lista"), "", onDismiss = { creating = false }) { name ->
        creating = false
        openId = vm.createPlaylist(name)
    }
    openId?.let { id -> PlaylistDialog(vm, id) { openId = null } }
}

fun songCount(count: Int): String = if (count == 1) tr("1 canción") else tr("{0} canciones", count)

@Composable
private fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it.take(60) }, label = { Text(tr("Nombre de la lista")) }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onDone(name) }, enabled = name.isNotBlank()) { Text(tr("Guardar")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancelar")) } }
    )
}

@Composable
private fun FullScreen(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)) {
        Box(Modifier.fillMaxSize().themedBackground()) { content() }
    }
}

@Composable
fun PlaylistDialog(vm: PlayerViewModel, id: String, onClose: () -> Unit) {
    val list = vm.playlists.firstOrNull { it.id == id } ?: return
    val tracks = vm.playlistTracks(id)
    val scheme = MaterialTheme.colorScheme
    var panel by rememberSaveable { mutableStateOf(false) }
    var organizing by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var coverSource by remember { mutableStateOf<Bitmap?>(null) }
    var coverError by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            coverSource = withContext(Dispatchers.IO) { PlaylistStore.decode(context, uri) }
            coverError = coverSource == null
        }
    }

    FullScreen(onClose) {
        val state = rememberLazyListState()
        var draggingId by remember { mutableStateOf<Long?>(null) }
        var drag by remember { mutableFloatStateOf(0f) }
        val rowHeight = with(LocalDensity.current) { 66.dp.toPx() }
        val current by rememberUpdatedState(tracks)

        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.ArrowBack, tr("Volver")) }
                Text(list.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (organizing) TextButton(onClick = { organizing = false }) { Text(tr("Listo")) }
                else IconButton(onClick = { panel = true }) { Icon(Icons.Rounded.Tune, tr("Editar y organizar la lista")) }
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f), state = state) {
                if (!organizing) item(key = "header") {
                    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PlaylistCover(list.cover, Modifier.size(210.dp).shadow(18.dp, RoundedCornerShape(28.dp)), 28.dp)
                        Text(songCount(tracks.size), color = scheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(onClick = { vm.play(tracks.first(), tracks) }, enabled = tracks.isNotEmpty()) {
                                Icon(Icons.Rounded.PlayArrow, null); Text(tr("Reproducir"))
                            }
                            Button(onClick = { vm.playShuffled(tracks) }, enabled = tracks.isNotEmpty()) {
                                Icon(Icons.Rounded.Shuffle, null); Text(tr("Aleatorio"))
                            }
                        }
                        if (tracks.isEmpty()) TextButton(onClick = { adding = true }) { Text(tr("Agregar canciones")) }
                    }
                }
                items(tracks, key = { it.id }) { track ->
                    val dragged = draggingId == track.id
                    Row(
                        Modifier.fillMaxWidth().height(66.dp).zIndex(if (dragged) 1f else 0f)
                            .graphicsLayer { translationY = if (dragged) drag else 0f }
                            .background(if (dragged) scheme.surface else androidx.compose.ui.graphics.Color.Transparent)
                            .clickable(enabled = !organizing) { vm.play(track, tracks) }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Cover(track, Modifier.size(48.dp), 12.dp)
                        TrackText(track, Modifier.weight(1f))
                        if (organizing) {
                            IconButton(onClick = { vm.updatePlaylist(id) { Playlists.remove(it, track.id) } }) {
                                Icon(Icons.Rounded.RemoveCircle, tr("Quitar de la lista"), tint = scheme.primary)
                            }
                            Icon(
                                Icons.Rounded.DragHandle, tr("Arrastrar para ordenar"),
                                Modifier.size(44.dp).padding(8.dp).pointerInput(track.id) {
                                    detectDragGestures(
                                        onDragStart = { draggingId = track.id; drag = 0f },
                                        onDragEnd = { draggingId = null; drag = 0f },
                                        onDragCancel = { draggingId = null; drag = 0f }
                                    ) { change, amount ->
                                        change.consume()
                                        drag += amount.y
                                        val from = current.indexOfFirst { it.id == track.id }
                                        val step = if (drag > rowHeight / 2) 1 else if (drag < -rowHeight / 2) -1 else 0
                                        val target = current.getOrNull(from + step)
                                        if (step != 0 && from >= 0 && target != null) {
                                            vm.updatePlaylist(id) { Playlists.move(it, track.id, target.id) }
                                            drag -= step * rowHeight
                                        }
                                        // Cerca de los bordes, la lista avanza con el dedo.
                                        val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == track.id }
                                        if (item != null) {
                                            val top = item.offset + drag
                                            val move = when {
                                                top < rowHeight / 2 && amount.y < 0 -> -rowHeight / 4
                                                top > state.layoutInfo.viewportEndOffset - rowHeight * 1.5f && amount.y > 0 -> rowHeight / 4
                                                else -> 0f
                                            }
                                            if (move != 0f) scope.launch { drag += state.scrollBy(move) }
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (panel) AlertDialog(
        onDismissRequest = { panel = false },
        title = { Text(tr("Editar lista")) },
        text = {
            Column {
                @Composable
                fun option(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, action: () -> Unit) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { panel = false; action() }.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Icon(icon, null); Text(label)
                    }
                }
                option(Icons.Rounded.DragHandle, tr("Organizar y quitar canciones")) { organizing = true }
                option(Icons.Rounded.Add, tr("Agregar canciones")) { adding = true }
                option(Icons.Rounded.Edit, tr("Cambiar el nombre")) { renaming = true }
                option(Icons.Rounded.Image, tr("Cambiar la portada")) {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                if (list.cover != null) option(Icons.Rounded.RemoveCircle, tr("Usar la portada predeterminada")) { vm.setPlaylistCover(id, null) }
                option(Icons.Rounded.Delete, tr("Eliminar la lista")) { deleting = true }
            }
        },
        confirmButton = { TextButton(onClick = { panel = false }) { Text(tr("Cerrar")) } }
    )
    if (renaming) NameDialog(tr("Cambiar el nombre"), list.name, onDismiss = { renaming = false }) { name ->
        renaming = false
        vm.updatePlaylist(id) { it.copy(name = name.trim()) }
    }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text(tr("¿Eliminar la lista?")) },
        text = { Text(tr("Las canciones y sus archivos no se borran.")) },
        confirmButton = { TextButton(onClick = { deleting = false; onClose(); vm.deletePlaylist(id) }) { Text(tr("Eliminar")) } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text(tr("Cancelar")) } }
    )
    if (coverError) AlertDialog(
        onDismissRequest = { coverError = false },
        text = { Text(tr("No se pudo abrir esa imagen. Elige otra.")) },
        confirmButton = { TextButton(onClick = { coverError = false }) { Text(tr("Cerrar")) } }
    )
    coverSource?.let { source ->
        CoverEditor(source, onDismiss = { coverSource = null }) { zoom, x, y ->
            coverSource = null
            scope.launch {
                val name = withContext(Dispatchers.IO) { runCatching { PlaylistStore.saveCover(context, source, zoom, x, y) }.getOrNull() }
                if (name != null) vm.setPlaylistCover(id, name) else coverError = true
            }
        }
    }
    if (adding) AddSongs(vm, list, onDismiss = { adding = false }) { ids ->
        adding = false
        vm.updatePlaylist(id) { Playlists.add(it, ids) }
    }
}

@Composable
private fun TrackText(track: MusicTrack, modifier: Modifier) {
    Column(modifier) {
        Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onBackground)
        Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Encuadre cuadrado: pellizcar para ampliar y arrastrar para colocar; se ve igual que quedará. */
@Composable
private fun CoverEditor(source: Bitmap, onDismiss: () -> Unit, onSave: (Float, Float, Float) -> Unit) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var x by remember { mutableFloatStateOf(0f) }
    var y by remember { mutableFloatStateOf(0f) }
    var side by remember { mutableFloatStateOf(1f) }
    val image = remember(source) { source.asImageBitmap() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Encuadrar portada")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.foundation.Canvas(
                    Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)).clipToBounds()
                        .onSizeChanged { side = it.width.toFloat().coerceAtLeast(1f) }
                        .pointerInput(source) {
                            detectTransformGestures { _, pan, gesture, _ ->
                                zoom = (zoom * gesture).coerceIn(1f, 6f)
                                // La imagen siempre cubre el cuadrado.
                                val cover = side / minOf(source.width, source.height) * zoom
                                val maxX = (source.width * cover - side) / 2f / side
                                val maxY = (source.height * cover - side) / 2f / side
                                x = (x + pan.x / side).coerceIn(-maxX, maxX)
                                y = (y + pan.y / side).coerceIn(-maxY, maxY)
                            }
                        }
                ) {
                    val scale = size.width / minOf(source.width, source.height) * zoom
                    val w = source.width * scale
                    val h = source.height * scale
                    drawImage(
                        image,
                        dstOffset = androidx.compose.ui.unit.IntOffset(((size.width - w) / 2f + x * size.width).toInt(), ((size.height - h) / 2f + y * size.width).toInt()),
                        dstSize = androidx.compose.ui.unit.IntSize(w.toInt(), h.toInt())
                    )
                }
                Text(tr("Pellizca para ampliar y arrastra para colocar."), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(zoom, x, y) }) { Text(tr("Guardar")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancelar")) } }
    )
}

@Composable
private fun AddSongs(vm: PlayerViewModel, list: UserPlaylist, onDismiss: () -> Unit, onAdd: (List<Long>) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf(emptyList<Long>()) }
    val existing = remember(list.trackIds) { list.trackIds.toSet() }
    val choices = remember(vm.tracks, existing, query) {
        vm.tracks.filter { it.id !in existing && (query.isBlank() || it.title.contains(query, true) || it.artist.contains(query, true)) }
    }
    FullScreen(onDismiss) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.ArrowBack, tr("Volver")) }
                Text(tr("Agregar canciones"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { onAdd(selected) }, enabled = selected.isNotEmpty()) { Text(tr("Agregar ({0})", selected.size)) }
            }
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(tr("Buscar canciones")) }, singleLine = true)
            Spacer(Modifier.height(6.dp))
            if (choices.isEmpty()) Text(tr("No hay canciones para agregar."), color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(Modifier.weight(1f)) {
                items(choices, key = { it.id }) { track ->
                    fun toggle() {
                        selected = if (track.id in selected) selected - track.id else selected + track.id
                    }
                    Row(Modifier.fillMaxWidth().clickable { toggle() }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Cover(track, Modifier.size(44.dp), 10.dp)
                        TrackText(track, Modifier.weight(1f))
                        Checkbox(track.id in selected, { toggle() })
                    }
                }
            }
        }
    }
}
