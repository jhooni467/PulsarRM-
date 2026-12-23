package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.pulsarrm.nativeplayer.AnimationPreference
import com.pulsarrm.nativeplayer.ArtSize
import com.pulsarrm.nativeplayer.MusicTrack
import com.pulsarrm.nativeplayer.MusicGroups
import com.pulsarrm.nativeplayer.PlayerViewModel

@Composable
fun PlayerScreen(
    vm: PlayerViewModel,
    onClose: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenCollection: (String, String) -> Unit = { _, _ -> }
) {
    val scheme = MaterialTheme.colorScheme
    val isLightTheme = scheme.background.luminance() > 0.5f
    val track = vm.currentTrack
    val accent = scheme.primary
    val onAccent = if (LocalDynamicColors.current) scheme.onPrimary
        else if (accent.luminance() > 0.5f) Color.Black else Color.White
    val topTint = lerp(scheme.background, accent, if (isLightTheme) 0.22f else 0.35f)
    // Canvas: ocupa el hueco de la portada; tocarlo abre el visor independiente a pantalla completa (ver CanvasStage).
    val canvasFile = track?.let { vm.activeCanvasFor(it.id) }
    val canvasStage = rememberCanvasStage(canvasFile != null)
    FullscreenWhileVisible(vm.hideStatusBar)
    // El editor se abre sobre la canción elegida, no sobre la que suene después ni tras recrearse la actividad.
    var editingTrackId by rememberSaveable { mutableStateOf<Long?>(null) }
    editingTrackId?.let { id ->
        vm.trackById(id)?.let { editing -> TrackEditorDialog(vm, editing) { editingTrackId = null } }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().themedBackground().background(
            if (LocalVisualEffects.current) Brush.verticalGradient(listOf(topTint.copy(alpha = 0.6f), Color.Transparent))
            else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
        )
    ) {
        PlayerBackdrop(vm, track, Modifier.fillMaxSize())
        CoverBeatLayer(vm, Modifier.fillMaxSize())
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp)) {
                BoxWithConstraints(
                    Modifier.weight(1f).fillMaxHeight().padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val availableWidth = maxWidth
                    val availableHeight = maxHeight
                    if (canvasFile != null) CanvasCard(vm, canvasStage, track, canvasFile, availableWidth, availableHeight, corner = 36.dp)
                    else Box(Modifier.livingCover(vm)) { NativeCover(vm, track, minOf(availableWidth, availableHeight), accent) }
                }
                Spacer(Modifier.size(20.dp))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    NativeHeader(track, onClose, onEdit = { editingTrackId = track?.id })
                    Spacer(Modifier.weight(1f))
                    NativeInfo(vm, track, accent, onOpenCollection)
                    Spacer(Modifier.height(6.dp))
                    NativeSeek(vm, accent)
                    Spacer(Modifier.height(8.dp))
                    NativeControls(vm, accent, onAccent)
                    Spacer(Modifier.height(10.dp))
                    NativeTools(onOpenLyrics, onOpenQueue, onOpenEqualizer)
                    Spacer(Modifier.height(8.dp))
                }
            }
        } else {
            Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp)) {
                NativeHeader(track, onClose, onEdit = { editingTrackId = track?.id })
                BoxWithConstraints(
                    Modifier.weight(1f).fillMaxWidth().padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val availableWidth = maxWidth
                    val availableHeight = maxHeight
                    if (canvasFile != null) CanvasCard(vm, canvasStage, track, canvasFile, availableWidth, availableHeight, corner = 36.dp)
                    else Box(Modifier.livingCover(vm)) { NativeCover(vm, track, minOf(availableWidth, availableHeight), accent) }
                }
                NativeInfo(vm, track, accent, onOpenCollection)
                Spacer(Modifier.height(6.dp))
                NativeSeek(vm, accent)
                Spacer(Modifier.height(10.dp))
                NativeControls(vm, accent, onAccent)
                Spacer(Modifier.height(14.dp))
                NativeTools(onOpenLyrics, onOpenQueue, onOpenEqualizer)
                Spacer(Modifier.height(12.dp))
            }
        }
        CanvasFullscreen(vm, canvasStage, canvasFile)
    }
}

@Composable
private fun NativeHeader(track: MusicTrack?, onClose: () -> Unit, onEdit: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) {
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = tr("Cerrar reproductor"), tint = scheme.onBackground, modifier = Modifier.size(32.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text("REPRODUCIENDO", fontSize = 11.sp, letterSpacing = 2.sp, color = scheme.onSurfaceVariant, maxLines = 1)
            Text(
                track?.album ?: "",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onEdit, enabled = track != null) {
            Icon(Icons.Rounded.Edit, contentDescription = tr("Editar información de la canción"), tint = scheme.onBackground)
        }
    }
}

@Composable
private fun NativeCover(vm: PlayerViewModel, track: MusicTrack?, side: Dp, accent: Color) {
    AnimatedContent(
        targetState = track,
        transitionSpec = {
            when (vm.animationPreference) {
                AnimationPreference.OFF -> EnterTransition.None togetherWith ExitTransition.None
                AnimationPreference.REDUCED -> fadeIn(tween(110)) + slideInVertically(tween(110)) { it / 10 } togetherWith
                    fadeOut(tween(90)) + slideOutVertically(tween(90)) { -it / 12 }
                AnimationPreference.FULL -> fadeIn(tween(280)) + slideInVertically(tween(280)) { it / 8 } togetherWith
                    fadeOut(tween(210)) + slideOutVertically(tween(210)) { -it / 10 }
            }
        },
        label = "player-cover-transition"
    ) { animatedTrack ->
        CoverWithMotion(
            vm,
            animatedTrack,
            Modifier.size(side).shadow(14.dp, RoundedCornerShape(36.dp), clip = false),
            36.dp,
            ArtSize.LARGE,
            // El contenido que sale de escena no decodifica vídeo: evita dos decodificadores a la vez.
            motion = transition.targetState != EnterExitState.PostExit
        )
    }
}

