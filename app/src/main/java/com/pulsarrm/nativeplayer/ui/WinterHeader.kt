package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsarrm.nativeplayer.AnimationPreference
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Temporada en la que la cabecera de Inicio se viste de invierno: del 25 de noviembre al 10 de enero. */
object WinterSeason {
    fun isActive(now: Calendar = Calendar.getInstance()): Boolean {
        val month = now.get(Calendar.MONTH)
        val day = now.get(Calendar.DAY_OF_MONTH)
        return month == Calendar.DECEMBER ||
            (month == Calendar.NOVEMBER && day >= 25) ||
            (month == Calendar.JANUARY && day <= 10)
    }
}

// Paleta y utilidades de la temporada: las comparte la ventana «Novedades de temporada» (SeasonDiscoveryDialog).
internal val TAU = (2 * PI).toFloat()
internal val NightTop = Color(0xFF070B1E)
internal val NightBottom = Color(0xFF121C45)
internal val AuroraCyan = Color(0xFF4FE3F5)
internal val AuroraIce = Color(0xFF8DBBFF)
internal val AuroraViolet = Color(0xFFA78BFA)
internal val IceText = Color(0xFFEAF2FF)
internal val SnowWhite = Color(0xFFF7FBFF)
internal val SnowShade = Color(0xFFB9D4FF)

/** Tiempo fijo para cuando no se anima (sin efectos, animaciones desactivadas o pantalla tapada). */
internal val StaticTime: () -> Float = { 6f }

/** Toques sobre el gorrito que desbloquean el Easter Egg. */
private const val HAT_TAPS_TO_UNLOCK = 5

/**
 * Cabecera de Inicio de temporada: noche invernal con aurora, nieve acumulada y un gorrito sobre la «R» de RM.
 * Mantiene el logotipo (estrella + PULSAR RM) y los mismos botones de actualizar y ajustes que la cabecera clásica.
 *
 * Easter Egg oculto (sin botones ni pistas): cada toque en la zona decorativa —todo el banner salvo los botones de
 * actualizar y ajustes, que se quedan con sus propios toques y no suman— sacude la cabecera, suelta nieve y hace
 * rebotar el gorrito. El quinto toque abre «Novedades de temporada» ([SeasonDiscoveryDialog]) y reinicia el contador.
 * La zona táctil no depende de acertar el gorrito: es el banner entero, que está dentro de los límites de su
 * contenedor (Compose no entrega toques a hijos colocados fuera de su padre).
 */
