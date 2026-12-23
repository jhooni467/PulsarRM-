package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.pulsarrm.nativeplayer.AnimationPreference
import com.pulsarrm.nativeplayer.ArtworkLoader
import com.pulsarrm.nativeplayer.CoverSeed
import com.pulsarrm.nativeplayer.MusicTrack
import com.pulsarrm.nativeplayer.PlayerViewModel
import com.pulsarrm.nativeplayer.experience.VinylExperience
import com.pulsarrm.nativeplayer.experience.VinylSettings
import com.pulsarrm.nativeplayer.experience.VinylSpeed
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Reproductor de la experiencia Vinyl: un tocadiscos visto desde arriba en el que el disco es el protagonista.
 *
 * - **Vertical:** disco enorme recortado por el borde izquierdo, brazo arriba a la derecha y, abajo, título, artista,
 *   una línea de progreso y controles discretos.
 * - **Horizontal:** composición propia (no una rotación de la vertical): información y controles a la izquierda y el
 *   tocadiscos completo a la derecha.
 *
 * La composición se decide SOLO por el tamaño real de la ventana. El botón de la esquina (o girar dos dedos) cambia
 * el modo y pide al sistema esa orientación mientras el reproductor está abierto; la actividad declara
 * `configChanges` para orientación y tamaño, así que girar NO la reinicia: no se cierra la pantalla, no se pierde la
 * canción ni se detiene el audio, y el giro del disco y la posición del brazo se conservan. Al cerrar el
 * reproductor se devuelve la orientación al sistema.
 *
 * Todo sale del mismo ViewModel y del mismo motor de audio: reproducir/pausar, anterior/siguiente, progreso, favoritos,
 * cola, letra y ecualizador siguen siendo los reales. Las velocidades del disco solo cambian la animación.
 */
@Composable
fun VinylPlayerScreen(
    vm: PlayerViewModel,
    onClose: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenEqualizer: () -> Unit
) {
    val settings = vm.experiences.vinyl
    val track = vm.currentTrack
    val animated = vm.animationPreference != AnimationPreference.OFF
    FullscreenWhileVisible(vm.hideStatusBar)

    // El giro es el compartido de toda la app: no se reinicia al abrir el reproductor ni al cambiar de canción.
    val spinner = LocalVinylSpinner.current
        ?: rememberVinylSpinner(vm.isPlaying, settings.rpm, animated && LocalVisualEffects.current)

    // Color protagonista de la portada → fondo adaptativo. Se conserva el anterior hasta tener el nuevo.
    val context = LocalContext.current.applicationContext
    var seed by remember { mutableStateOf<CoverSeed?>(track?.let { ArtworkLoader.peekSeed(it.id)?.seed }) }
    LaunchedEffect(track?.id) {
        val current = track
        if (current == null) {
            seed = null
        } else {
            val cached = ArtworkLoader.peekSeed(current.id)
            seed = if (cached != null) cached.seed else ArtworkLoader.seedFor(context, current)
        }
    }
    val scene = rememberVinylScene(settings.palette, seed, settings.adaptiveBackground, animated)

    val duration = vm.durationMs.coerceAtLeast(0L)
    val fraction = if (duration > 0) (vm.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val motion = rememberTonearmMotion(vm.isPlaying, fraction, track?.id, animated)

    val horizontal = settings.horizontal
    VinylOrientationEffect(horizontal)
    val toggleMode by rememberUpdatedState { settings.setHorizontal(!settings.horizontal) }

    var panelOpen by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = panelOpen) { panelOpen = false }

    // Aparición del disco al entrar.
    val appear = remember { Animatable(if (animated) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (animated) appear.animateTo(1f, tween(800, easing = FastOutSlowInEasing))
    }

    val grain = remember {
        val random = kotlin.random.Random(11)
        List(1100) { Offset(random.nextFloat(), random.nextFloat()) }
    }
    val ui = VinylUi(vm, track, scene, settings, spinner, motion, appear) { panelOpen = true }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(scene.top, scene.bottom)))
            .drawBehind {
                // Luz ambiental suave desde arriba a la izquierda, viñeta y un grano de papel casi imperceptible.
                drawRect(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = if (scene.light) 0.45f else 0.09f), Color.Transparent),
                        center = Offset(size.width * 0.15f, size.height * 0.10f),
                        radius = size.maxDimension * 0.9f
                    )
                )
                drawRect(
                    Brush.radialGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = if (scene.light) 0.06f else 0.22f)),
                        center = Offset(size.width * 0.5f, size.height * 0.45f),
                        radius = size.maxDimension * 0.85f
                    )
                )
                drawPoints(
                    grain.map { Offset(it.x * size.width, it.y * size.height) },
                    PointMode.Points,
                    (if (scene.light) Color.Black else Color.White).copy(alpha = 0.045f),
                    1.6f
                )
            }
            .twistToSwitch { toggleMode() }
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding()) {
            if (maxWidth > maxHeight) LandscapeComposition(ui, maxWidth, maxHeight) else PortraitComposition(ui, maxWidth, maxHeight)

            // Dos iconos discretos arriba a la izquierda: cerrar y cambiar de modo.
            Row(Modifier.align(Alignment.TopStart).padding(4.dp)) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = tr("Cerrar reproductor"), tint = scene.text.copy(alpha = 0.8f), modifier = Modifier.size(30.dp))
                }
                IconButton(onClick = { toggleMode() }) {
                    Icon(
                        Icons.Rounded.ScreenRotation,
                        contentDescription = if (horizontal) tr("Cambiar a modo vertical") else tr("Cambiar a modo horizontal"),
                        tint = scene.text.copy(alpha = 0.6f)
                    )
                }
            }

            if (panelOpen) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { panelOpen = false }
                )
            }
            AnimatedVisibility(
                visible = panelOpen,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = fadeIn(tween(200)) + slideInVertically(tween(260)) { it / 3 },
                exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { it / 3 }
            ) {
                VinylPanel(
                    ui,
                    onLyrics = { panelOpen = false; onOpenLyrics() },
                    onQueue = { panelOpen = false; onOpenQueue() },
                    onEqualizer = { panelOpen = false; onOpenEqualizer() },
                    modifier = Modifier.padding(12.dp).widthIn(max = 460.dp).fillMaxWidth()
                )
            }
        }
    }
}

