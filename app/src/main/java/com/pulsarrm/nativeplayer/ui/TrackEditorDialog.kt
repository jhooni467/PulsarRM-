package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import com.pulsarrm.nativeplayer.MotionMediaKind
import androidx.compose.material3.Switch
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pulsarrm.nativeplayer.ArtSize
import com.pulsarrm.nativeplayer.CoverEdit
import com.pulsarrm.nativeplayer.MusicGroups
import com.pulsarrm.nativeplayer.MusicTrack
import com.pulsarrm.nativeplayer.PlayerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Editor de información de la canción en reproducción: portada, nombre, artista y álbum.
 * Los cambios se guardan como metadatos propios de PulsarRM+; el archivo de audio no se modifica.
 */
@Composable
fun TrackEditorDialog(vm: PlayerViewModel, track: MusicTrack, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current

    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) {
        mutableStateOf(if (track.artist == MusicGroups.UNKNOWN_ARTIST) "" else track.artist)
    }
    var album by remember(track.id) {
        mutableStateOf(if (track.album == MusicGroups.UNKNOWN_ALBUM) "" else track.album)
    }
    var cover by remember(track.id) { mutableStateOf<CoverEdit>(CoverEdit.Keep) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            cover = CoverEdit.Replace(uri)
            error = null
        }
    }

    // Vista previa: la portada actual, la elegida o ninguna si se quitó.
    val currentArt = rememberArtwork(track, ArtSize.MEDIUM)
    var picked by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    val pendingCover = cover
    LaunchedEffect(pendingCover) {
        picked = if (pendingCover is CoverEdit.Replace) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val options = BitmapFactory.Options().apply { inSampleSize = 4 }
                    context.contentResolver.openInputStream(pendingCover.uri)?.use {
                        BitmapFactory.decodeStream(it, null, options)
                    }?.asImageBitmap()
                }.getOrNull()
            }
        } else null
    }
    val previewImage = when (pendingCover) {
        is CoverEdit.Replace -> picked
        CoverEdit.Remove -> null
        CoverEdit.Keep -> currentArt?.bitmap?.asImageBitmap()
    }
    val hasCover = previewImage != null || pendingCover is CoverEdit.Replace

    val changed = title.trim() != track.title ||
        artist.trim() != (if (track.artist == MusicGroups.UNKNOWN_ARTIST) "" else track.artist) ||
        album.trim() != (if (track.album == MusicGroups.UNKNOWN_ALBUM) "" else track.album) ||
        cover !is CoverEdit.Keep
    val canSave = !saving && changed && title.isNotBlank()

    Dialog(
        onDismissRequest = { if (!saving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .widthIn(max = 460.dp)
                .heightIn(max = 640.dp),
            shape = RoundedCornerShape(28.dp),
            color = scheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 20.dp)
            ) {
                Text(
                    tr("Editar información"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface
                )
                Spacer(Modifier.height(16.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(104.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(scheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        if (previewImage != null) {
                            Image(
                                bitmap = previewImage,
                                contentDescription = tr("Portada"),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(104.dp)
                            )
                        } else {
                            Icon(
                                Icons.Rounded.AddPhotoAlternate,
                                contentDescription = tr("Sin portada"),
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                    Column(Modifier.padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick = { picker.launch("image/*") }, enabled = !saving) {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text(if (hasCover) tr("Cambiar portada") else tr("Elegir portada"))
                        }
                        TextButton(
                            onClick = { cover = CoverEdit.Remove },
                            enabled = !saving && hasCover
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text(tr("Quitar portada"))
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                EditorField(tr("Nombre de la canción"), title, { title = it; error = null }, !saving, ImeAction.Next)
                Spacer(Modifier.height(10.dp))
                EditorField(tr("Artista"), artist, { artist = it }, !saving, ImeAction.Next)
                Spacer(Modifier.height(10.dp))
                EditorField(tr("Álbum"), album, { album = it }, !saving, ImeAction.Done)

                Spacer(Modifier.height(18.dp))
                MotionMediaSection(vm, track)

                Spacer(Modifier.height(12.dp))
                Text(
                    tr("Los cambios se guardan en PulsarRM+. El archivo de audio original no se modifica."),
                    fontSize = 12.sp,
                    color = scheme.onSurfaceVariant
                )
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, fontSize = 13.sp, color = scheme.error)
                }

                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss, enabled = !saving) { Text(tr("Cancelar")) }
                    Spacer(Modifier.size(8.dp))
                    Button(
                        enabled = canSave,
                        onClick = {
                            saving = true
                            error = null
                            vm.saveTrackMetadata(track, title, artist, album, cover) { ok, message ->
                                saving = false
                                if (ok) onDismiss() else error = message ?: tr("No se pudieron guardar los cambios.")
                            }
                        }
                    ) { Text(if (saving) tr("Guardando…") else tr("Guardar")) }
                }
            }
        }
    }
}

@Composable
private fun EditorField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    imeAction: ImeAction
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = imeAction),
        modifier = Modifier.fillMaxWidth()
    )
}

