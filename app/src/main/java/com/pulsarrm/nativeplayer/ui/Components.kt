package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsarrm.nativeplayer.AnimationPreference
import com.pulsarrm.nativeplayer.Artwork
import com.pulsarrm.nativeplayer.ArtworkLoader
import com.pulsarrm.nativeplayer.ArtSize
import com.pulsarrm.nativeplayer.experience.VinylExperience
import com.pulsarrm.nativeplayer.MusicTrack
import com.pulsarrm.nativeplayer.PlayerViewModel
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.State
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import com.pulsarrm.nativeplayer.MusicGroups

fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

/** Logo de Pulsar: estrella de cuatro puntas dibujada a mano (no es un emoji ni un icono genérico). */
@Composable
fun PulsarStar(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.5f, 0f)
            cubicTo(w * 0.533f, h * 0.3f, w * 0.7f, h * 0.467f, w, h * 0.5f)
            cubicTo(w * 0.7f, h * 0.533f, w * 0.533f, h * 0.7f, w * 0.5f, h)
            cubicTo(w * 0.467f, h * 0.7f, w * 0.3f, h * 0.533f, 0f, h * 0.5f)
            cubicTo(w * 0.3f, h * 0.467f, w * 0.467f, h * 0.3f, w * 0.5f, 0f)
            close()
        }
        drawPath(path, color)
    }
}

@Composable
fun rememberArtwork(track: MusicTrack?, size: ArtSize = ArtSize.MEDIUM): Artwork? {
    val context = LocalContext.current.applicationContext
    val artRevision = ArtworkLoader.revision
    var art by remember(track?.id, size, artRevision) {
        mutableStateOf(track?.let { ArtworkLoader.peekBest(it.id, size) })
    }
    LaunchedEffect(track?.id, size, artRevision) {
        // En listas pequeñas se espera 45 ms: un desplazamiento rápido puede cancelar la fila antes de decodificar.
        if (track != null && size == ArtSize.SMALL && ArtworkLoader.peek(track.id, size) == null) delay(45)
        art = if (track != null) ArtworkLoader.load(context, track, size) else null
    }
    return art
}

/** Portada de la canción, o la portada predeterminada de Pulsar (minimalista, usa los colores del tema). */
@Composable
fun Cover(track: MusicTrack?, modifier: Modifier = Modifier, corner: Dp = 12.dp, size: ArtSize = ArtSize.MEDIUM) {
    val art = rememberArtwork(track, size)
    val image = remember(art) { art?.bitmap?.asImageBitmap() }
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier
            .clip(RoundedCornerShape(corner))
            .background(Brush.radialGradient(listOf(scheme.primary.copy(alpha = 0.22f), scheme.surfaceVariant))),
        contentAlignment = Alignment.Center
    ) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            PulsarStar(
                modifier = Modifier.fillMaxSize(0.38f),
                color = scheme.onSurfaceVariant.copy(alpha = 0.24f)
            )
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier
    )
}

