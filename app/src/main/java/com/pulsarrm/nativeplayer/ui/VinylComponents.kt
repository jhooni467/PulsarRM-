package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.pulsarrm.nativeplayer.ArtSize
import com.pulsarrm.nativeplayer.MusicTrack
import com.pulsarrm.nativeplayer.experience.VinylPalette
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

// ---------------------------------------------------------------------------------------------------------------
// Giro del disco
// ---------------------------------------------------------------------------------------------------------------

/**
 * Ángulo del disco. Es UNO solo para toda la app (el mini reproductor y el reproductor grande lo comparten), así que
 * el disco no se reinicia al cambiar de canción, de velocidad, de orientación ni al abrir o cerrar el reproductor.
 */
@Stable
internal class VinylSpinner {
    private val state = mutableFloatStateOf(0f)
    var angle: Float
        get() = state.floatValue
        set(value) { state.floatValue = value }
}

internal val LocalVinylSpinner = staticCompositionLocalOf<VinylSpinner?> { null }

/**
 * Hace avanzar el ángulo según las rpm. Solo mueve la ANIMACIÓN: no toca el reproductor de audio.
 *
 * - La inercia (arranque en ~1,1 s y frenada en ~2,2 s) y el cambio de rpm son suaves: la velocidad nunca salta.
 * - El ángulo se integra con el tiempo real entre fotogramas (sin saltos por fotogramas perdidos) y se lee solo
 *   dentro de graphicsLayer, de modo que girar no recompone nada.
 * - El bucle de fotogramas solo corre mientras hay movimiento. Con las animaciones desactivadas el disco no gira.
 */
@Composable
internal fun rememberVinylSpinner(spinning: Boolean, rpm: Float, animated: Boolean): VinylSpinner {
    val spinner = remember { VinylSpinner() }
    val inertia = remember { Animatable(0f) }
    val rpmNow = remember { Animatable(rpm) }
    val running = spinning && animated

    LaunchedEffect(rpm, animated) {
        if (animated) rpmNow.animateTo(rpm, tween(900, easing = FastOutSlowInEasing)) else rpmNow.snapTo(rpm)
    }
    LaunchedEffect(running) {
        launch {
            if (running) inertia.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
            else inertia.animateTo(0f, tween(2200, easing = LinearOutSlowInEasing))
        }
        var last = 0L
        while (running || inertia.value > 0.002f) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.1f)
                    spinner.angle = (spinner.angle + dt * rpmNow.value * 6f * inertia.value) % 360f
                }
                last = now
            }
        }
    }
    return spinner
}

// ---------------------------------------------------------------------------------------------------------------
// Movimiento del brazo
// ---------------------------------------------------------------------------------------------------------------

/** Estado animado del brazo: ángulo y elevación (0 = apoyado en el disco, 1 = levantado). */
@Stable
internal class TonearmMotion(initialPhi: Float, initialLift: Float) {
    val phi = Animatable(initialPhi)
    val lift = Animatable(initialLift)
}

/**
 * Mueve el brazo según la reproducción REAL:
 * - al empezar (o al cambiar de canción) se levanta, se coloca en el surco exterior y baja;
 * - mientras suena avanza hacia el centro siguiendo la posición de la canción (un salto grande, como al buscar,
 *   se anima; los pequeños avances son continuos);
 * - al pausar o parar se levanta y vuelve a su reposo.
 * Todo ocurre en una sola corrutina por estado, así que nunca hay dos animaciones peleándose por el mismo valor.
 */
