package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.ArtistNames
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.pulsarrm.nativeplayer.AnimationPreference
import com.pulsarrm.nativeplayer.ArtSize
import com.pulsarrm.nativeplayer.BackgroundKind
import com.pulsarrm.nativeplayer.MusicGroups
import com.pulsarrm.nativeplayer.MusicTrack
import com.pulsarrm.nativeplayer.PlayerViewModel
import com.pulsarrm.nativeplayer.PlaylistBackground
import com.pulsarrm.nativeplayer.PlaylistStore
import com.pulsarrm.nativeplayer.Playlists
import com.pulsarrm.nativeplayer.UserPlaylist
import com.pulsarrm.nativeplayer.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val KIND_USER_LIST = "userlist"
const val KIND_USER_ADD = "userlist-add"
const val KIND_USER_BG = "userlist-bg"

/** Destino de navegación de las listas propias: detalle, agregar canciones o fondo. */
@Composable
fun PlaylistRoute(
    vm: PlayerViewModel,
    kind: String,
    id: String,
    padding: PaddingValues,
    onOpen: (String, String) -> Unit,
    onBack: () -> Unit
) {
    val list = vm.playlists.firstOrNull { it.id == id } ?: return
    when (kind) {
        KIND_USER_ADD -> AddSongsScreen(vm, list, padding, onBack)
        KIND_USER_BG -> BackgroundScreen(vm, list, padding, onBack)
        else -> PlaylistScreen(vm, list, padding, onOpen, onBack)
    }
}

/** Color del texto sobre el fondo de la lista. */
@Composable
private fun contentColorOn(background: PlaylistBackground): Color = when (background.kind) {
    BackgroundKind.DEFAULT -> MaterialTheme.colorScheme.onBackground
    BackgroundKind.COLOR -> if (Color(background.color).luminance() > 0.45f) Color(0xFF111114) else Color.White
    BackgroundKind.GRADIENT ->
        if ((Color(background.color).luminance() + Color(background.color2).luminance()) / 2f > 0.45f) Color(0xFF111114) else Color.White
    else -> Color.White
}

/** Decodifica un archivo propio reducido; el desenfoque se hace encogiendo, sin coste por fotograma. */
@Composable
private fun rememberFileBitmap(path: String?, blur: Float): Bitmap? {
    val bitmap by produceState<Bitmap?>(null, path, blur) {
        value = path?.let {
            withContext(Dispatchers.IO) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(it, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1600) sample *= 2
                val full = BitmapFactory.decodeFile(it, BitmapFactory.Options().apply { inSampleSize = sample })
                if (full == null || blur <= 0.01f) full else {
                    val factor = 1f + blur * 24f
                    var small: Bitmap = full
                    // En dos pasos para que no se vean bloques.
                    for (step in listOf(kotlin.math.sqrt(factor), factor)) {
                        small = Bitmap.createScaledBitmap(
                            small, (full.width / step).toInt().coerceAtLeast(2), (full.height / step).toInt().coerceAtLeast(2), true
                        )
                    }
                    small
                }
            }
        }
    }
    return bitmap
}