@Composable
fun PillChip(text: String, selected: Boolean, onClick: () -> Unit, icon: ImageVector? = null) {
    val scheme = MaterialTheme.colorScheme
    val background = if (selected) scheme.primary else scheme.surfaceContainerHigh
    val content = if (selected) scheme.onPrimary else scheme.onSurfaceVariant
    Row(
        Modifier
            .clip(CircleShape)
            .background(background)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = content, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

/** Indicador de reproducción: barras de ecualizador. Animadas solo mientras suena; estáticas en pausa. */
/** «Gradientes y efectos» de Ajustes: cuando es false se usan fondos planos, sin portada difuminada ni degradados. */
val LocalVisualEffects = androidx.compose.runtime.compositionLocalOf { true }

@Composable
fun NowPlayingIndicator(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary
) {
    val pausedHeights = remember { listOf(0.38f, 0.66f, 0.5f, 0.3f) }
    val bars: List<State<Float>> = if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "now-playing-bars")
        listOf(430, 590, 500, 660).mapIndexed { index, duration ->
            transition.animateFloat(
                initialValue = 0.22f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(duration, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                    initialStartOffset = StartOffset(index * 120)
                ),
                label = "now-playing-bar-$index"
            )
        }
    } else {
        remember { pausedHeights.map { mutableStateOf(it) } }
    }
    Canvas(modifier.size(width = 18.dp, height = 16.dp)) {
        val count = bars.size
        val gap = size.width * 0.12f
        val barWidth = (size.width - gap * (count - 1)) / count
        bars.forEachIndexed { index, state ->
            val height = size.height * state.value.coerceIn(0.1f, 1f)
            drawRoundRect(
                color = color,
                topLeft = Offset(index * (barWidth + gap), size.height - height),
                size = Size(barWidth, height),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

/**
 * Nombre(s) del artista. Con [onOpenArtist] cada intérprete es un elemento pulsable (abre su perfil) y no
 * propaga el toque a la fila, así que no inicia la reproducción. Los artistas desconocidos se muestran como texto.
 */
@Composable
fun ArtistNames(
    artist: String,
    modifier: Modifier = Modifier,
    onOpenArtist: ((String) -> Unit)? = null,
    style: TextStyle = MaterialTheme.typography.bodySmall,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    linkColor: Color? = null
) {
    val scheme = MaterialTheme.colorScheme
    val names = remember(artist, MusicGroups.knownArtistKeys) { MusicGroups.splitArtists(artist) }
    if (onOpenArtist == null || names.isEmpty() || artist.isBlank() || artist == MusicGroups.UNKNOWN_ARTIST) {
        Text(artist, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
        return
    }
    val shownLinkColor = linkColor ?: lerp(color, scheme.primary, 0.5f)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        names.forEachIndexed { index, name ->
            if (index > 0) Text(", ", style = style, color = color, maxLines = 1)
            Text(
                name,
                style = style,
                color = shownLinkColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClickLabel = tr("Abrir perfil de {0}", name)) { onOpenArtist(name) }
                    .padding(vertical = 3.dp)
            )
        }
    }
}

@Composable
fun TrackRow(
    track: MusicTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onRemoveFromLibrary: (() -> Unit)? = null,
    onOpenArtist: ((String) -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val scheme = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }
    val highlight by animateColorAsState(
        if (isCurrent) scheme.primary.copy(alpha = 0.10f) else Color.Transparent,
        tween(220),
        label = "track-row-highlight"
    )
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(highlight)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Cover(track, Modifier.size(52.dp), 12.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (isCurrent) scheme.primary else scheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtistNames(track.artist, Modifier.weight(1f, fill = false), onOpenArtist)
                Text(
                    " · " + formatDuration(track.duration),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        // Reproduciendo: animado · en pausa: estático · sin canción activa: no se muestra.
        if (isCurrent) {
            NowPlayingIndicator(isPlaying, Modifier.padding(horizontal = 8.dp))
        }
        if (trailing != null) {
            trailing()
        } else if (onPlayNext != null || onAddToQueue != null || onToggleFavorite != null || onRemoveFromLibrary != null || onOpenArtist != null) {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = tr("Más opciones"), tint = scheme.onSurfaceVariant)
                }
                PulsarMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (onPlayNext != null) {
                        PulsarMenuItem(tr("Reproducir a continuación"), Icons.AutoMirrored.Rounded.PlaylistPlay, { menuOpen = false; onPlayNext() })
                    }
                    if (onAddToQueue != null) {
                        PulsarMenuItem(tr("Añadir a la cola"), Icons.AutoMirrored.Rounded.QueueMusic, { menuOpen = false; onAddToQueue() })
                    }
                    if (onToggleFavorite != null) {
                        PulsarMenuItem(
                            if (isFavorite) tr("Quitar de Me gusta") else tr("Añadir a Me gusta"),
                            if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            { menuOpen = false; onToggleFavorite() },
                            selected = isFavorite
                        )
                    }
                    val primaryArtist = MusicGroups.splitArtists(track.artist).firstOrNull()
                    if (onOpenArtist != null && !primaryArtist.isNullOrBlank() && track.artist != MusicGroups.UNKNOWN_ARTIST) {
                        PulsarMenuItem(tr("Ir al artista"), Icons.Rounded.Person, { menuOpen = false; onOpenArtist(primaryArtist) })
                    }
                    if (onRemoveFromLibrary != null) {
                        PulsarMenuDivider()
                        PulsarMenuItem(tr("Quitar de la biblioteca"), Icons.Rounded.RemoveCircleOutline, { menuOpen = false; onRemoveFromLibrary() }, destructive = true)
                    }
                }
            }
        }
    }
}