/** Todo lo que necesitan las composiciones, para no repetir una lista larga de parámetros. */
private class VinylUi(
    val vm: PlayerViewModel,
    val track: MusicTrack?,
    val scene: VinylScene,
    val settings: VinylSettings,
    val spinner: VinylSpinner,
    val motion: TonearmMotion,
    val appear: Animatable<Float, AnimationVector1D>,
    val openPanel: () -> Unit
)

// ---------------------------------------------------------------------------------------------------------------
// Orientación
// ---------------------------------------------------------------------------------------------------------------

/**
 * Pide al sistema la orientación del modo elegido mientras el reproductor está abierto y la devuelve al cerrarlo.
 * No reinicia la actividad (el manifiesto declara configChanges): Compose solo recibe el nuevo tamaño.
 */
@Composable
private fun VinylOrientationEffect(horizontal: Boolean) {
    val view = LocalView.current
    val activity = remember(view) {
        generateSequence<Context>(view.context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
    }
    LaunchedEffect(activity, horizontal) {
        activity?.requestedOrientation = if (horizontal) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        }
    }
    DisposableEffect(activity) {
        onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
}

/** Detecta un giro de dos dedos (más de 40°) sin consumir eventos: botones y barras siguen funcionando. */
private fun Modifier.twistToSwitch(onSwitch: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var total = 0f
        var fired = false
        do {
            val event = awaitPointerEvent()
            if (!fired && event.changes.size >= 2) {
                total += event.calculateRotation()
                if (abs(total) > 40f) {
                    fired = true
                    onSwitch()
                }
            }
        } while (event.changes.any { it.pressed })
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Composiciones
// ---------------------------------------------------------------------------------------------------------------

/**
 * Vertical, como la referencia: el disco ocupa ~1,17 veces el ancho y se sale por la izquierda; la etiqueta
 * queda casi entera a la vista; el brazo cuelga del pivote de arriba a la derecha.
 */
@Composable
private fun PortraitComposition(ui: VinylUi, w: Dp, h: Dp) {
    val bottomBlock = 214.dp
    val rMax = (h - bottomBlock - 20.dp) / 2.12f
    val r = minOf(w * 0.585f, rMax, h * 0.36f).coerceAtLeast(80.dp)
    val minCy = r * 1.12f + 18.dp
    val maxCy = h - bottomBlock - r
    val cy = if (maxCy > minCy) minCy + (maxCy - minCy) * 0.4f else minCy
    val cx = w - r * 1.25f - 8.dp

    Box(Modifier.fillMaxSize()) {
        VinylTurntable(
            track = ui.track,
            scene = ui.scene,
            spinner = ui.spinner,
            motion = ui.motion,
            showTonearm = ui.settings.tonearm,
            labelShowsCover = ui.settings.labelShowsCover,
            radius = r,
            center = DpOffset(cx, cy),
            onTapDisc = ui.vm::togglePlayPause,
            modifier = Modifier.fillMaxSize().appearing(ui.appear)
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 26.dp, end = 18.dp, bottom = 8.dp)
                .graphicsLayer { alpha = ui.appear.value }
        ) {
            VinylInfo(ui)
            VinylSeek(ui)
            VinylControls(ui)
        }
    }
}

/** Horizontal: información y controles a la izquierda; tocadiscos completo a la derecha, con el disco grande. */
@Composable
private fun LandscapeComposition(ui: VinylUi, w: Dp, h: Dp) {
    val r = minOf(h * 0.455f, w * 0.62f / 2.4f).coerceAtLeast(60.dp)
    Row(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(start = 28.dp, end = 12.dp, top = 56.dp, bottom = 8.dp)
                .graphicsLayer { alpha = ui.appear.value },
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            VinylInfo(ui)
            Column {
                VinylSeek(ui)
                VinylControls(ui)
            }
        }
        Box(Modifier.width(r * 2.4f).fillMaxHeight()) {
            VinylTurntable(
                track = ui.track,
                scene = ui.scene,
                spinner = ui.spinner,
                motion = ui.motion,
                showTonearm = ui.settings.tonearm,
                labelShowsCover = ui.settings.labelShowsCover,
                radius = r,
                center = DpOffset(r * 1.04f, h / 2f + r * 0.05f),
                onTapDisc = ui.vm::togglePlayPause,
                modifier = Modifier.fillMaxSize().appearing(ui.appear)
            )
        }
    }
}