/** Fondo de una lista. Solo se dibuja en sus pantallas: nunca cambia el tema ni otras listas. */
@Composable
fun PlaylistBackdrop(
    vm: PlayerViewModel,
    background: PlaylistBackground,
    art: MusicTrack?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    Box(modifier.clipToBounds()) {
        when (background.kind) {
            BackgroundKind.DEFAULT -> {
                Box(Modifier.fillMaxSize().themedBackground())
                if (art != null && LocalVisualEffects.current) {
                    // Lavado suave con los colores de la carátula, fundido con el fondo del tema.
                    val cover = rememberArtwork(art, ArtSize.SMALL)
                    val soft = remember(cover) { cover?.let { Bitmap.createScaledBitmap(it.bitmap, 12, 12, true).asImageBitmap() } }
                    soft?.let { Image(it, null, Modifier.fillMaxWidth().fillMaxHeight(0.62f), contentScale = ContentScale.Crop, alpha = 0.42f) }
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(0f to Color.Transparent, 0.62f to scheme.background, 1f to scheme.background)
                        )
                    )
                }
            }
            BackgroundKind.COLOR -> Box(Modifier.fillMaxSize().background(Color(background.color)))
            BackgroundKind.GRADIENT -> Box(
                Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(background.color), Color(background.color2))))
            )
            BackgroundKind.IMAGE, BackgroundKind.VIDEO -> {
                val name = background.media
                val video = background.kind == BackgroundKind.VIDEO
                val still = name?.let {
                    (if (video) PlaylistStore.posterFile(context, it) else PlaylistStore.backgroundFile(context, it)).path
                }
                var failed by remember(name) { mutableStateOf(false) }
                val play = video && !failed && name != null && LocalVisualEffects.current && vm.animationPreference != AnimationPreference.OFF
                Box(Modifier.fillMaxSize().background(Color.Black))
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        scaleX = background.zoom
                        scaleY = background.zoom
                        transformOrigin = TransformOrigin((background.x + 1f) / 2f, (background.y + 1f) / 2f)
                        alpha = background.opacity
                    }
                ) {
                    rememberFileBitmap(still, background.blur)?.let {
                        Image(
                            it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                            alignment = BiasAlignment(background.x, background.y)
                        )
                    }
                    if (play) {
                        val file = PlaylistStore.backgroundFile(context, name!!)
                        LoopingVideo(
                            uri = Uri.fromFile(file),
                            sourceKey = file.path,
                            playing = true,
                            // El desenfoque de vídeo necesita Android 12; en versiones anteriores se ve nítido.
                            modifier = Modifier.fillMaxSize().then(
                                if (Build.VERSION.SDK_INT >= 31 && background.blur > 0.01f) Modifier.blur((background.blur * 24).dp) else Modifier
                            ),
                            releaseInBackground = true,
                            onError = { failed = true }
                        )
                    }
                }
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = background.dim)))
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.30f), 0.3f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f))
                    )
                )
            }
        }
    }
}

/** Portada grande: la elegida o, por defecto, un mosaico con las primeras carátulas de la lista. */
@Composable
private fun HeroCover(list: UserPlaylist, tracks: List<MusicTrack>, modifier: Modifier) {
    val shape = RoundedCornerShape(30.dp)
    val framed = modifier.shadow(26.dp, shape, ambientColor = Color.Black, spotColor = MaterialTheme.colorScheme.primary).clip(shape)
    val mosaic = remember(tracks) { tracks.distinctBy { it.albumId.takeIf { a -> a > 0 } ?: it.id }.take(4) }
    when {
        list.cover != null || mosaic.isEmpty() -> PlaylistCover(list.cover, framed, 30.dp)
        mosaic.size < 4 -> Cover(mosaic.first(), framed, 30.dp, ArtSize.LARGE)
        else -> Column(framed) {
            mosaic.chunked(2).forEach { pair ->
                Row(Modifier.weight(1f)) { pair.forEach { Cover(it, Modifier.weight(1f).fillMaxHeight(), 0.dp) } }
            }
        }
    }
}

@Composable
private fun RoundAction(icon: ImageVector, description: String, content: Color, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp).clip(CircleShape).background(content.copy(alpha = 0.10f))) {
        Icon(icon, description, Modifier.size(24.dp), tint = content.copy(alpha = if (enabled) 1f else 0.4f))
    }
}

@Composable
private fun WideButton(icon: ImageVector, label: String, container: Color, content: Color, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    Row(
        modifier.height(56.dp).clip(RoundedCornerShape(18.dp)).background(container.copy(alpha = if (enabled) container.alpha else 0.08f))
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = content)
        Spacer(Modifier.width(9.dp))
        Text(label, color = content, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
    }
}

