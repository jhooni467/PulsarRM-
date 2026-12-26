package com.pulsarrm.nativeplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.pulsarrm.nativeplayer.ArtSize
import com.pulsarrm.nativeplayer.MusicGroups
import com.pulsarrm.nativeplayer.MusicTrack
import com.pulsarrm.nativeplayer.PlayerViewModel
import com.pulsarrm.nativeplayer.Playlists
import com.pulsarrm.nativeplayer.tr

/**
 * Reproductor «Inmersivo»: la carátula domina la pantalla dentro de una tarjeta redondeada; debajo, un panel oscuro con la
 * información, la barra clásica y los controles, y una franja para la letra, la cola y el ecualizador.
 */
@Composable
fun ImmersivePlayer(
    vm: PlayerViewModel,
    onClose: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenCollection: (String, String) -> Unit
) {
    val base = MaterialTheme.colorScheme
    // El acento sale del tema (o de la portada, con «Colores por portada»); se aclara si queda muy oscuro sobre negro.
    val accent = if (base.primary.luminance() < 0.18f) lerp(base.primary, Color.White, 0.35f) else base.primary
    val onAccent = if (accent.luminance() > 0.4f) Color(0xFF101012) else Color.White
    val dark = base.copy(
        primary = accent, onPrimary = onAccent, background = Color(0xFF08080A), onBackground = Color(0xFFF5F5F7),
        surface = Color(0xFF161619), onSurface = Color(0xFFF5F5F7), onSurfaceVariant = Color(0xFFAFAFB8)
    )
    MaterialTheme(colorScheme = dark) {
        val track = vm.currentTrack
        var editing by rememberSaveable { mutableStateOf<Long?>(null) }
        var adding by rememberSaveable { mutableStateOf<Long?>(null) }

        BoxWithConstraints(Modifier.fillMaxSize().background(dark.background)) {
            val wide = maxWidth > maxHeight
            val short = maxHeight < 660.dp
            // El fondo personalizado del reproductor se mantiene también en este estilo.
            if (vm.activePlayerBackground != null) {
                PlayerBackdrop(vm, track, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
            }
            CoverBeatLayer(vm, Modifier.fillMaxSize())
            val art: @Composable (Modifier) -> Unit = { modifier ->
                ArtCard(vm, track, modifier, onClose, onOpenQueue, onOpenEqualizer, onOpenCollection,
                    onAdd = { adding = it }, onEdit = { editing = it })
            }
            val panel: @Composable () -> Unit = {
                ControlPanel(vm, track, accent, onAccent, short, onAdd = { adding = it })
                LyricsStrip(onOpenLyrics, onOpenQueue, onOpenEqualizer)
            }
            // Márgenes estables: ocultar la barra de estado no estira ni mueve nada.
            if (wide) {
                Row(Modifier.fillMaxSize().stableSystemBarsPadding().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    art(Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { panel() }
                }
            } else {
                Column(Modifier.fillMaxSize().stableSystemBarsPadding().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    art(Modifier.fillMaxWidth().weight(1f))
                    panel()
                }
            }
        }

        editing?.let { id -> vm.trackById(id)?.let { TrackEditorDialog(vm, it) { editing = null } } }
        adding?.let { id -> AddToPlaylistDialog(vm, id) { adding = null } }
    }
}

@Composable
private fun OverArt(icon: ImageVector, description: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = modifier.size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.42f))) {
        Icon(icon, description, Modifier.size(24.dp), tint = Color.White)
    }
}

@Composable
private fun ArtCard(
    vm: PlayerViewModel,
    track: MusicTrack?,
    modifier: Modifier,
    onClose: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenCollection: (String, String) -> Unit,
    onAdd: (Long) -> Unit,
    onEdit: (Long) -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Box(modifier.clip(RoundedCornerShape(34.dp)).background(MaterialTheme.colorScheme.surface)) {
        // El latido ocurre dentro de la tarjeta: la carátula se recorta, nunca se deforma ni mueve los botones.
        Box(Modifier.fillMaxSize().livingCover(vm)) {
            CoverWithMotion(vm, track, Modifier.fillMaxSize(), 0.dp, ArtSize.LARGE)
        }
        OverArt(PulsarIcons.KeyboardArrowDown, tr("Cerrar el reproductor"), Modifier.align(Alignment.TopStart).padding(14.dp), onClose)
        Box(Modifier.align(Alignment.TopEnd).padding(14.dp)) {
            OverArt(PulsarIcons.MoreHoriz, tr("Más opciones")) { menu = true }
            DropdownMenu(menu, { menu = false }) {
                fun close(action: () -> Unit) { menu = false; action() }
                DropdownMenuItem(text = { Text(tr("Cola")) }, onClick = { close(onOpenQueue) })
                DropdownMenuItem(text = { Text(tr("Ecualizador")) }, onClick = { close(onOpenEqualizer) })
                if (track != null) {
                    DropdownMenuItem(text = { Text(tr("Agregar a una lista")) }, onClick = { close { onAdd(track.id) } })
                    DropdownMenuItem(text = { Text(tr("Ir al artista")) }, onClick = {
                        close { onOpenCollection(KIND_ARTIST, MusicGroups.artistKey(track.artist)) }
                    })
                    val album = vm.albumGroups.firstOrNull { group -> group.tracks.any { it.id == track.id } }
                    if (album != null) DropdownMenuItem(text = { Text(tr("Ir al álbum")) }, onClick = { close { onOpenCollection(KIND_ALBUM, album.key) } })
                    DropdownMenuItem(text = { Text(tr("Editar información, Canvas y portada")) }, onClick = { close { onEdit(track.id) } })
                }
            }
        }
    }
}