@Composable
internal fun rememberTonearmMotion(playing: Boolean, fraction: Float, trackId: Long?, animated: Boolean): TonearmMotion {
    val g = TonearmGeometry
    val motion = remember { TonearmMotion(if (playing) g.phiAt(fraction) else g.REST, if (playing) 0f else 1f) }
    val fractionNow by rememberUpdatedState(fraction)
    val animatedNow by rememberUpdatedState(animated)

    LaunchedEffect(playing, trackId) {
        if (playing) {
            // Al cambiar de canción la posición tarda un instante en volver a cero: se espera para no ir al sitio viejo.
            delay(120)
            val target = g.phiAt(fractionNow)
            if (!animatedNow) {
                motion.phi.snapTo(target)
                motion.lift.snapTo(0f)
            } else if (!(motion.lift.value < 0.05f && abs(motion.phi.value - target) < 0.8f)) {
                coroutineScope {
                    launch { motion.lift.animateTo(1f, tween(160)) }
                    launch {
                        delay(120)
                        motion.phi.animateTo(target, tween(1000, easing = FastOutSlowInEasing))
                    }
                }
                motion.lift.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
            }
            // Seguimiento de la canción.
            snapshotFlow { fractionNow }.collect { f ->
                val next = g.phiAt(f)
                if (animatedNow && abs(next - motion.phi.value) > 0.9f) {
                    motion.phi.animateTo(next, tween(500, easing = FastOutSlowInEasing))
                } else {
                    motion.phi.snapTo(next)
                }
            }
        } else if (!animatedNow) {
            motion.lift.snapTo(1f)
            motion.phi.snapTo(g.REST)
        } else {
            motion.lift.animateTo(1f, tween(220))
            motion.phi.animateTo(g.REST, tween(1000, easing = FastOutSlowInEasing))
        }
    }
    return motion
}

// ---------------------------------------------------------------------------------------------------------------
// Componentes
// ---------------------------------------------------------------------------------------------------------------

/**
 * Disco de vinilo: sombra, cuerpo que gira (surcos, imperfecciones y etiqueta con la portada recortada en círculo)
 * y una capa de luz fija por encima. [onTap] se dispara solo si el toque cae dentro del círculo del disco.
 */
@Composable
internal fun VinylDisc(
    track: MusicTrack?,
    diameter: Dp,
    scene: VinylScene,
    spinner: VinylSpinner,
    labelShowsCover: Boolean,
    modifier: Modifier = Modifier,
    detailed: Boolean = true,
    withShadow: Boolean = true,
    labelFraction: Float = VINYL_LABEL_FRACTION,
    onTap: (() -> Unit)? = null
) {
    val tapNow by rememberUpdatedState(onTap)
    val tapModifier = if (onTap != null) {
        Modifier.pointerInput(Unit) {
            detectTapGestures { offset ->
                val half = size.width / 2f
                if (hypot(offset.x - half, offset.y - half) <= half) tapNow?.invoke()
            }
        }
    } else {
        Modifier
    }
    Box(modifier.size(diameter).then(tapModifier)) {
        if (withShadow) Canvas(Modifier.fillMaxSize()) { drawVinylShadow(scene.light) }
        Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = spinner.angle }) {
            Canvas(Modifier.fillMaxSize()) { drawVinylBody(scene, detailed = detailed, labelFraction = labelFraction) }
            Box(Modifier.align(Alignment.Center).fillMaxSize(labelFraction).clip(CircleShape)) {
                if (labelShowsCover) {
                    val art = if (diameter > 260.dp) ArtSize.LARGE else ArtSize.MEDIUM
                    Crossfade(targetState = track, animationSpec = tween(450), label = "vinyl-label") { shown ->
                        Cover(shown, Modifier.fillMaxSize(), 0.dp, art)
                    }
                } else {
                    Box(Modifier.fillMaxSize().background(scene.labelColor).padding(6.dp), contentAlignment = Alignment.Center) {
                        Text(
                            track?.title.orEmpty(),
                            color = scene.labelText,
                            fontSize = (diameter.value * 0.036f).coerceAtLeast(5f).sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        Canvas(Modifier.fillMaxSize()) { drawVinylLight(scene, detailed = detailed, labelFraction = labelFraction) }
    }
}

/** Capa del brazo: solo dibuja; lee el ángulo y la elevación dentro del Canvas, así que moverse no recompone. */
@Composable
internal fun TonearmLayer(motion: TonearmMotion, scene: VinylScene, center: DpOffset, radius: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawTonearm(
            c = Offset(center.x.toPx(), center.y.toPx()),
            r = radius.toPx(),
            phi = motion.phi.value,
            lift = motion.lift.value,
            scene = scene
        )
    }
}

/**
 * Tocadiscos completo: disco y brazo colocados en un escenario de tamaño libre. El disco tiene su centro en
 * [center] (puede salirse del escenario, como en la referencia) y el pivote del brazo queda arriba a la derecha.
 */
@Composable
internal fun VinylTurntable(
    track: MusicTrack?,
    scene: VinylScene,
    spinner: VinylSpinner,
    motion: TonearmMotion,
    showTonearm: Boolean,
    labelShowsCover: Boolean,
    radius: Dp,
    center: DpOffset,
    onTapDisc: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier) {
        VinylDisc(
            track, radius * 2, scene, spinner, labelShowsCover,
            modifier = Modifier.offset(center.x - radius, center.y - radius),
            onTap = onTapDisc
        )
        if (showTonearm) TonearmLayer(motion, scene, center, radius, Modifier.fillMaxSize())
    }
}

/** Disco pequeño para el mini reproductor: comparte el giro de toda la app y muestra la portada en la etiqueta. */
@Composable
internal fun VinylMiniDisc(track: MusicTrack?, playing: Boolean, palette: VinylPalette, rpm: Float, animated: Boolean, modifier: Modifier = Modifier) {
    val spinner = LocalVinylSpinner.current ?: rememberVinylSpinner(playing, rpm, animated)
    val scene = remember(palette) { palette.toScene() }
    VinylDisc(
        track, 46.dp, scene, spinner, labelShowsCover = true,
        modifier = modifier, detailed = false, withShadow = false, labelFraction = 0.5f
    )
}

/** Vista previa estática de la experiencia (catálogo de Ajustes): funda, disco y brazo con la paleta elegida. */
@Composable
internal fun VinylPreview(palette: VinylPalette, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(138.dp).clip(RoundedCornerShape(18.dp)).background(Brush.verticalGradient(listOf(palette.backgroundTop, palette.backgroundBottom)))) {
        val scene = palette.toScene()
        val h = size.height
        val sleeve = h * 0.70f
        // Funda.
        drawRoundRect(palette.surface, Offset(h * 0.16f, h * 0.15f), Size(sleeve, sleeve), CornerRadius(h * 0.04f))
        drawRoundRect(palette.accent.copy(alpha = 0.55f), Offset(h * 0.16f + sleeve * 0.18f, h * 0.15f + sleeve * 0.18f), Size(sleeve * 0.64f, sleeve * 0.64f), CornerRadius(h * 0.03f))
        // Disco y brazo.
        val r = h * 0.40f
        val discCenter = Offset(size.width * 0.50f + r * 0.75f, h * 0.60f)
        drawVinylShadow(scene.light, discCenter, r)
        drawVinylBody(scene, discCenter, r, detailed = true)
        drawCircle(palette.labelColor, r * VINYL_LABEL_FRACTION, discCenter)
        drawVinylLight(scene, discCenter, r, detailed = true)
        drawTonearm(discCenter, r, TonearmGeometry.phiAt(0.35f), 0f, scene)
    }
}

