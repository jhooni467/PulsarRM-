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
import androidx.compose.foundation.layout.PaddingValues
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
        else Icon(PulsarIcons.QueueMusic, null, Modifier.size(34.dp), tint = scheme.onBackground)
    }
}

/** Fila «Tus listas» con la tarjeta para crear una nueva. */
@Composable
fun PlaylistsSection(vm: PlayerViewModel, onOpenCollection: (String, String) -> Unit) {
    var creating by rememberSaveable { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(tr("Tus listas"))
        LazyRow(Modifier.fullBleed(20.dp), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            item(key = "new") {
                Column(Modifier.width(128.dp).clip(RoundedCornerShape(20.dp)).clickable { creating = true }) {
                    Box(
                        Modifier.size(128.dp).clip(RoundedCornerShape(20.dp)).background(scheme.surface),
                        contentAlignment = Alignment.Center
                    ) { Icon(PulsarIcons.Add, null, Modifier.size(40.dp), tint = scheme.primary) }
                    Text(tr("Nueva lista"), color = scheme.onBackground, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(4.dp))
                }
            }
            items(vm.playlists, key = { it.id }) { list ->
                Column(Modifier.width(128.dp).clip(RoundedCornerShape(20.dp)).clickable { onOpenCollection(KIND_USER_LIST, list.id) }) {
                    PlaylistCover(list.cover, Modifier.size(128.dp))
                    Text(list.name, color = scheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
                    Text(songCount(vm.playlistTracks(list.id).size), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
        }
    }
    if (creating) NameDialog(tr("Nueva lista"), "", onDismiss = { creating = false }) { name ->
        creating = false
        vm.createPlaylist(name)?.let { onOpenCollection(KIND_USER_LIST, it) }
    }
}

fun songCount(count: Int): String = if (count == 1) tr("1 canción") else tr("{0} canciones", count)

@Composable
internal fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    PulsarDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it.take(60) }, label = { Text(tr("Nombre de la lista")) }, singleLine = true) },
        confirmButton = { PulsarTextButton(onClick = { onDone(name) }, enabled = name.isNotBlank()) { Text(tr("Guardar")) } },
        dismissButton = { PulsarTextButton(onClick = onDismiss) { Text(tr("Cancelar")) } }
    )
}

/** Encuadre cuadrado: pellizcar para ampliar y arrastrar para colocar; se ve igual que quedará. */
@Composable
internal fun CoverEditor(source: Bitmap, onDismiss: () -> Unit, onSave: (Float, Float, Float) -> Unit) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var x by remember { mutableFloatStateOf(0f) }
    var y by remember { mutableFloatStateOf(0f) }
    var side by remember { mutableFloatStateOf(1f) }
    val image = remember(source) { source.asImageBitmap() }
    PulsarDialog(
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
        confirmButton = { PulsarTextButton(onClick = { onSave(zoom, x, y) }) { Text(tr("Guardar")) } },
        dismissButton = { PulsarTextButton(onClick = onDismiss) { Text(tr("Cancelar")) } }
    )
}