@Composable
fun MiniPlayer(vm: PlayerViewModel, onOpen: () -> Unit) {
    val track = vm.currentTrack ?: return
    val scheme = MaterialTheme.colorScheme
    val art = rememberArtwork(track, ArtSize.SMALL)
    val motionDuration = when (vm.animationPreference) {
        AnimationPreference.FULL -> 260
        AnimationPreference.REDUCED -> 110
        AnimationPreference.OFF -> 0
    }
    val accentTarget = if (LocalDynamicColors.current) scheme.primary
        else if (vm.albumColorExtraction && !vm.visualsLocked) art?.accent?.let { Color(it) } ?: scheme.primary else scheme.primary
    val isGlassy = vm.miniPlayerStyle == "glassy" && !vm.visualsLocked
    val accent by animateColorAsState(
        targetValue = accentTarget,
        animationSpec = tween(motionDuration),
        label = "mini-player-accent"
    )
    val fractionTarget = if (vm.durationMs > 0) {
        (vm.positionMs.toFloat() / vm.durationMs).coerceIn(0f, 1f)
    } else 0f
    val fraction by animateFloatAsState(
        targetValue = fractionTarget,
        animationSpec = tween(if (vm.animationPreference == AnimationPreference.OFF) 0 else 220),
        label = "mini-player-progress"
    )

    Surface(
        color = if (isGlassy) Color.Transparent else scheme.surface,
        shape = RoundedCornerShape(28.dp),
        shadowElevation = if (isGlassy) 12.dp else 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp)
            .border(
                1.dp,
                if (isGlassy) accent.copy(alpha = 0.28f) else scheme.outline.copy(alpha = 0.22f),
                RoundedCornerShape(28.dp)
            )
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClick = onOpen)
    ) {
        Column(
            Modifier.background(
                if (isGlassy) {
                    Brush.horizontalGradient(
                        listOf(accent.copy(alpha = 0.18f), scheme.surface.copy(alpha = 0.94f), scheme.surface.copy(alpha = 0.98f))
                    )
                } else {
                    Brush.horizontalGradient(listOf(scheme.surface, scheme.surface))
                }
            )
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 9.dp, end = 7.dp, top = 7.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(
                    targetState = track,
                    transitionSpec = {
                        when (vm.animationPreference) {
                            AnimationPreference.OFF -> EnterTransition.None togetherWith ExitTransition.None
                            AnimationPreference.REDUCED -> fadeIn(tween(100)) + slideInVertically(tween(100)) { it / 8 } togetherWith
                                fadeOut(tween(80)) + slideOutVertically(tween(80)) { -it / 10 }
                            AnimationPreference.FULL -> fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 5 } togetherWith
                                fadeOut(tween(160)) + slideOutVertically(tween(160)) { -it / 7 }
                        }
                    },
                    label = "mini-player-track-transition"
                ) { animatedTrack ->
                    if (vm.experiences.active?.id == VinylExperience.ID) {
                        // Vinyl: la portada es la etiqueta de un disco que gira mientras suena la música.
                        VinylMiniDisc(
                            animatedTrack,
                            vm.isPlaying,
                            vm.experiences.vinyl.palette,
                            vm.experiences.vinyl.rpm,
                            vm.animationPreference != AnimationPreference.OFF
                        )
                    } else {
                        Cover(animatedTrack, Modifier.size(43.dp), 13.dp)
                    }
                }
                Spacer(Modifier.width(10.dp))
                AnimatedContent(
                    targetState = track,
                    modifier = Modifier.weight(1f).padding(end = 4.dp),
                    transitionSpec = {
                        when (vm.animationPreference) {
                            AnimationPreference.OFF -> EnterTransition.None togetherWith ExitTransition.None
                            AnimationPreference.REDUCED -> fadeIn(tween(100)) + slideInVertically(tween(100)) { it / 5 } togetherWith
                                fadeOut(tween(80)) + slideOutVertically(tween(80)) { -it / 7 }
                            AnimationPreference.FULL -> fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 3 } togetherWith
                                fadeOut(tween(160)) + slideOutVertically(tween(160)) { -it / 4 }
                        }
                    },
                    label = "mini-player-metadata-transition"
                ) { animatedTrack ->
                    Column(Modifier.fillMaxWidth()) {
                        Text(
                            animatedTrack.title,
                            color = scheme.onBackground,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            animatedTrack.artist,
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = vm::togglePlayPause) {
                    AnimatedContent(
                        targetState = vm.isPlaying,
                        transitionSpec = {
                            if (vm.animationPreference == AnimationPreference.OFF) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                fadeIn(tween(120)) + slideInVertically(tween(120)) { it / 3 } togetherWith
                                    fadeOut(tween(90)) + slideOutVertically(tween(90)) { -it / 3 }
                            }
                        },
                        label = "mini-player-playback-state"
                    ) { playing ->
                        Icon(
                            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playing) tr("Pausar") else tr("Reproducir"),
                            tint = scheme.onBackground,
                            modifier = Modifier.size(25.dp)
                        )
                    }
                }
                IconButton(onClick = vm::next) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = tr("Siguiente"),
                        tint = scheme.onBackground,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = accent,
                trackColor = Color.Transparent
            )
        }
    }
}

@Composable
fun PermissionCard(onRequest: () -> Unit, onOpenSystemSettings: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Card(
        colors = CardDefaults.cardColors(containerColor = scheme.surface),
        shape = RoundedCornerShape(28.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Rounded.LockOpen, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(36.dp))
            Text(
                tr("Necesito acceso a tu música"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onBackground,
                textAlign = TextAlign.Center
            )
            Text(
                tr("Pulsar RM lee las canciones guardadas en tu teléfono. No sale nada del dispositivo."),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onRequest,
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
            ) { Text(tr("Dar permiso"), fontWeight = FontWeight.Bold) }
            TextButton(onClick = onOpenSystemSettings) {
                Text(tr("Abrir ajustes del sistema"), color = scheme.primary, fontSize = 13.sp)
            }
        }
    }
}
