package com.pulsarrm.nativeplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.pulsarrm.nativeplayer.AnimationPreference
import com.pulsarrm.nativeplayer.BeatBus
import com.pulsarrm.nativeplayer.PlayerViewModel
import com.pulsarrm.nativeplayer.ThemeMode
import com.pulsarrm.nativeplayer.ThemeVisual
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin
import kotlinx.coroutines.delay

/** [visual] es null con «Colores por portada»: el degradado sale entonces del esquema de la portada. */
data class ThemeAmbience(val visual: ThemeVisual?, val mode: ThemeMode, val clock: State<Float>)

val LocalThemeAmbience = compositionLocalOf<ThemeAmbience?> { null }

/** Reloj común de los efectos (~20 fps). Se detiene solo cuando la pantalla deja de dibujarse o sin animaciones completas. */
@Composable
fun rememberAmbienceClock(animate: Boolean): State<Float> {
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        while (true) {
            withFrameNanos { time.floatValue = (it / 1_000_000L % 3_600_000L) / 1000f }
            delay(33)
        }
    }
    return time
}

/** Fondo de pantalla del tema activo: degradado y, en los temas con nombre, su efecto propio. */
@Composable
fun Modifier.themedBackground(animated: Boolean = false): Modifier {
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    val ambience = LocalThemeAmbience.current
    if (ambience == null || !LocalVisualEffects.current) return background(scheme.background)
    return drawBehind {
        val visual = ambience.visual
        val light = scheme.background.luminance() > 0.5f
        val amoled = ambience.mode == ThemeMode.AMOLED
        drawRect(scheme.background)
        val colors = when {
            visual == null -> listOf(mixSrgb(scheme.primary, scheme.background, if (light) 0.14f else 0.20f), scheme.background, scheme.background)
            light -> visual.light.map { Color(it) }
            amoled -> listOf(mixSrgb(Color(visual.dark[0]), Color.Black, 0.55f), Color.Black, Color.Black)
            else -> visual.dark.map { Color(it) }
        }
        drawRect(Brush.verticalGradient(colors))
        if (visual != null) {
            // La pantalla tapada no se vuelve a dibujar en cada paso del reloj.
            val t = if (animated) ambience.clock.value else 7f
            drawThemeEffect(visual, t, if (light) 0.55f else if (amoled) 0.6f else 1f)
        }
    }
}

/** Degradado suave para tarjetas y paneles. */
@Composable
fun Modifier.themedSheen(): Modifier {
    val ambience = LocalThemeAmbience.current
    if (ambience == null || !LocalVisualEffects.current) return this
    val primary = androidx.compose.material3.MaterialTheme.colorScheme.primary
    val second = ambience.visual?.let { Color(it.glow2) } ?: primary
    return background(Brush.linearGradient(listOf(primary.copy(alpha = 0.11f), Color.Transparent, second.copy(alpha = 0.07f))))
}

/** Posición pseudoaleatoria estable (0–1) para el elemento [i]. */
private fun rnd(i: Int, salt: Int): Float {
    val v = sin((i * 127.1f + salt * 311.7f).toDouble()) * 43758.5453
    return (v - kotlin.math.floor(v)).toFloat()
}

private fun DrawScope.glow(color: Color, center: Offset, radius: Float, alpha: Float) {
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), center, radius), radius, center)
}