/**
 * Canvas y portada animada de la canción: se aplican al elegir el vídeo, sin pasar por «Guardar».
 *
 * La canción y el tipo de vídeo se anotan en el momento de abrir el selector (y se conservan si la actividad se
 * recrea mientras está abierto). Así el archivo nunca acaba en otra canción —por ejemplo si la reproducción pasa a
 * la siguiente— ni se guarda como Canvas cuando se eligió portada animada.
 */
@Composable
private fun MotionMediaSection(vm: PlayerViewModel, track: MusicTrack) {
    val scheme = MaterialTheme.colorScheme
    var message by remember(track.id) { mutableStateOf<String?>(null) }
    var busy by remember(track.id) { mutableStateOf(false) }
    var pendingKindPrefix by rememberSaveable { mutableStateOf(MotionMediaKind.CANVAS.prefix) }
    var pendingTrackId by rememberSaveable { mutableStateOf(track.id) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val kind = MotionMediaKind.values().firstOrNull { it.prefix == pendingKindPrefix }
        if (uri != null && kind != null) {
            busy = true
            message = tr("Guardando…")
            vm.importMotionMedia(kind, pendingTrackId, uri) {
                busy = false
                message = it
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr("Canvas y portada animada"), fontWeight = FontWeight.Bold, color = scheme.primary)
        Text(
            tr("Vídeos cortos en bucle y sin sonido, guardados solo en tu teléfono. Acepta los formatos habituales ") +
                tr("(hasta 200 MB). No admite GIF ni WebP animado."),
            fontSize = 12.sp,
            color = scheme.onSurfaceVariant
        )
        MotionMediaKind.values().forEach { kind ->
            val existing = vm.motionMediaFor(kind, track.id)
            val unplayable = existing != null && vm.isMotionMediaUnplayable(existing)
            // Canvas y portadas animadas siempre están activos; solo el Canvas se puede ocultar canción a canción.
            val canHide = kind == MotionMediaKind.CANVAS
            val hidden = canHide && vm.isCanvasHidden(track.id)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(kind.label, color = scheme.onSurface, fontWeight = FontWeight.Medium)
                        Text(
                            if (kind == MotionMediaKind.CANVAS) tr("Vídeo vertical en lugar de la portada; tócalo para verlo a pantalla completa.")
                            else tr("Vídeo corto en bucle en lugar de la portada."),
                            fontSize = 11.sp,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    // Dejar de mostrar el Canvas de ESTA canción sin borrar el vídeo (no es un ajuste global).
                    if (canHide && existing != null) {
                        Switch(
                            checked = !hidden,
                            onCheckedChange = { show -> vm.setCanvasHidden(track.id, !show) }
                        )
                    }
                }
                Text(
                    when {
                        existing == null -> tr("Sin vídeo para esta canción")
                        unplayable -> tr("Guardado, pero este dispositivo no puede reproducirlo")
                        hidden -> tr("Guardado ({0} KB) · oculto en esta canción", existing.length() / 1024)
                        else -> tr("Guardado ({0} KB)", existing.length() / 1024)
                    },
                    fontSize = 11.sp,
                    color = if (unplayable) scheme.error else scheme.onSurfaceVariant
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        enabled = !busy,
                        onClick = {
                            pendingKindPrefix = kind.prefix
                            pendingTrackId = track.id
                            picker.launch(arrayOf("video/*", "application/octet-stream"))
                        }
                    ) { Text(if (existing != null) tr("Cambiar") else tr("Agregar")) }
                    if (existing != null) {
                        TextButton(
                            enabled = !busy,
                            onClick = {
                                // Solo se borra el vídeo: la canción y sus metadatos no se tocan.
                                val removed = vm.removeMotionMedia(kind, track.id)
                                message = if (removed) {
                                    if (kind == MotionMediaKind.CANVAS) tr("Canvas quitado. Esta canción vuelve a mostrar su portada.")
                                    else tr("Portada animada quitada. Se usa la portada estática.")
                                } else {
                                    tr("No se pudo borrar el archivo de {0}. Inténtalo de nuevo.", kind.label)
                                }
                            }
                        ) { Text(tr("Quitar")) }
                    }
                }
            }
        }
        message?.let { Text(it, fontSize = 12.sp, color = scheme.primary) }
    }
}
