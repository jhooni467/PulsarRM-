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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.pulsarrm.nativeplayer.AnimationPreference
import com.pulsarrm.nativeplayer.ArtSize
import com.pulsarrm.nativeplayer.MusicGroups
import com.pulsarrm.nativeplayer.MusicTrack
import com.pulsarrm.nativeplayer.PlayerViewModel

@Composable
fun OriginalPlayerScreen(
    vm: PlayerViewModel,
    onClose: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenCollection: (String, String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val track = vm.currentTrack
    val accent = scheme.primary
    val onAccent = scheme.onPrimary
    // Canvas: ocupa el hueco de la portada; tocarlo abre el visor independiente a pantalla completa (ver CanvasStage).
    val canvasFile = track?.let { vm.activeCanvasFor(it.id) }
    val canvasStage = rememberCanvasStage(canvasFile != null)
    FullscreenWhileVisible(vm.hideStatusBar)
    BoxWithConstraints(Modifier.fillMaxSize().themedBackground()) {
        PlayerBackdrop(vm, track, Modifier.fillMaxSize())
        CoverBeatLayer(vm, Modifier.fillMaxSize())
        val screenWidth = maxWidth
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize().systemBarsPadding()) {
                BoxWithConstraints(
                    Modifier.weight(0.9f).fillMaxHeight().padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val availableWidth = maxWidth
                    val availableHeight = maxHeight
                    if (canvasFile != null) CanvasCard(vm, canvasStage, track, canvasFile, availableWidth, availableHeight, corner = 24.dp)
                    else Box(Modifier.livingCover(vm)) { OriginalCover(vm, track, minOf(availableWidth, availableHeight)) }
                }
                Column(Modifier.weight(1.1f).fillMaxHeight()) {
                    OriginalHeader(vm, track, onClose, onOpenCollection)
                    Spacer(Modifier.weight(1f))
                    OriginalInfo(track)
                    Spacer(Modifier.height(16.dp))
                    OriginalSeek(vm, accent)
                    Spacer(Modifier.height(8.dp))
                    OriginalControls(vm, accent, onAccent)
                    Spacer(Modifier.height(16.dp))
                    OriginalTools(onOpenLyrics, onOpenQueue, onOpenEqualizer)
                    Spacer(Modifier.height(8.dp))
                }
            }
        } else {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                OriginalHeader(vm, track, onClose, onOpenCollection)
                BoxWithConstraints(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = BiasAlignment(0f, -0.14f)
                ) {
                    val coverWidth = screenWidth * 0.794f
                    val coverHeight = maxHeight
                    if (canvasFile != null) CanvasCard(vm, canvasStage, track, canvasFile, coverWidth, coverHeight, corner = 24.dp)
                    else Box(Modifier.livingCover(vm)) { OriginalCover(vm, track, minOf(coverWidth, coverHeight)) }
                }
                OriginalInfo(track)
                Spacer(Modifier.height(20.dp))
                OriginalSeek(vm, accent)
                Spacer(Modifier.height(12.dp))
                OriginalControls(vm, accent, onAccent)
                Spacer(Modifier.height(21.dp))
                OriginalTools(onOpenLyrics, onOpenQueue, onOpenEqualizer)
                Spacer(Modifier.height(4.dp))
            }
        }
        CanvasFullscreen(vm, canvasStage, canvasFile)
    }
}

@Composable
private fun OriginalHeader(
    vm: PlayerViewModel,
    track: MusicTrack?,
    onClose: () -> Unit,
    onOpenCollection: (String, String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val accent = scheme.primary
    var menuOpen by remember { mutableStateOf(false) }
    // El editor se abre sobre la canción elegida, no sobre la que suene después ni tras recrearse la actividad.
    var editingTrackId by rememberSaveable { mutableStateOf<Long?>(null) }
    editingTrackId?.let { id ->
        vm.trackById(id)?.let { editing -> TrackEditorDialog(vm, editing) { editingTrackId = null } }
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onClose) {
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = tr("Cerrar reproductor"), tint = scheme.onSurfaceVariant)
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = tr("Más opciones"), tint = scheme.onSurfaceVariant)
            }
            PulsarMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                if (track != null) {
                    val favorite = vm.isFavorite(track.id)
                    PulsarMenuItem(
                        if (favorite) tr("Quitar de Me gusta") else tr("Añadir a Me gusta"),
                        if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        { menuOpen = false; vm.toggleFavorite(track.id) },
                        selected = favorite
                    )
                    PulsarMenuItem(
                        tr("Editar información, Canvas y portada"),
                        Icons.Rounded.Edit,
                        { menuOpen = false; editingTrackId = track.id },
                        maxLines = 2
                    )
                    val albumKey = MusicGroups.albumKey(track)
                    if (vm.albumGroup(albumKey) != null) {
                        PulsarMenuItem(tr("Ir al álbum"), Icons.Rounded.Album, { menuOpen = false; onOpenCollection(KIND_ALBUM, albumKey) })
                    }
                    val artistKey = MusicGroups.artistKey(track.artist)
                    if (vm.artistGroup(artistKey) != null) {
                        PulsarMenuItem(tr("Ir al artista"), Icons.Rounded.Person, { menuOpen = false; onOpenCollection(KIND_ARTIST, artistKey) })
                    }
                }
            }
        }
    }
}