/** Entrada del tocadiscos: aparece con un fundido y un ligero crecimiento. */
private fun Modifier.appearing(appear: Animatable<Float, AnimationVector1D>): Modifier = graphicsLayer {
    val a = appear.value
    alpha = a
    val s = 0.94f + 0.06f * a
    scaleX = s
    scaleY = s
}

// ---------------------------------------------------------------------------------------------------------------
// Información y controles (secundarios)
// ---------------------------------------------------------------------------------------------------------------

@Composable
private fun VinylInfo(ui: VinylUi) {
    val vm = ui.vm
    val scene = ui.scene
    val track = ui.track
    val liked = track != null && vm.isFavorite(track.id)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Crossfade(targetState = track, modifier = Modifier.weight(1f), animationSpec = tween(380), label = "vinyl-info") { shown ->
            Column {
                Text(
                    shown?.title.orEmpty(),
                    color = scene.text,
                    fontSize = 26.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    shown?.artist.orEmpty(),
                    color = scene.muted,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        IconButton(onClick = { track?.let { vm.toggleFavorite(it.id) } }) {
            Icon(
                if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = if (liked) tr("Quitar de Me gusta") else tr("Añadir a Me gusta"),
                tint = if (liked) scene.accent else scene.muted,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/** Progreso en una línea fina con los tiempos pequeños debajo. Sigue siendo la barra real de búsqueda. */
@Composable
private fun VinylSeek(ui: VinylUi) {
    val vm = ui.vm
    val scene = ui.scene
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
        activeColor = scene.text.copy(alpha = 0.9f),
        trackColor = scene.text.copy(alpha = 0.16f),
        barHeight = 3.dp,
        showThumb = false
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(formatDuration(shownMs), fontSize = 11.sp, color = scene.muted)
        Text(formatDuration(duration), fontSize = 11.sp, color = scene.muted)
    }
}

/** Anterior, reproducir/pausar y siguiente, sin fondos ni pastillas; a la derecha, un acceso al panel. */
@Composable
private fun VinylControls(ui: VinylUi) {
    val vm = ui.vm
    val scene = ui.scene
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        GhostButton(Icons.Rounded.SkipPrevious, tr("Anterior"), scene, vm::previous)
        Box(
            Modifier
                .padding(horizontal = 6.dp)
                .size(54.dp)
                .clip(CircleShape)
                .border(1.2.dp, scene.text.copy(alpha = 0.34f), CircleShape)
                .clickable(onClick = vm::togglePlayPause),
            contentAlignment = Alignment.Center
        ) {
            Crossfade(targetState = vm.isPlaying, animationSpec = tween(180), label = "vinyl-play") { playing ->
                Icon(
                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playing) tr("Pausar") else tr("Reproducir"),
                    tint = scene.text.copy(alpha = 0.92f),
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        GhostButton(Icons.Rounded.SkipNext, tr("Siguiente"), scene, vm::next)
        Spacer(Modifier.weight(1f))
        GhostButton(Icons.Rounded.MoreHoriz, tr("Más opciones del tocadiscos"), scene, ui.openPanel)
    }
}

@Composable
private fun GhostButton(icon: ImageVector, description: String, scene: VinylScene, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = description, tint = scene.text.copy(alpha = 0.80f), modifier = Modifier.size(26.dp))
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Panel de velocidad y accesos
// ---------------------------------------------------------------------------------------------------------------

/** Panel que aparece solo cuando se pide: velocidad visual del disco, aleatorio, repetir y accesos a Letra, Cola y Ecualizador. */
@Composable
private fun VinylPanel(ui: VinylUi, onLyrics: () -> Unit, onQueue: () -> Unit, onEqualizer: () -> Unit, modifier: Modifier = Modifier) {
    val vm = ui.vm
    val scene = ui.scene
    val settings = ui.settings
    val shape = RoundedCornerShape(26.dp)
    val background = lerp(scene.top, scene.text, if (scene.light) 0.06f else 0.12f)
    Column(
        modifier
            .clip(shape)
            .background(background.copy(alpha = 0.97f))
            .border(1.dp, scene.text.copy(alpha = 0.10f), shape)
            // Absorbe los toques para que no lleguen al velo que cierra el panel.
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Velocidad del disco"), color = scene.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(tr("{0} rpm", formatRpm(settings.rpm)), color = scene.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VinylSpeed.values().forEach { speed ->
                SpeedChip(speed, speed == settings.speed, scene) { settings.setSpeed(speed) }
            }
        }
        if (settings.speed == VinylSpeed.CUSTOM) {
            Slider(
                value = settings.customRpm,
                onValueChange = { settings.setCustomRpm((it * 2f).roundToInt() / 2f) },
                valueRange = VinylExperience.RPM_MIN..VinylExperience.RPM_MAX,
                colors = SliderDefaults.colors(
                    thumbColor = scene.accent,
                    activeTrackColor = scene.accent,
                    inactiveTrackColor = scene.text.copy(alpha = 0.18f)
                )
            )
        }
        Text(
            tr("Solo cambia la animación del disco: el audio no se modifica."),
            color = scene.muted,
            fontSize = 11.sp
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            PanelTool(Icons.Rounded.Shuffle, tr("Aleatorio"), vm.shuffle, scene, vm::toggleShuffle)
            PanelTool(
                if (vm.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                tr("Repetir"),
                vm.repeatMode != Player.REPEAT_MODE_OFF,
                scene,
                vm::cycleRepeat
            )
            PanelTool(Icons.Rounded.TextFields, tr("Letra"), false, scene, onLyrics)
            PanelTool(Icons.AutoMirrored.Rounded.QueueMusic, tr("Cola"), false, scene, onQueue)
            PanelTool(Icons.Rounded.Tune, tr("Ecualizador"), false, scene, onEqualizer)
        }
    }
}

@Composable
private fun SpeedChip(speed: VinylSpeed, selected: Boolean, scene: VinylScene, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier
            .clip(shape)
            .background(if (selected) scene.accent.copy(alpha = 0.20f) else scene.text.copy(alpha = 0.06f))
            .border(1.dp, if (selected) scene.accent.copy(alpha = 0.7f) else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(speed.label, color = if (selected) scene.text else scene.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(speed.caption, color = scene.muted, fontSize = 10.sp)
    }
}

@Composable
private fun PanelTool(icon: ImageVector, label: String, active: Boolean, scene: VinylScene, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = if (active) scene.accent else scene.muted, modifier = Modifier.size(22.dp))
        Text(label, color = if (active) scene.accent else scene.muted, fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
}