@Composable
private fun ControlPanel(
    vm: PlayerViewModel,
    track: MusicTrack?,
    accent: Color,
    onAccent: Color,
    short: Boolean,
    onAdd: (Long) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val gap = if (short) 4.dp else 10.dp
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(scheme.surface).padding(horizontal = 14.dp, vertical = gap + 4.dp),
        verticalArrangement = Arrangement.spacedBy(gap)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val favorite = track != null && vm.isFavorite(track.id)
            IconButton(onClick = { track?.let { vm.toggleFavorite(it.id) } }) {
                Icon(
                    if (favorite) PulsarIcons.Favorite else PulsarIcons.FavoriteBorder,
                    if (favorite) tr("Quitar de Me gusta") else tr("Añadir a Me gusta"),
                    tint = if (favorite) accent else scheme.onSurfaceVariant
                )
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(track?.title.orEmpty(), color = scheme.onSurface, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                Text(
                    listOfNotNull(track?.artist, track?.album?.takeIf { it.isNotBlank() }).joinToString(" · "),
                    color = scheme.onSurfaceVariant, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                )
            }
            IconButton(onClick = { track?.let { onAdd(it.id) } }) {
                Icon(PulsarIcons.Add, tr("Agregar a una lista"), tint = scheme.onSurfaceVariant)
            }
        }
        FluidProgress(vm, accent)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            val side = if (short) 50.dp else 56.dp
            Control(PulsarIcons.Shuffle, if (vm.shuffle) tr("Aleatorio activado") else tr("Aleatorio desactivado"), 46.dp, Color.Transparent,
                if (vm.shuffle) accent else scheme.onSurfaceVariant) { vm.toggleShuffle() }
            Control(PulsarIcons.SkipPrevious, tr("Anterior"), side, Color.White.copy(alpha = 0.08f), scheme.onSurface) { vm.previous() }
            Box(
                Modifier.width(if (short) 88.dp else 100.dp).height(side + 4.dp).clip(RoundedCornerShape(50)).background(accent)
                    .clickable { vm.togglePlayPause() },
                contentAlignment = Alignment.Center
            ) {
                Icon(if (vm.isPlaying) PulsarIcons.Pause else PulsarIcons.PlayArrow, if (vm.isPlaying) tr("Pausar") else tr("Reproducir"), Modifier.size(32.dp), tint = onAccent)
            }
            Control(PulsarIcons.SkipNext, tr("Siguiente"), side, Color.White.copy(alpha = 0.08f), scheme.onSurface) { vm.next() }
            val repeat = vm.repeatMode
            Control(
                if (repeat == Player.REPEAT_MODE_ONE) PulsarIcons.RepeatOne else PulsarIcons.Repeat,
                when (repeat) {
                    Player.REPEAT_MODE_ONE -> tr("Repetir canción")
                    Player.REPEAT_MODE_ALL -> tr("Repetir colección")
                    else -> tr("Repetición desactivada")
                },
                46.dp, Color.Transparent, if (repeat != Player.REPEAT_MODE_OFF) accent else scheme.onSurfaceVariant
            ) { vm.cycleRepeat() }
        }
    }
}

@Composable
private fun Control(icon: ImageVector, description: String, size: Dp, container: Color, tint: Color, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(size).clip(CircleShape).background(container)) {
        Icon(icon, description, Modifier.size(28.dp), tint = tint)
    }
}

@Composable
private fun LyricsStrip(onOpenLyrics: () -> Unit, onOpenQueue: () -> Unit, onOpenEqualizer: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().height(58.dp).graphicsLayer().clip(RoundedCornerShape(26.dp)).background(scheme.surface)
            .clickable(onClick = onOpenLyrics).padding(start = 22.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(PulsarIcons.TextFields, null, Modifier.size(22.dp), tint = scheme.onSurface)
        Text(tr("Letra"), Modifier.weight(1f).padding(start = 10.dp), color = scheme.onSurface, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        IconButton(onClick = onOpenQueue) { Icon(PulsarIcons.QueueMusic, tr("Cola"), tint = scheme.onSurface) }
        IconButton(onClick = onOpenEqualizer) { Icon(PulsarIcons.GraphicEq, tr("Ecualizador"), tint = scheme.onSurface) }
        IconButton(onClick = onOpenLyrics) { Icon(PulsarIcons.Fullscreen, tr("Abrir la letra"), tint = scheme.onSurface) }
    }
}

@Composable
internal fun AddToPlaylistDialog(vm: PlayerViewModel, trackId: Long, onDismiss: () -> Unit) {
    var creating by remember { mutableStateOf(false) }
    if (creating) {
        NameDialog(tr("Nueva lista"), "", onDismiss = onDismiss) { name ->
            vm.createPlaylist(name)?.let { id -> vm.updatePlaylist(id) { Playlists.add(it, listOf(trackId)) } }
            onDismiss()
        }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Agregar a una lista")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                TextButton(onClick = { creating = true }) { Text(tr("Nueva lista")) }
                vm.playlists.forEach { list ->
                    val present = trackId in list.trackIds
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = !present) {
                            vm.updatePlaylist(list.id) { Playlists.add(it, listOf(trackId)) }
                            onDismiss()
                        }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(list.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (present) Icon(PulsarIcons.Check, tr("Ya está en la lista"))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Cerrar")) } }
    )
}