@Composable
private fun OriginalCover(vm: PlayerViewModel, track: MusicTrack?, side: Dp) {
    AnimatedContent(
        targetState = track,
        transitionSpec = {
            when (vm.animationPreference) {
                AnimationPreference.OFF -> EnterTransition.None togetherWith ExitTransition.None
                AnimationPreference.REDUCED -> fadeIn(tween(110)) togetherWith fadeOut(tween(90))
                AnimationPreference.FULL -> fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 10 } togetherWith
                    fadeOut(tween(220)) + slideOutVertically(tween(220)) { -it / 12 }
            }
        },
        label = "original-player-cover"
    ) { animatedTrack ->
        CoverWithMotion(
            vm,
            animatedTrack,
            Modifier.size(side).shadow(10.dp, RoundedCornerShape(24.dp), clip = false),
            24.dp,
            ArtSize.LARGE,
            motion = transition.targetState != EnterExitState.PostExit
        )
    }
}

@Composable
private fun OriginalInfo(track: MusicTrack?) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            track?.title ?: "",
            fontSize = 24.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Bold,
            color = scheme.onBackground,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
        Text(
            track?.artist ?: "",
            fontSize = 15.sp,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun OriginalSeek(vm: PlayerViewModel, accent: Color) {
    val scheme = MaterialTheme.colorScheme
    val duration = vm.durationMs.coerceAtLeast(0L)
    val fraction = if (duration > 0) (vm.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
    var drag by remember { mutableStateOf<Float?>(null) }
    val shownMs = ((drag ?: fraction) * duration).toLong()
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        SeekBar(
            fraction = drag ?: fraction,
            onPreview = { drag = it },
            onFinished = { target ->
                vm.seekTo((target * duration).toLong())
                drag = null
            },
            activeColor = accent,
            trackColor = scheme.onBackground.copy(alpha = 0.14f),
            barHeight = 10.dp,
            showThumb = false
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDuration(shownMs), fontSize = 11.sp, color = scheme.onSurfaceVariant)
            Text(formatDuration(duration), fontSize = 11.sp, color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun OriginalControls(vm: PlayerViewModel, accent: Color, onAccent: Color) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = vm::toggleShuffle) {
            Icon(
                Icons.Rounded.Shuffle,
                contentDescription = if (vm.shuffle) tr("Aleatorio activado") else tr("Aleatorio desactivado"),
                tint = if (vm.shuffle) accent else scheme.onSurfaceVariant,
                modifier = Modifier.size(30.dp)
            )
        }
        IconButton(onClick = vm::previous, modifier = Modifier.size(56.dp)) {
            OriginalSkipGlyph(forward = false, color = scheme.onBackground, description = tr("Anterior"))
        }
        Box(
            Modifier.size(68.dp).clip(CircleShape).background(accent)
                .semantics { contentDescription = if (vm.isPlaying) tr("Pausar") else tr("Reproducir") }
                .clickable(onClick = vm::togglePlayPause),
            contentAlignment = Alignment.Center
        ) {
            if (vm.isPlaying) {
                OriginalPauseGlyph(onAccent)
            } else {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = onAccent, modifier = Modifier.size(40.dp))
            }
        }
        IconButton(onClick = vm::next, modifier = Modifier.size(56.dp)) {
            OriginalSkipGlyph(forward = true, color = scheme.onBackground, description = tr("Siguiente"))
        }
        Box(Modifier.size(48.dp)) {
            IconButton(onClick = vm::cycleRepeat) {
                Icon(
                    if (vm.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = when (vm.repeatMode) {
                        Player.REPEAT_MODE_ONE -> tr("Repetir canción")
                        Player.REPEAT_MODE_ALL -> tr("Repetir colección")
                        else -> tr("Repetición desactivada")
                    },
                    tint = if (vm.repeatMode == Player.REPEAT_MODE_OFF) scheme.onSurfaceVariant else accent,
                    modifier = Modifier.size(30.dp)
                )
            }
            if (vm.repeatMode != Player.REPEAT_MODE_OFF) {
                Box(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 2.75.dp)
                        .size(4.5.dp).clip(CircleShape).background(accent)
                )
            }
        }
    }
}