@Composable
private fun PlaylistScreen(
    vm: PlayerViewModel,
    list: UserPlaylist,
    padding: PaddingValues,
    onOpen: (String, String) -> Unit,
    onBack: () -> Unit
) {
    val tracks = vm.playlistTracks(list.id)
    val content = contentColorOn(list.background)
    val solid = if (content.luminance() > 0.5f) Color(0xFF111114) else Color.White
    var organizing by rememberSaveable(list.id) { mutableStateOf(false) }
    var searching by rememberSaveable(list.id) { mutableStateOf(false) }
    var query by rememberSaveable(list.id) { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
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
    val shown = remember(tracks, query, searching) {
        if (!searching || query.isBlank()) tracks
        else tracks.filter { it.title.contains(query, true) || it.artist.contains(query, true) }
    }
    val state = rememberLazyListState()
    val meta = listOf(tr("Lista"), songsLabel(tracks.size), totalDurationLabel(tracks.sumOf { it.duration }))
        .filterIndexed { i, _ -> i < 2 || tracks.isNotEmpty() }.joinToString(" • ")

    @Composable
    fun TopBar() {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundAction(PulsarIcons.ArrowBack, tr("Volver"), content, onClick = onBack)
            Spacer(Modifier.weight(1f))
            if (organizing) PulsarTextButton(onClick = { organizing = false }) { Text(tr("Listo"), color = content, fontWeight = FontWeight.Bold) }
            else RoundAction(if (searching) PulsarIcons.Close else PulsarIcons.Search, tr("Buscar en la lista"), content) {
                searching = !searching
                if (!searching) query = ""
            }
        }
    }

    @Composable
    fun Info() {
        Text(meta, color = content.copy(alpha = 0.72f), fontSize = 13.sp)
        Text(list.name, color = content, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoundAction(PulsarIcons.Add, tr("Agregar canciones"), content) { onOpen(KIND_USER_ADD, list.id) }
            RoundAction(PulsarIcons.Palette, tr("Fondo de la lista"), content) { onOpen(KIND_USER_BG, list.id) }
            RoundAction(PulsarIcons.DragHandle, tr("Organizar y quitar canciones"), content, enabled = tracks.isNotEmpty()) {
                organizing = !organizing; searching = false; query = ""
            }
            Box {
                RoundAction(PulsarIcons.MoreHoriz, tr("Más opciones"), content) { menu = true }
                PulsarMenu(menu, { menu = false }) {
                    PulsarMenuItem(text = { Text(tr("Cambiar el nombre")) }, onClick = { menu = false; renaming = true })
                    PulsarMenuItem(text = { Text(tr("Cambiar la portada")) }, onClick = {
                        menu = false
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    })
                    if (list.cover != null) PulsarMenuItem(text = { Text(tr("Usar la portada predeterminada")) }, onClick = {
                        menu = false; vm.setPlaylistCover(list.id, null)
                    })
                    PulsarMenuItem(text = { Text(tr("Eliminar la lista")) }, onClick = { menu = false; deleting = true })
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            WideButton(PulsarIcons.PlayArrow, tr("Reproducir"), content, solid, Modifier.weight(1f), tracks.isNotEmpty()) {
                vm.play(tracks.first(), tracks)
            }
            WideButton(PulsarIcons.Shuffle, tr("Aleatorio"), content.copy(alpha = 0.13f), content, Modifier.weight(1f), tracks.isNotEmpty()) {
                vm.playShuffled(tracks)
            }
        }
        if (searching) OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(tr("Buscar canciones")) }, singleLine = true)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight
        val coverSide = if (wide) minOf(maxHeight * 0.46f, maxWidth * 0.3f) else minOf(maxWidth * 0.74f, 360.dp)
        PlaylistBackdrop(vm, list.background, tracks.firstOrNull(), Modifier.fillMaxSize())
        if (wide) {
            Row(Modifier.fillMaxSize().stableSystemBarsPadding().padding(horizontal = 20.dp)) {
                Column(Modifier.weight(0.45f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = padding.calculateBottomPadding())) {
                    TopBar()
                    HeroCover(list, tracks, Modifier.size(coverSide))
                    Spacer(Modifier.height(12.dp))
                    Info()
                }
                Spacer(Modifier.width(18.dp))
                SongList(vm, list, shown, state, content, organizing, onOpen, Modifier.weight(0.55f).fillMaxHeight(), padding)
            }
        } else {
            // El margen superior es relleno del contenido: al desplazar, la portada pasa bajo la barra en vez de cortarse.
            SongList(vm, list, shown, state, content, organizing, onOpen,
                Modifier.fillMaxSize().padding(horizontal = 20.dp), padding, top = topInset()) {
                TopBar()
                Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 20.dp), contentAlignment = Alignment.Center) {
                    HeroCover(list, tracks, Modifier.size(coverSide))
                }
                Info()
            }
        }
    }

    // Velo suave tras la hora y la batería cuando hay contenido desplazado debajo.
    if (state.canScrollBackward) Box(
        Modifier.fillMaxWidth().height(topInset()).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))
    )
    if (renaming) NameDialog(tr("Cambiar el nombre"), list.name, onDismiss = { renaming = false }) { name ->
        renaming = false
        vm.updatePlaylist(list.id) { it.copy(name = name.trim()) }
    }
    if (deleting) PulsarDialog(
        onDismissRequest = { deleting = false },
        title = { Text(tr("¿Eliminar la lista?")) },
        text = { Text(tr("Las canciones y sus archivos no se borran.")) },
        confirmButton = { PulsarTextButton(onClick = { deleting = false; onBack(); vm.deletePlaylist(list.id) }) { Text(tr("Eliminar")) } },
        dismissButton = { PulsarTextButton(onClick = { deleting = false }) { Text(tr("Cancelar")) } }
    )
    if (coverError) PulsarDialog(
        onDismissRequest = { coverError = false },
        text = { Text(tr("No se pudo abrir esa imagen. Elige otra.")) },
        confirmButton = { PulsarTextButton(onClick = { coverError = false }) { Text(tr("Cerrar")) } }
    )
    coverSource?.let { source ->
        CoverEditor(source, onDismiss = { coverSource = null }) { zoom, x, y ->
            coverSource = null
            scope.launch {
                val name = withContext(Dispatchers.IO) { runCatching { PlaylistStore.saveCover(context, source, zoom, x, y) }.getOrNull() }
                if (name != null) vm.setPlaylistCover(list.id, name) else coverError = true
            }
        }
    }
}