@Composable
private fun NativeInfo(
    vm: PlayerViewModel,
    track: MusicTrack?,
    accent: Color,
    onOpenCollection: (String, String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val liked = track != null && vm.isFavorite(track.id)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(
            targetState = track,
            modifier = Modifier.weight(1f),
            transitionSpec = {
                when (vm.animationPreference) {
                    AnimationPreference.OFF -> EnterTransition.None togetherWith ExitTransition.None
                    AnimationPreference.REDUCED -> fadeIn(tween(100)) + slideInVertically(tween(100)) { it / 4 } togetherWith
                        fadeOut(tween(80)) + slideOutVertically(tween(80)) { -it / 5 }
                    AnimationPreference.FULL -> fadeIn(tween(240)) + slideInVertically(tween(240)) { it / 3 } togetherWith
                        fadeOut(tween(180)) + slideOutVertically(tween(180)) { -it / 4 }
                }
            },
            label = "player-metadata-transition"
        ) { animatedTrack ->
            Column(Modifier.fillMaxWidth()) {
                Text(
                    animatedTrack?.title ?: "",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = scheme.onBackground,
                    textAlign = TextAlign.Start,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(2.dp))
                // El artista es pulsable y abre su perfil; no afecta a la reproducción.
                ArtistNames(
                    animatedTrack?.artist ?: "",
                    modifier = Modifier.fillMaxWidth(),
                    onOpenArtist = { name -> onOpenCollection(KIND_ARTIST, MusicGroups.artistKey(name)) },
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
        IconButton(onClick = { track?.let { vm.toggleFavorite(it.id) } }) {
            Icon(
                if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = if (liked) tr("Quitar de Me gusta") else tr("Añadir a Me gusta"),
                tint = if (liked) accent else scheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun NativeSeek(vm: PlayerViewModel, accent: Color) {
    val scheme = MaterialTheme.colorScheme
    val duration = vm.durationMs.coerceAtLeast(0L)
    val fraction = if (duration > 0) (vm.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
    var drag by remember { mutableStateOf<Float?>(null) }
    val shownMs = ((drag ?: fraction) * duration).toLong()
    SeekBar(
        fraction = drag ?: fraction,
        onPreview = { drag = it },
        onFinished = { target ->
            vm.seekTo((target * duration).toLong())
            drag = null
        },
        activeColor = accent,
        trackColor = scheme.onBackground.copy(alpha = 0.15f)
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(formatDuration(shownMs), fontSize = 12.sp, color = scheme.onSurfaceVariant)
        Text(formatDuration(duration), fontSize = 12.sp, color = scheme.onSurfaceVariant)
    }
}

@Composable
private fun NativeControls(vm: PlayerViewModel, accent: Color, onAccent: Color) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        color = scheme.surfaceContainerHigh.copy(alpha = 0.92f)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = vm::toggleShuffle) {
                Icon(
                    Icons.Rounded.Shuffle,
                    contentDescription = if (vm.shuffle) tr("Aleatorio activado") else tr("Aleatorio desactivado"),
                    tint = if (vm.shuffle) accent else scheme.onSurfaceVariant
                )
            }
            IconButton(onClick = vm::previous, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = tr("Anterior"), tint = scheme.onBackground, modifier = Modifier.size(32.dp))
            }
            Box(
                Modifier.size(72.dp).clip(RoundedCornerShape(26.dp)).background(accent).clickable(onClick = vm::togglePlayPause),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (vm.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (vm.isPlaying) tr("Pausar") else tr("Reproducir"),
                    tint = onAccent,
                    modifier = Modifier.size(40.dp)
                )
            }
            IconButton(onClick = vm::next, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.SkipNext, contentDescription = tr("Siguiente"), tint = scheme.onBackground, modifier = Modifier.size(32.dp))
            }
            IconButton(onClick = vm::cycleRepeat) {
                Icon(
                    if (vm.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = tr("Repetir"),
                    tint = if (vm.repeatMode == Player.REPEAT_MODE_OFF) scheme.onSurfaceVariant else accent
                )
            }
        }
    }
}

@Composable
private fun NativeTools(onLyrics: () -> Unit, onQueue: () -> Unit, onEqualizer: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        NativeToolTile(tr("Letra"), Icons.Rounded.TextFields, onLyrics, Modifier.weight(1f))
        NativeToolTile(tr("Cola"), Icons.AutoMirrored.Rounded.QueueMusic, onQueue, Modifier.weight(1f))
        NativeToolTile(tr("Ecualizador"), Icons.Rounded.Tune, onEqualizer, Modifier.weight(1f))
    }
}

@Composable
private fun NativeToolTile(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier.clip(RoundedCornerShape(22.dp)).background(scheme.surfaceContainerHigh.copy(alpha = 0.92f))
            .clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            color = scheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            softWrap = false
        )
    }
}