/** Efecto característico de cada tema. [t] en segundos; [k] escala la opacidad. */
fun DrawScope.drawThemeEffect(visual: ThemeVisual, t: Float, k: Float) {
    val a = Color(visual.glow)
    val b = Color(visual.glow2)
    val w = size.width
    val h = size.height
    val unit = size.minDimension / 360f
    val wave = { speed: Float, phase: Float -> sin(t * speed + phase) }
    when (visual.id) {
        "pulsar" -> {
            glow(a, Offset(w * (0.8f + 0.04f * wave(0.12f, 0f)), h * 0.12f), w * 0.8f, 0.20f * k)
            glow(b, Offset(w * 0.1f, h * (0.72f + 0.03f * wave(0.1f, 2f))), w * 0.7f, 0.10f * k)
            for (i in 0 until 46) {
                val twinkle = 0.45f + 0.55f * max(0f, wave(0.5f + rnd(i, 3), i.toFloat()))
                drawCircle(if (i % 4 == 0) a else b, (0.7f + 1.5f * rnd(i, 4)) * unit, Offset(w * rnd(i, 1), h * rnd(i, 2)), alpha = 0.55f * twinkle * k)
            }
        }
        "ocean" -> {
            glow(a, Offset(w * 0.5f, -h * 0.05f), w, 0.18f * k)
            for (i in 0 until 4) {
                val base = h * (0.66f + 0.09f * i)
                val path = Path().apply {
                    moveTo(0f, base)
                    var x = 0f
                    while (x <= w + 12f) {
                        lineTo(x, base + 9f * unit * sin((x / w * 2.2f * PI.toFloat()) + t * (0.6f + 0.15f * i) + i))
                        x += 12f
                    }
                    lineTo(w, h); lineTo(0f, h); close()
                }
                drawPath(path, if (i % 2 == 0) a else b, alpha = 0.055f * k)
            }
            for (i in 0 until 3) { // ondas concéntricas, como gotas
                val life = ((t * 0.12f + i / 3f) % 1f)
                drawCircle(a, (20f + 90f * life) * unit, Offset(w * rnd(i, 7), h * (0.2f + 0.4f * rnd(i, 8))), alpha = 0.20f * (1f - life) * k, style = Stroke(1.4f * unit))
            }
        }
        "sunset" -> {
            val sun = Offset(w * 0.78f, h * 0.16f)
            glow(b, sun, w * (0.75f + 0.04f * wave(0.25f, 0f)), 0.30f * k)
            glow(a, Offset(w * 0.1f, h * 0.9f), w * 0.9f, 0.16f * k)
            drawCircle(b, 46f * unit, sun, alpha = 0.16f * k)
            for (i in 0 until 4) {
                val y = h * (0.20f + 0.035f * i)
                val x = w * (0.45f + 0.04f * wave(0.18f, i.toFloat()))
                drawRoundRect(a, Offset(x, y), Size(w * 0.5f, 3f * unit), alpha = (0.20f - 0.035f * i) * k)
            }
        }
        "forest" -> {
            glow(b, Offset(w * 0.15f, h * 0.05f), w * 0.8f, 0.14f * k)
            for (i in 0 until 13) {
                val fall = (rnd(i, 1) + t * (0.018f + 0.016f * rnd(i, 2))) % 1f
                val x = w * rnd(i, 3) + 22f * unit * wave(0.5f + 0.4f * rnd(i, 4), i.toFloat())
                val y = -20f * unit + (h + 40f * unit) * fall
                val leaf = (7f + 7f * rnd(i, 5)) * unit
                rotate(360f * rnd(i, 6) + 28f * wave(0.7f, i.toFloat()), Offset(x, y)) {
                    val path = Path().apply {
                        moveTo(x - leaf, y)
                        quadraticBezierTo(x, y - leaf * 0.75f, x + leaf, y)
                        quadraticBezierTo(x, y + leaf * 0.75f, x - leaf, y)
                        close()
                    }
                    drawPath(path, if (i % 3 == 0) b else a, alpha = 0.28f * k)
                    drawLine(b, Offset(x - leaf, y), Offset(x + leaf, y), 0.8f * unit, alpha = 0.3f * k)
                }
            }
        }
        "rose" -> {
            glow(a, Offset(w * 0.2f, h * 0.15f), w * 0.75f, 0.16f * k)
            glow(b, Offset(w * 0.9f, h * 0.7f), w * 0.65f, 0.12f * k)
            for (i in 0 until 16) { // pétalos y destellos suaves que ascienden
                val rise = (rnd(i, 1) + t * (0.010f + 0.012f * rnd(i, 2))) % 1f
                val center = Offset(w * rnd(i, 3) + 14f * unit * wave(0.4f, i.toFloat()), h * (1f - rise))
                val r = (4f + 10f * rnd(i, 4)) * unit
                if (i % 2 == 0) glow(b, center, r * 2.2f, 0.22f * k)
                else rotate(40f * wave(0.5f, i.toFloat()) + 360f * rnd(i, 5), center) {
                    drawOval(a, Offset(center.x - r, center.y - r * 0.55f), Size(r * 2f, r * 1.1f), alpha = 0.22f * k)
                }
            }
        }
        "crimson" -> {
            val pulse = 0.5f + 0.5f * wave(0.55f, 0f)
            glow(a, Offset(w * 0.5f, h * 0.02f), w * (0.85f + 0.08f * pulse), (0.20f + 0.08f * pulse) * k)
            for (i in 0 until 3) { // haces de luz roja que se balancean
                val top = w * (0.2f + 0.3f * i)
                val spread = w * 0.11f
                val bottom = top + w * 0.22f * wave(0.16f + 0.04f * i, i * 2f)
                val path = Path().apply {
                    moveTo(top - 6f * unit, 0f); lineTo(top + 6f * unit, 0f)
                    lineTo(bottom + spread, h * 0.85f); lineTo(bottom - spread, h * 0.85f); close()
                }
                drawPath(path, Brush.verticalGradient(listOf(a.copy(alpha = 0.17f * k), Color.Transparent), 0f, h * 0.85f))
            }
        }
        else -> { // dorado: brillo diagonal y chispas
            glow(a, Offset(w * 0.85f, h * 0.08f), w * 0.8f, 0.18f * k)
            val sweep = ((t * 0.06f) % 1.6f) - 0.3f
            drawRect(
                Brush.linearGradient(
                    listOf(Color.Transparent, b.copy(alpha = 0.09f * k), Color.Transparent),
                    Offset(w * (sweep - 0.25f), 0f), Offset(w * (sweep + 0.25f), h * 0.35f)
                )
            )
            for (i in 0 until 18) {
                val life = max(0f, wave(0.7f + rnd(i, 3), i * 1.7f))
                val c = Offset(w * rnd(i, 1), h * rnd(i, 2))
                val r = (2f + 5f * rnd(i, 4)) * unit * life
                drawLine(b, Offset(c.x - r, c.y), Offset(c.x + r, c.y), unit, alpha = 0.55f * life * k)
                drawLine(b, Offset(c.x, c.y - r), Offset(c.x, c.y + r), unit, alpha = 0.55f * life * k)
            }
        }
    }
}

