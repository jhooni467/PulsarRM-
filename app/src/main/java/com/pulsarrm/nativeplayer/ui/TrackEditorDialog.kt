package com.pulsarrm.nativeplayer.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pulsarrm.nativeplayer.ArtSize
import com.pulsarrm.nativeplayer.CoverEdit
import com.pulsarrm.nativeplayer.MotionMediaKind
import com.pulsarrm.nativeplayer.MusicGroups
import com.pulsarrm.nativeplayer.MusicTrack
import com.pulsarrm.nativeplayer.PlayerViewModel
import com.pulsarrm.nativeplayer.tr
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Cambio de vídeo aún sin guardar: un archivo preparado, o null para quitar el actual. */
private class PendingVideo(val file: File?)

/**
 * Editor de la canción: portada, datos, Canvas y portada animada. Nada se aplica hasta pulsar «Guardar»; «Cancelar»
 * descarta los vídeos preparados. El archivo de audio original nunca se modifica.
 */
@Composable
fun TrackEditorDialog(vm: PlayerViewModel, track: MusicTrack, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val oldArtist = if (track.artist == MusicGroups.UNKNOWN_ARTIST) "" else track.artist
    val oldAlbum = if (track.album == MusicGroups.UNKNOWN_ALBUM) "" else track.album

    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(oldArtist) }
    var album by remember(track.id) { mutableStateOf(oldAlbum) }
    var cover by remember(track.id) { mutableStateOf<CoverEdit>(CoverEdit.Keep) }
    var videos by remember(track.id) { mutableStateOf(emptyMap<MotionMediaKind, PendingVideo>()) }
    var hidden by remember(track.id) { mutableStateOf(vm.isCanvasHidden(track.id)) }
    var saving by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var fullscreen by remember { mutableStateOf<File?>(null) }
    var pickingKind by rememberSaveable { mutableStateOf(MotionMediaKind.CANVAS.prefix) }

    DisposableEffect(track.id) {
        // Lo preparado y no guardado se borra al cerrar (lo guardado ya se movió a su sitio).
        onDispose { videos.values.forEach { it.file?.delete() } }
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) { cover = CoverEdit.Replace(uri); error = null }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val kind = MotionMediaKind.values().firstOrNull { it.prefix == pickingKind }
        if (uri != null && kind != null) {
            busy = true
            error = null
            vm.stageMotion(kind, track.id, uri) { file, message ->
                busy = false
                if (file != null) videos = videos + (kind to PendingVideo(file)) else error = message
            }
        }
    }

    val currentArt = rememberArtwork(track, ArtSize.MEDIUM)
    val pendingCover = cover
    var picked by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(pendingCover) {
        picked = if (pendingCover is CoverEdit.Replace) withContext(Dispatchers.IO) {
            runCatching {
                val options = BitmapFactory.Options().apply { inSampleSize = 4 }
                context.contentResolver.openInputStream(pendingCover.uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                    ?.asImageBitmap()
            }.getOrNull()
        } else null
    }
    val preview = when (pendingCover) {
        is CoverEdit.Replace -> picked
        CoverEdit.Remove -> null
        CoverEdit.Keep -> currentArt?.bitmap?.asImageBitmap()
    }

    val dataChanged = title.trim() != track.title || artist.trim() != oldArtist || album.trim() != oldAlbum || cover !is CoverEdit.Keep
    val videoChanged = videos.isNotEmpty() || hidden != vm.isCanvasHidden(track.id)
    val canSave = !saving && !busy && !saved && title.isNotBlank() && (dataChanged || videoChanged)

    fun finish() { saving = false; saved = true }
    fun save() {
        saving = true
        error = null
        val changes = videos.mapValues { it.value.file }
        if (changes.isNotEmpty() && !vm.commitMotion(track.id, changes)) {
            saving = false
            error = tr("No se pudieron guardar los cambios.")
            return
        }
        vm.setCanvasHidden(track.id, hidden)
        videos = emptyMap()
        if (!dataChanged) finish() else vm.saveTrackMetadata(track, title, artist, album, cover) { ok, message ->
            if (ok) finish() else { saving = false; error = message ?: tr("No se pudieron guardar los cambios.") }
        }
    }
    if (saved) LaunchedEffect(Unit) { delay(800); onDismiss() }

    Dialog(
        onDismissRequest = { if (!saving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        Column(Modifier.fillMaxSize().themedBackground().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss, enabled = !saving, modifier = Modifier.clip(CircleShape).background(scheme.surface)) {
                    Icon(PulsarIcons.Close, tr("Cancelar"), tint = scheme.onSurface)
                }
                Text(tr("Editar canción"), Modifier.weight(1f).padding(horizontal = 12.dp), color = scheme.onBackground, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                PulsarButton(onClick = { save() }, enabled = canSave) {
                    if (saved) Icon(PulsarIcons.Check, null, Modifier.size(18.dp))
                    Text(if (saving) tr("Guardando…") else if (saved) tr("Guardado") else tr("Guardar"), fontWeight = FontWeight.Bold)
                }
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                error?.let { Text(it, color = scheme.error, fontWeight = FontWeight.SemiBold) }
                if (videoChanged || dataChanged) Text(tr("Hay cambios sin guardar."), color = scheme.primary, fontSize = 13.sp)

                EditorCard(tr("Portada e información")) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(Modifier.size(112.dp).clip(RoundedCornerShape(22.dp)).background(scheme.surfaceVariant), contentAlignment = Alignment.Center) {
                            if (preview != null) Image(preview, tr("Portada"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            else Icon(PulsarIcons.Image, tr("Sin portada"), Modifier.size(38.dp), tint = scheme.onSurfaceVariant)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            PulsarTextButton(onClick = { coverPicker.launch("image/*") }, enabled = !saving) {
                                Text(if (preview != null) tr("Cambiar portada") else tr("Elegir portada"))
                            }
                            PulsarTextButton(onClick = { cover = CoverEdit.Remove }, enabled = !saving && preview != null) {
                                Text(tr("Quitar portada"))
                            }
                        }
                    }
                    EditorField(tr("Nombre de la canción"), title, { title = it }, !saving, ImeAction.Next)
                    EditorField(tr("Artista"), artist, { artist = it }, !saving, ImeAction.Next)
                    EditorField(tr("Álbum"), album, { album = it }, !saving, ImeAction.Done)
                }

                MotionMediaKind.values().forEach { kind ->
                    val canvas = kind == MotionMediaKind.CANVAS
                    val pending = videos[kind]
                    val existing = vm.motionMediaFor(kind, track.id)
                    val file = if (pending != null) pending.file else existing
                    EditorCard(kind.label) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            VideoPreview(file, if (canvas) 126.dp else 140.dp, if (canvas) 9f / 16f else 1f) { fullscreen = file }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    if (canvas) tr("Vídeo vertical en lugar de la portada; tócalo para verlo a pantalla completa.")
                                    else tr("Vídeo corto en bucle en lugar de la portada."),
                                    fontSize = 12.sp, color = scheme.onSurfaceVariant
                                )
                                Text(
                                    when {
                                        pending != null && pending.file == null -> tr("Se quitará al guardar")
                                        pending != null -> tr("Nuevo vídeo sin guardar • {0}", sizeLabel(file))
                                        file == null -> tr("Sin vídeo para esta canción")
                                        vm.isMotionMediaUnplayable(file) -> tr("Guardado, pero este dispositivo no puede reproducirlo")
                                        else -> tr("Guardado • {0}", sizeLabel(file))
                                    },
                                    fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                    color = if (pending != null) scheme.primary else scheme.onSurface
                                )
                                PulsarTextButton(onClick = { pickingKind = kind.prefix; videoPicker.launch(arrayOf("video/*", "application/octet-stream")) }, enabled = !busy && !saving) {
                                    Text(if (busy && pickingKind == kind.prefix) tr("Copiando…") else if (file != null) tr("Cambiar") else tr("Agregar"))
                                }
                                if (file != null) PulsarTextButton(onClick = {
                                    pending?.file?.delete()
                                    videos = if (existing != null) videos + (kind to PendingVideo(null)) else videos - kind
                                }, enabled = !busy && !saving) { Text(tr("Quitar")) }
                                if (canvas && file != null) Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(tr("Mostrar"), Modifier.weight(1f), color = scheme.onSurface, fontSize = 13.sp)
                                    PulsarSwitch(!hidden, { hidden = !it })
                                }
                            }
                        }
                    }
                }
                Text(
                    tr("Los cambios se guardan en PulsarRM+. El archivo de audio original no se modifica."),
                    fontSize = 12.sp, color = scheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 16.dp)
                )
            }
        }
    }

    fullscreen?.let { file ->
        Dialog(onDismissRequest = { fullscreen = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black).clickable { fullscreen = null }, contentAlignment = Alignment.Center) {
                LoopingVideo(uri = Uri.fromFile(file), sourceKey = file.path + file.lastModified(), playing = true, modifier = Modifier.fillMaxSize(), releaseInBackground = true, onError = {})
                Icon(PulsarIcons.Close, tr("Cerrar"), Modifier.align(Alignment.TopEnd).padding(24.dp), tint = Color.White)
            }
        }
    }
}