/** Navegación inferior de Vinyl: dock con discos como indicadores y un botón de búsqueda con forma de disco. */
@Composable
internal fun VinylNavigationBar(
    palette: VinylPalette,
    selectedTab: Int,
    onHome: () -> Unit,
    onLibrary: () -> Unit,
    onSearch: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(
            modifier = Modifier.weight(1f).height(64.dp),
            shape = RoundedCornerShape(32.dp),
            color = scheme.surface.copy(alpha = 0.96f),
            shadowElevation = 12.dp,
            border = BorderStroke(1.dp, scheme.outline.copy(alpha = 0.5f))
        ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                VinylNavItem(tr("Inicio"), Icons.Rounded.Home, selectedTab == 0, palette, onHome, Modifier.weight(1f))
                VinylNavItem(tr("Biblioteca"), Icons.Rounded.LibraryMusic, selectedTab == 1, palette, onLibrary, Modifier.weight(1f))
            }
        }
        Box(
            Modifier.size(58.dp).clip(CircleShape).clickable(onClick = onSearch),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) { drawVinylBody(palette.toScene()); drawCircle(palette.accent.copy(alpha = 0.9f), size.minDimension * 0.22f, center) }
            Icon(Icons.Rounded.Search, contentDescription = tr("Buscar"), tint = palette.backgroundTop, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun VinylNavItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, palette: VinylPalette, onClick: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier.fillMaxSize().clip(RoundedCornerShape(28.dp)).clickable(onClick = onClick).padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
            if (selected) Canvas(Modifier.fillMaxSize()) { drawVinylBody(palette.toScene()); drawCircle(palette.accent, size.minDimension * 0.30f, center) }
            Icon(icon, contentDescription = null, tint = if (selected) palette.backgroundTop else scheme.onSurfaceVariant, modifier = Modifier.size(if (selected) 15.dp else 22.dp))
        }
        Text(label, color = if (selected) scheme.onBackground else scheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}