/** Canciones numeradas; en «organizar» se arrastran y se quitan. */
@Composable
private fun SongList(
    vm: PlayerViewModel,
    list: UserPlaylist,
    tracks: List<MusicTrack>,
    state: LazyListState,
    content: Color,
    organizing: Boolean,
    onOpen: (String, String) -> Unit,
    modifier: Modifier,
    padding: PaddingValues,
    top: Dp = 0.dp,
    header: (@Composable () -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var drag by remember { mutableFloatStateOf(0f) }
    var menuFor by remember { mutableStateOf<Long?>(null) }
    val rowHeight = with(LocalDensity.current) { 68.dp.toPx() }
    val current by rememberUpdatedState(tracks)
    val playing = vm.currentTrack?.id

    LazyColumn(modifier, state = state, contentPadding = PaddingValues(top = top, bottom = padding.calculateBottomPadding() + 20.dp)) {
        if (header != null) item(key = "header") { Column { header() } }
        if (tracks.isEmpty()) item(key = "empty") {
            Text(tr("Esta lista todavía no tiene canciones visibles."), color = content.copy(alpha = 0.7f), modifier = Modifier.padding(vertical = 24.dp))
        }
        itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
            val dragged = draggingId == track.id
            val active = playing == track.id
            Row(
                Modifier.fillMaxWidth().height(68.dp).zIndex(if (dragged) 1f else 0f)
                    .graphicsLayer { translationY = if (dragged) drag else 0f }
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (active || dragged) content.copy(alpha = 0.12f) else Color.Transparent)
                    .clickable(enabled = !organizing) { vm.play(track, tracks) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.width(36.dp), contentAlignment = Alignment.Center) {
                    if (active) Icon(PulsarIcons.GraphicEq, tr("Sonando"), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    else Text("%02d".format(index + 1), color = content.copy(alpha = 0.6f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Cover(track, Modifier.size(48.dp), 13.dp, ArtSize.SMALL)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(track.title, color = content, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(ArtistNames.display(track.artist) + " • " + formatDuration(track.duration), color = content.copy(alpha = 0.65f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (organizing) {
                    IconButton(onClick = { vm.updatePlaylist(list.id) { Playlists.remove(it, track.id) } }) {
                        Icon(PulsarIcons.RemoveCircle, tr("Quitar de la lista"), tint = content)
                    }
                    Icon(
                        PulsarIcons.DragHandle, tr("Arrastrar para ordenar"),
                        Modifier.size(48.dp).padding(11.dp).pointerInput(track.id) {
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
                                    vm.updatePlaylist(list.id) { Playlists.move(it, track.id, target.id) }
                                    drag -= step * rowHeight
                                }
                                // Cerca de los bordes, la lista avanza con el dedo.
                                val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == track.id }
                                if (item != null) {
                                    val top = item.offset + drag
                                    val move = when {
                                        top < rowHeight / 2 && amount.y < 0 -> -rowHeight / 4
                                        top > state.layoutInfo.viewportEndOffset - rowHeight * 2.5f && amount.y > 0 -> rowHeight / 4
                                        else -> 0f
                                    }
                                    if (move != 0f) scope.launch { drag += state.scrollBy(move) }
                                }
                            }
                        },
                        tint = content
                    )
                } else Box {
                    IconButton(onClick = { menuFor = track.id }) { Icon(PulsarIcons.MoreHoriz, tr("Más opciones"), tint = content.copy(alpha = 0.7f)) }
                    PulsarMenu(menuFor == track.id, { menuFor = null }) {
                        PulsarMenuItem(text = { Text(tr("Tocar en seguida")) }, onClick = { menuFor = null; vm.playNext(track) })
                        PulsarMenuItem(text = { Text(tr("Añadir a la cola")) }, onClick = { menuFor = null; vm.addToQueue(track) })
                        PulsarMenuItem(text = { Text(tr("Ir al artista")) }, onClick = { menuFor = null; onOpen(KIND_ARTIST, MusicGroups.artistKey(track.artist)) })
                        PulsarMenuItem(text = { Text(tr("Quitar de la lista")) }, onClick = {
                            menuFor = null; vm.updatePlaylist(list.id) { Playlists.remove(it, track.id) }
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun AddSongsScreen(vm: PlayerViewModel, list: UserPlaylist, padding: PaddingValues, onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf(emptySet<Long>()) }
    val scheme = MaterialTheme.colorScheme
    val existing = remember(list.trackIds) { list.trackIds.toSet() }
    val choices = remember(vm.tracks, existing, query) {
        vm.tracks.filter { it.id !in existing && (query.isBlank() || it.title.contains(query, true) || it.artist.contains(query, true)) }
    }
    Box(Modifier.fillMaxSize()) {
        PlaylistBackdrop(vm, PlaylistBackground(), vm.playlistTracks(list.id).firstOrNull(), Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().stableSystemBarsPadding().padding(horizontal = 20.dp).padding(bottom = padding.calculateBottomPadding())) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundAction(PulsarIcons.ArrowBack, tr("Volver"), scheme.onBackground, onClick = onBack)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(tr("Agregar canciones"), color = scheme.onBackground, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    Text(list.name, color = scheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            OutlinedTextField(
                query, { query = it }, Modifier.fillMaxWidth(), label = { Text(tr("Buscar canciones")) },
                leadingIcon = { Icon(PulsarIcons.Search, null) }, singleLine = true, shape = RoundedCornerShape(18.dp)
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Seleccionadas: {0}", selected.size), color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                PulsarTextButton(onClick = { selected = selected + choices.map { it.id } }, enabled = choices.isNotEmpty()) { Text(tr("Seleccionar todo")) }
                PulsarTextButton(onClick = { selected = emptySet() }, enabled = selected.isNotEmpty()) { Text(tr("Limpiar")) }
            }
            if (choices.isEmpty()) Text(tr("No hay canciones para agregar."), color = scheme.onSurfaceVariant)
            LazyColumn(Modifier.weight(1f)) {
                itemsIndexed(choices, key = { _, t -> t.id }) { _, track ->
                    val checked = track.id in selected
                    val toggle = { selected = if (checked) selected - track.id else selected + track.id }
                    Row(
                        Modifier.fillMaxWidth().height(66.dp).clip(RoundedCornerShape(18.dp))
                            .background(if (checked) scheme.primary.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable(onClick = toggle).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Cover(track, Modifier.size(48.dp), 13.dp, ArtSize.SMALL)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(track.title, color = scheme.onBackground, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(ArtistNames.display(track.artist) + " • " + formatDuration(track.duration), color = scheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(
                            if (checked) PulsarIcons.CheckCircle else PulsarIcons.RadioButtonUnchecked,
                            if (checked) tr("Seleccionada") else tr("Sin seleccionar"),
                            tint = if (checked) scheme.primary else scheme.onSurfaceVariant
                        )
                    }
                }
            }
            WideButton(
                PulsarIcons.Add, tr("Agregar ({0})", selected.size), scheme.primary, scheme.onPrimary,
                Modifier.fillMaxWidth().padding(vertical = 8.dp), selected.isNotEmpty()
            ) {
                // Se respeta el orden de la biblioteca y no se reemplaza lo que ya había.
                val ordered = vm.tracks.filter { it.id in selected }.map { it.id }
                vm.updatePlaylist(list.id) { Playlists.add(it, ordered) }
                onBack()
            }
        }
    }
}

private val SWATCHES = listOf(
    0xFF3B2A78, 0xFF0B0D1C, 0xFF7A1F3D, 0xFFC2410C, 0xFFB45309, 0xFF14532D, 0xFF0F766E, 0xFF1D4ED8, 0xFFBE185D, 0xFF374151, 0xFF000000, 0xFFF3F4F6
)

@Composable
private fun Swatches(selected: Long, onPick: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SWATCHES.forEach { color ->
            Box(
                Modifier.size(42.dp).clip(CircleShape).background(Color(color))
                    .border(if (color == selected) 3.dp else 1.dp, if (color == selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.25f), CircleShape)
                    .clickable { onPick(color) }
            )
        }
    }
}

@Composable
private fun Adjust(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Text(label, color = MaterialTheme.colorScheme.onBackground, fontSize = 13.sp)
    Slider(value, onChange, valueRange = range)
}

@Composable
private fun BackgroundScreen(vm: PlayerViewModel, list: UserPlaylist, padding: PaddingValues, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    var draft by remember(list.id) { mutableStateOf(list.background) }
    var importing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val imported = remember { mutableListOf<String>() }

    // Los archivos elegidos pero no guardados se borran al salir.
    DisposableEffect(list.id) {
        onDispose {
            val keep = vm.playlists.firstOrNull { it.id == list.id }?.background?.media
            imported.filter { it != keep }.forEach { PlaylistStore.deleteBackground(context, it) }
        }
    }

    fun import(uri: Uri?, video: Boolean) {
        if (uri == null) return
        importing = true
        scope.launch {
            val name = withContext(Dispatchers.IO) { PlaylistStore.importBackground(context, uri, video) }
            importing = false
            failed = name == null
            if (name != null) {
                imported += name
                draft = draft.copy(
                    kind = if (video) BackgroundKind.VIDEO else BackgroundKind.IMAGE, media = name, zoom = 1f, x = 0f, y = 0f
                )
            }
        }
    }
    val images = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { import(it, false) }
    val videos = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { import(it, true) }

    val kinds = listOf(
        BackgroundKind.DEFAULT to tr("Predeterminado"), BackgroundKind.COLOR to tr("Color"), BackgroundKind.GRADIENT to tr("Degradado"),
        BackgroundKind.IMAGE to tr("Imagen"), BackgroundKind.VIDEO to tr("Vídeo")
    )
    val tracks = vm.playlistTracks(list.id)

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().themedBackground())
        Column(Modifier.fillMaxSize().stableSystemBarsPadding().padding(horizontal = 20.dp).padding(bottom = padding.calculateBottomPadding())) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundAction(PulsarIcons.ArrowBack, tr("Volver"), scheme.onBackground, onClick = onBack)
                Text(tr("Fondo de la lista"), Modifier.weight(1f).padding(horizontal = 14.dp), color = scheme.onBackground, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                PulsarTextButton(onClick = {
                    vm.setPlaylistBackground(list.id, draft)
                    onBack()
                }, enabled = !importing) { Text(tr("Guardar"), fontWeight = FontWeight.Bold) }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Vista previa con la forma de la pantalla de la lista.
                Box(
                    Modifier.fillMaxWidth(0.56f).aspectRatio(0.56f).align(Alignment.CenterHorizontally).clip(RoundedCornerShape(26.dp)),
                    contentAlignment = Alignment.TopCenter
                ) {
                    PlaylistBackdrop(vm, draft.sanitized(), tracks.firstOrNull(), Modifier.fillMaxSize())
                    Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HeroCover(list, tracks, Modifier.fillMaxWidth(0.78f).aspectRatio(1f))
                        Text(list.name, color = contentColorOn(draft.sanitized()), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    kinds.forEach { (kind, label) ->
                        val on = draft.kind == kind
                        Text(
                            label,
                            Modifier.clip(RoundedCornerShape(50)).background(if (on) scheme.primary else scheme.surfaceVariant)
                                .clickable {
                                    draft = draft.copy(kind = kind, media = if (kind == draft.kind) draft.media else null)
                                    if (kind == BackgroundKind.IMAGE) images.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    if (kind == BackgroundKind.VIDEO) videos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                }
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                            color = if (on) scheme.onPrimary else scheme.onSurfaceVariant, fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (importing) Text(tr("Copiando…"), color = scheme.onSurfaceVariant)
                if (failed) Text(tr("No se pudo usar ese archivo (máximo 200 MB). Prueba con otro."), color = scheme.error)
                when (draft.kind) {
                    BackgroundKind.COLOR -> Swatches(draft.color) { draft = draft.copy(color = it) }
                    BackgroundKind.GRADIENT -> {
                        Swatches(draft.color) { draft = draft.copy(color = it) }
                        Swatches(draft.color2) { draft = draft.copy(color2 = it) }
                    }
                    BackgroundKind.IMAGE, BackgroundKind.VIDEO -> {
                        Adjust(tr("Ampliación"), draft.zoom, 1f..4f) { draft = draft.copy(zoom = it) }
                        Adjust(tr("Posición horizontal"), draft.x, -1f..1f) { draft = draft.copy(x = it) }
                        Adjust(tr("Posición vertical"), draft.y, -1f..1f) { draft = draft.copy(y = it) }
                        Adjust(tr("Desenfoque"), draft.blur, 0f..1f) { draft = draft.copy(blur = it) }
                        Adjust(tr("Oscuridad"), draft.dim, 0f..0.85f) { draft = draft.copy(dim = it) }
                        Adjust(tr("Opacidad"), draft.opacity, 0.1f..1f) { draft = draft.copy(opacity = it) }
                        if (draft.kind == BackgroundKind.VIDEO && Build.VERSION.SDK_INT < 31) {
                            Text(tr("En esta versión de Android el vídeo no se puede desenfocar."), color = scheme.onSurfaceVariant, fontSize = 12.sp)
                        }
                    }
                    BackgroundKind.DEFAULT -> Unit
                }
            }
        }
    }
}