@Composable
fun WinterHeader(onOpenSettings: () -> Unit, onRefresh: (() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    // Se anima solo si la pantalla de Inicio es visible: con el reproductor encima no se consume nada.
    val animated = !LocalBaseCovered.current && LocalVisualEffects.current
    // El reloj compartido ya respeta «animaciones desactivadas», limita los fotogramas y se detiene sin usuarios.
    val time: () -> Float = if (animated) rememberMotionTime() else StaticTime
    // Los efectos del Easter Egg (sacudida, nieve, rebote) siguen las mismas reglas; el conteo de toques no depende de ellos.
    val effects = animated && LocalAnimationPreference.current != AnimationPreference.OFF
    val shape = RoundedCornerShape(26.dp)
    val accent = lerp(scheme.primary, Color.White, 0.35f)

    // Estado del Easter Egg. El contador es interno: no se muestra ni se guarda.
    var taps by remember { mutableIntStateOf(0) }
    var showDiscovery by rememberSaveable { mutableStateOf(false) }
    var burstId by remember { mutableIntStateOf(0) } // cambia en cada toque: nueva nevada
    val burst = remember { Animatable(1f) } // 1 = reposo; 0 → 1 durante el rebote y la caída de nieve
    val shake = remember { Animatable(1f) } // 1 = reposo; 0 → 1 durante la sacudida
    val scope = rememberCoroutineScope()
    val shakePx = with(LocalDensity.current) { 3.5.dp.toPx() }
    val tapSource = remember { MutableInteractionSource() }

    val onDecorTap: () -> Unit = {
        // Con la ventana abierta no se cuenta nada: así nunca se abren dos.
        if (!showDiscovery) {
            if (effects) {
                burstId += 1
                scope.launch {
                    shake.snapTo(0f)
                    shake.animateTo(1f, tween(340, easing = LinearEasing))
                }
                scope.launch {
                    burst.snapTo(0f)
                    burst.animateTo(1f, tween(1100, easing = LinearEasing))
                }
            }
            val next = taps + 1
            if (next >= HAT_TAPS_TO_UNLOCK) {
                taps = 0 // el contador se reinicia al completar el evento
                showDiscovery = true
            } else {
                taps = next
            }
        }
    }

    Box(
        Modifier
            .fillMaxWidth()
            .height(92.dp)
            .graphicsLayer { translationX = sin(shake.value * TAU * 2.5f) * (1f - shake.value) * shakePx }
            .clip(shape)
            .border(BorderStroke(1.dp, AuroraIce.copy(alpha = 0.22f)), shape)
    ) {
        AuroraBackdrop(Modifier.fillMaxSize(), time)
        SnowDrift(Modifier.fillMaxSize())
        // Zona decorativa táctil: debajo del contenido, así que los botones de la fila reciben sus toques primero.
        // No se anuncia a los lectores de pantalla: es un secreto, no un control.
        Box(
            Modifier
                .fillMaxSize()
                .clearAndSetSemantics { }
                .clickable(interactionSource = tapSource, indication = null, onClick = onDecorTap)
        )
        Row(
            Modifier.fillMaxSize().padding(start = 18.dp, end = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PulsarStar(Modifier.size(26.dp), color = accent)
            Spacer(Modifier.width(9.dp))
            Text("PULSAR", letterSpacing = 2.5.sp, color = IceText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(5.dp))
            RmWithHat(accent, time, { burst.value }, burstId)
            Spacer(Modifier.weight(1f))
            if (onRefresh != null) {
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = tr("Actualizar biblioteca"), tint = IceText.copy(alpha = 0.85f))
                }
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = tr("Ajustes"), tint = IceText)
            }
        }
        // La ventana es un diálogo aparte: no ocupa espacio en la cabecera ni altera su diseño.
        if (showDiscovery) {
            SeasonDiscoveryDialog(
                onClose = { showDiscovery = false },
                // Usa la navegación existente (la misma que el botón de ajustes de la cabecera).
                onExploreSettings = {
                    showDiscovery = false
                    onOpenSettings()
                }
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Aurora
// ---------------------------------------------------------------------------------------------------------------

private class TwinkleStar(val x: Float, val y: Float, val radius: Float, val speed: Float, val phase: Float)

/**
 * Cielo nocturno con tres cortinas de aurora. Solo se redibuja la capa (el tiempo se lee en la fase de dibujo),
 * con 3 trazados de 15 puntos y 18 puntos de luz: coste mínimo, sin recomposición ni asignaciones por fotograma
 * (los trazados se reutilizan). Cada ~42 s la paleta pasa suavemente de cian-azul a violeta-hielo.
 */
@Composable
internal fun AuroraBackdrop(modifier: Modifier, time: () -> Float) {
    val paths = remember { List(3) { Path() } }
    val stars = remember {
        val random = Random(2026)
        List(18) {
            TwinkleStar(random.nextFloat(), random.nextFloat() * 0.62f, 0.5f + random.nextFloat() * 0.8f, 0.5f + random.nextFloat() * 1.1f, random.nextFloat() * TAU)
        }
    }
    Canvas(modifier) {
        val t = time()
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(NightTop, NightBottom)))

        val mix = (sin(t * TAU / 42f) + 1f) / 2f
        val colors = listOf(
            lerp(AuroraCyan, AuroraViolet, mix),
            lerp(AuroraIce, AuroraCyan, mix),
            lerp(AuroraViolet, AuroraIce, mix)
        )

        // Luz ambiental muy discreta detrás del logotipo.
        val glowCenter = Offset(w * 0.24f, h * 0.5f)
        val glowRadius = w * 0.42f
        drawCircle(
            Brush.radialGradient(
                listOf(colors[0].copy(alpha = 0.16f + 0.04f * sin(t * 0.7f)), Color.Transparent),
                center = glowCenter,
                radius = glowRadius
            ),
            radius = glowRadius,
            center = glowCenter
        )

        val dot = 1.dp.toPx()
        for (s in stars) {
            val alpha = 0.22f + 0.5f * (0.5f + 0.5f * sin(t * s.speed + s.phase))
            drawCircle(IceText.copy(alpha = alpha), s.radius * dot, Offset(s.x * w, s.y * h))
        }

        val steps = 14
        for (i in 0..2) {
            val path = paths[i]
            path.rewind()
            val baseY = h * (0.34f + 0.13f * i)
            val amp = h * (0.13f - 0.015f * i)
            val freq = 1.15f + 0.4f * i
            val speed = 0.32f + 0.1f * i
            path.moveTo(0f, h)
            for (k in 0..steps) {
                val u = k / steps.toFloat()
                val y = baseY +
                    sin(u * TAU * freq + t * speed + i * 1.9f) * amp +
                    sin(u * TAU * 2.4f - t * speed * 1.4f) * amp * 0.35f
                path.lineTo(u * w, y)
            }
            path.lineTo(w, h)
            path.close()
            drawPath(
                path,
                Brush.verticalGradient(
                    listOf(colors[i].copy(alpha = 0.46f - 0.07f * i), colors[i].copy(alpha = 0f)),
                    startY = baseY - amp * 1.4f,
                    endY = h * 0.96f
                )
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Nieve acumulada (capa estática: se dibuja una vez y no consume nada después)
// ---------------------------------------------------------------------------------------------------------------

@Composable
private fun SnowDrift(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val base = 6.dp.toPx()
        val corner = 9.dp.toPx()
        val samples = 72

        val drift = Path().apply {
            moveTo(0f, h)
            for (k in 0..samples) {
                val u = k / samples.toFloat()
                val wave = base * (0.78f + 0.22f * sin(u * TAU * 5f + 1.3f))
                val left = corner * exp(-((u / 0.11f) * (u / 0.11f)))
                val right = corner * exp(-(((1f - u) / 0.11f) * ((1f - u) / 0.11f)))
                lineTo(u * w, h - (wave + left + right))
            }
            lineTo(w, h)
            close()
        }
        drawPath(drift, Brush.verticalGradient(listOf(SnowWhite.copy(alpha = 0.95f), SnowShade.copy(alpha = 0.88f)), startY = h - 16.dp.toPx(), endY = h))

        // Pequeños montones de nieve sobre las dos esquinas superiores.
        val capW = 46.dp.toPx()
        val capD = 5.dp.toPx()
        val cap = Path().apply {
            moveTo(0f, 0f)
            lineTo(capW, 0f)
            quadraticBezierTo(capW * 0.62f, capD * 1.1f, capW * 0.32f, capD)
            quadraticBezierTo(capW * 0.16f, capD * 1.7f, 0f, capD * 1.3f)
            close()
        }
        drawPath(cap, SnowWhite.copy(alpha = 0.85f))
        val mirrored = Path().apply {
            moveTo(w, 0f)
            lineTo(w - capW, 0f)
            quadraticBezierTo(w - capW * 0.62f, capD * 1.1f, w - capW * 0.32f, capD)
            quadraticBezierTo(w - capW * 0.16f, capD * 1.7f, w, capD * 1.3f)
            close()
        }
        drawPath(mirrored, SnowWhite.copy(alpha = 0.85f))
    }
}

// ---------------------------------------------------------------------------------------------------------------
// «RM» con gorrito navideño interactivo
// ---------------------------------------------------------------------------------------------------------------

private class Flake(val x: Float, val speed: Float, val radius: Float, val phase: Float)

/**
 * Coloca un elemento en ([x], [y]) SIN que cuente para el tamaño del contenedor. Antes el gorrito y la nieve (80 × 72 dp)
 * eran hijos normales de la caja de «RM»: la inflaban y el texto quedaba pegado a su esquina superior, muy por encima
 * de «PULSAR». El tamaño propio del hijo (el `size` que se aplique después) se conserva; solo se dibuja fuera.
 */
private fun Modifier.overlayAt(x: Int, y: Int): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(0, 0) { placeable.place(x, y) }
}

/**
 * «RM» con el gorrito sobre la «R». Cada ~4,5 s el gorrito hace una sacudida breve. Al tocar la zona decorativa
 * ([burstProgress] pasa de 0 a 1): rebote con salto y vaivén del gorrito y caída de 14 copos durante ~1,1 s.
 * El gorrito y la nieve son capas de solo dibujo (tamaño 0 en el diseño); los toques los recibe la cabecera.
 */
@Composable
private fun RmWithHat(accent: Color, time: () -> Float, burstProgress: () -> Float, burstId: Int) {
    val density = LocalDensity.current
    var glyph by remember { mutableStateOf<Rect?>(null) }
    val flakes = remember(burstId) {
        val random = Random(burstId * 7919 + 13)
        List(14) { Flake(random.nextFloat() * 2f - 1f, 0.75f + random.nextFloat() * 0.5f, 1.3f + random.nextFloat() * 1.4f, random.nextFloat() * TAU) }
    }

    Box {
        Text(
            "RM",
            letterSpacing = 2.sp,
            color = accent,
            fontWeight = FontWeight.ExtraBold,
            style = MaterialTheme.typography.titleMedium,
            onTextLayout = { layout ->
                val next = layout.getBoundingBox(0)
                if (next != glyph) glyph = next
            }
        )
        val g = glyph ?: return@Box
        val hatW = with(density) { 26.dp.toPx() }
        val hatH = with(density) { 24.dp.toPx() }
        val hopPx = with(density) { 5.dp.toPx() }
        val flakeW = with(density) { 80.dp.toPx() }
        // La parte alta de la letra queda a ~30 % de la altura de la línea; el gorrito se apoya ahí.
        val hatBottom = g.top + g.height * 0.30f + with(density) { 2.dp.toPx() }
        val centerX = g.left + g.width * 0.52f

        Canvas(
            Modifier
                .overlayAt((centerX - hatW / 2f).roundToInt(), (hatBottom - hatH).roundToInt())
                .size(26.dp, 24.dp)
                .graphicsLayer {
                    val phase = time() % 4.5f
                    val idleShake = if (phase < 1f) sin(phase * 20f) * (1f - phase) * 7f else 0f
                    // Rebote al tocar: salto con escala y un vaivén que se apaga en ~0,3 s.
                    val b = min(1f, burstProgress() * 3.6f)
                    val bounce = sin(PI.toFloat() * b)
                    val pop = 1f + 0.22f * bounce
                    translationY = -hopPx * bounce
                    rotationZ = 10f + idleShake + sin(b * PI.toFloat() * 3f) * 9f * (1f - b)
                    scaleX = pop
                    scaleY = pop
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
        ) { drawSantaHat() }

        Canvas(
            Modifier
                .overlayAt((centerX - flakeW / 2f).roundToInt(), (hatBottom - hatH).roundToInt())
                .size(80.dp, 72.dp)
        ) {
            val p = burstProgress()
            if (p >= 1f) return@Canvas
            val fall = 58.dp.toPx()
            val spread = 26.dp.toPx()
            val startY = 8.dp.toPx()
            val fade = ((1f - p) * min(1f, p * 10f)).coerceIn(0f, 1f)
            for (f in flakes) {
                val x = size.width / 2f + f.x * spread + sin(p * 6f + f.phase) * 4.dp.toPx()
                val y = startY + p * f.speed * fall
                drawCircle(SnowWhite.copy(alpha = fade), f.radius.dp.toPx(), Offset(x, y))
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSantaHat() {
    val w = size.width
    val h = size.height
    val body = Path().apply {
        moveTo(w * 0.08f, h * 0.82f)
        quadraticBezierTo(w * 0.18f, h * 0.30f, w * 0.72f, h * 0.10f)
        quadraticBezierTo(w * 0.80f, h * 0.45f, w * 0.92f, h * 0.82f)
        close()
    }
    drawPath(body, Brush.verticalGradient(listOf(Color(0xFFE8434A), Color(0xFFB71C2B))))
    drawRoundRect(SnowWhite, Offset(w * 0.04f, h * 0.70f), Size(w * 0.92f, h * 0.24f), CornerRadius(h * 0.12f))
    drawCircle(SnowWhite, w * 0.11f, Offset(w * 0.74f, h * 0.10f))
}