private fun sizeLabel(file: File?): String {
    val bytes = file?.length() ?: 0L
    return if (bytes >= 1_048_576L) "%.1f MB".format(bytes / 1_048_576.0) else "${bytes / 1024} KB"
}

@Composable
private fun VideoPreview(file: File?, width: Dp, ratio: Float, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.width(width).aspectRatio(ratio).clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = if (file == null) 0.18f else 1f))
            .clickable(enabled = file != null, onClick = onOpen),
        contentAlignment = Alignment.Center
    ) {
        if (file == null) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(PulsarIcons.Videocam, null, Modifier.size(34.dp), tint = scheme.onSurfaceVariant)
            Text(tr("Sin vídeo"), color = scheme.onSurfaceVariant, fontSize = 12.sp)
        } else {
            LoopingVideo(uri = Uri.fromFile(file), sourceKey = file.path + file.lastModified(), playing = true, modifier = Modifier.fillMaxSize(), releaseInBackground = true, onError = {})
            Icon(PulsarIcons.Fullscreen, tr("Ver en pantalla completa"), Modifier.align(Alignment.BottomEnd).padding(8.dp).size(22.dp), tint = Color.White)
        }
    }
}

@Composable
private fun EditorCard(title: String, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(scheme.surface).themedSheen().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(title, color = scheme.primary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
        content()
    }
}

@Composable
private fun EditorField(label: String, value: String, onValueChange: (String) -> Unit, enabled: Boolean, imeAction: ImeAction) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(scheme.onSurface.copy(alpha = 0.07f)).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(label, color = scheme.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        BasicTextField(
            value, onValueChange, Modifier.fillMaxWidth().padding(top = 4.dp).semantics { contentDescription = label },
            enabled = enabled, singleLine = true,
            textStyle = TextStyle(color = scheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
            cursorBrush = SolidColor(scheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = imeAction)
        )
    }
}