@Composable
private fun OriginalTools(onLyrics: () -> Unit, onQueue: () -> Unit, onEqualizer: () -> Unit) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.5.dp)) {
        OriginalToolButton(tr("Letra"), onLyrics, Modifier.weight(1f)) { OriginalLyricsGlyph(tint) }
        OriginalToolButton(tr("Cola"), onQueue, Modifier.weight(1f)) { OriginalQueueGlyph(tint) }
        OriginalToolButton(tr("Ecualizador"), onEqualizer, Modifier.weight(1f)) { OriginalEqualizerGlyph(tint) }
    }
}

@Composable
private fun OriginalToolButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.height(36.5.dp).clip(RoundedCornerShape(14.dp))
            .background(scheme.onBackground.copy(alpha = 0.08f))
            .clickable(onClick = onClick).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(Modifier.width(8.75.dp))
        Text(label, color = scheme.onSurfaceVariant, fontSize = 11.5.sp, maxLines = 1, softWrap = false)
    }
}

private fun DrawScope.glyphLine(color: Color, y: Float, widthDp: Float, strokeDp: Float = 1.25f) {
    val sw = strokeDp.dp.toPx()
    drawLine(
        color = color,
        start = Offset(sw / 2f, y.dp.toPx()),
        end = Offset(widthDp.dp.toPx() - sw / 2f, y.dp.toPx()),
        strokeWidth = sw,
        cap = StrokeCap.Round
    )
}

@Composable
private fun OriginalLyricsGlyph(tint: Color) {
    Canvas(Modifier.size(width = 10.dp, height = 10.dp)) {
        glyphLine(tint, 0.6f, 9.5f)
        glyphLine(tint, 3.4f, 7f)
        glyphLine(tint, 6.2f, 10f)
        glyphLine(tint, 9.0f, 5f)
    }
}

@Composable
private fun OriginalQueueGlyph(tint: Color) {
    Canvas(Modifier.size(width = 12.5.dp, height = 7.5.dp)) {
        glyphLine(tint, 0.6f, 8.5f)
        glyphLine(tint, 3.75f, 8.5f)
        glyphLine(tint, 6.9f, 5.5f)
        val triangle = Path().apply {
            moveTo(9.2f.dp.toPx(), 2.4f.dp.toPx())
            lineTo(12.4f.dp.toPx(), 5.0f.dp.toPx())
            lineTo(9.2f.dp.toPx(), 7.4f.dp.toPx())
            close()
        }
        drawPath(triangle, tint)
    }
}

@Composable
private fun OriginalEqualizerGlyph(tint: Color) {
    Canvas(Modifier.size(width = 12.dp, height = 12.5.dp)) {
        val sw = 1.25.dp.toPx()
        val xs = floatArrayOf(1.4f, 6f, 10.6f)
        val knobY = floatArrayOf(4.5f, 8f, 3f)
        for (i in xs.indices) {
            drawLine(
                tint,
                Offset(xs[i].dp.toPx(), 0.6f.dp.toPx()),
                Offset(xs[i].dp.toPx(), 11.9f.dp.toPx()),
                strokeWidth = sw,
                cap = StrokeCap.Round
            )
            drawCircle(tint, radius = 1.9f.dp.toPx(), center = Offset(xs[i].dp.toPx(), knobY[i].dp.toPx()))
        }
    }
}

@Composable
private fun OriginalSkipGlyph(forward: Boolean, color: Color, description: String) {
    Canvas(Modifier.size(width = 21.5.dp, height = 17.dp).semantics { contentDescription = description }) {
        val w = size.width
        val h = size.height
        val barW = 3.dp.toPx()
        drawRoundRect(
            color,
            topLeft = Offset(if (forward) w - barW else 0f, 0f),
            size = Size(barW, h),
            cornerRadius = CornerRadius(1.5.dp.toPx())
        )
        val j = 1.dp.toPx()
        val tip = 8.dp.toPx() + j
        val base = w - j
        fun px(v: Float) = if (forward) w - v else v
        val triangle = Path().apply {
            moveTo(px(tip), h / 2f)
            lineTo(px(base), j)
            lineTo(px(base), h - j)
            close()
        }
        drawPath(triangle, color)
        drawPath(triangle, color, style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round))
    }
}

@Composable
private fun OriginalPauseGlyph(color: Color) {
    Canvas(Modifier.size(width = 18.7.dp, height = 22.5.dp)) {
        val barW = 6.5.dp.toPx()
        val radius = CornerRadius(2.5.dp.toPx())
        drawRoundRect(color, Offset(0f, 0f), Size(barW, size.height), radius)
        drawRoundRect(color, Offset(size.width - barW, 0f), Size(barW, size.height), radius)
    }
}