/** Respeta el ajuste, los efectos, «quitar animaciones» de Android y el ahorro de batería. */
@Composable
fun reactiveAllowed(vm: PlayerViewModel): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    val restricted = remember(vm.isPlaying) {
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f ||
            (context.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager)?.isPowerSaveMode == true
    }
    return vm.audioReactive && !restricted && LocalVisualEffects.current && vm.animationPreference == AnimationPreference.FULL
}

/** Pulso (0–1) de los graves que suenan ahora; quieto en pausa o sin animaciones completas. */
@Composable
fun rememberBeat(vm: PlayerViewModel): State<Float> {
    val animate = vm.isPlaying && reactiveAllowed(vm)
    val level = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(animate) {
        level.floatValue = 0f
        if (!animate) return@LaunchedEffect
        while (true) {
            withFrameNanos {
                BeatBus.request()
                // Ataque rápido y caída lenta: sigue el bombo sin temblar ni parpadear.
                val target = BeatBus.level()
                level.floatValue += (target - level.floatValue) * (if (target > level.floatValue) 0.45f else 0.09f)
            }
        }
    }
    return level
}

/**
 * Atmósfera del reproductor grande: el efecto del tema (o las luces con los colores de la carátula) más un halo que late con
 * los graves de la salida. Sin micrófono.
 */
@Composable
fun CoverBeatLayer(vm: PlayerViewModel, modifier: Modifier = Modifier) {
    if (vm.experiences.active != null || !LocalVisualEffects.current) return
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    val visual = LocalThemeAmbience.current?.visual
    val clock = rememberAmbienceClock(vm.isPlaying && reactiveAllowed(vm))
    val level = rememberBeat(vm)
    val primary = scheme.primary
    Canvas(modifier.graphicsLayer()) {
        val l = level.value // se lee solo al dibujar: no recompone la pantalla
        if (visual != null) drawThemeEffect(visual, clock.value, 0.55f + 0.35f * l)
        drawRect(Brush.verticalGradient(listOf(primary.copy(alpha = 0.14f + 0.10f * l), Color.Transparent, primary.copy(alpha = 0.06f + 0.14f * l))))
        glow(primary, Offset(size.width / 2f, size.height * 0.36f), size.width * (0.82f + 0.22f * l), 0.08f + 0.24f * l)
        glow(primary, Offset(size.width / 2f, size.height * 1.02f), size.width * (0.7f + 0.2f * l), 0.28f * l)
    }
}

/** Carátula viva: late suavemente con el bombo, flota un poco y tiene un halo del color del tema. Nunca gira. */
@Composable
fun Modifier.livingCover(vm: PlayerViewModel): Modifier {
    if (!vm.audioReactive || !LocalVisualEffects.current || vm.animationPreference == AnimationPreference.OFF || vm.experiences.active != null) return this
    val full = reactiveAllowed(vm)
    val clock = rememberAmbienceClock(vm.isPlaying && full)
    val level = rememberBeat(vm)
    val primary = androidx.compose.material3.MaterialTheme.colorScheme.primary
    return graphicsLayer().drawBehind {
        glow(primary, center, size.maxDimension * (0.72f + 0.14f * level.value), 0.22f + 0.25f * level.value)
    }.graphicsLayer {
        val t = clock.value
        val scale = 1f + 0.035f * level.value
        scaleX = scale; scaleY = scale
        translationY = if (full) sin(t * 0.9f) * 3.dp.toPx() else 0f
        rotationX = if (full) sin(t * 0.47f) * 1.6f else 0f
        rotationY = if (full) sin(t * 0.61f) * 2.2f else 0f
        cameraDistance = 14f * density
    }
}
