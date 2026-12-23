package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pulsarrm.nativeplayer.AnimationPreference
import kotlin.math.sin
import kotlin.random.Random

/**
 * «Novedades de temporada»: la ventana que descubre el Easter Egg del gorrito (cinco toques).
 *
 * Es una presentación breve, no una pantalla de ajustes: la sección completa de temporada se desarrollará aparte.
 * «Explorar en Ajustes» usa la navegación que ya existe ([onExploreSettings]); no hay ruta nueva.
 *
 * Reutiliza la aurora del Winter Header y el reloj de animación compartido (no crea relojes propios). Respeta
 * «efectos visuales» y «animaciones desactivadas»: en ese caso la aurora y la nieve quedan quietas.
 */
@Composable
internal fun SeasonDiscoveryDialog(onClose: () -> Unit, onExploreSettings: () -> Unit) {
    val preference = LocalAnimationPreference.current
    val time: () -> Float = if (LocalVisualEffects.current) rememberMotionTime() else StaticTime
    val enter = remember { Animatable(if (preference == AnimationPreference.OFF) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (enter.value < 1f) enter.animateTo(1f, tween(if (preference == AnimationPreference.REDUCED) 140 else 320))
    }
    val shape = RoundedCornerShape(28.dp)

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            Modifier
                .padding(horizontal = 22.dp, vertical = 24.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    val p = enter.value
                    val scale = 0.94f + 0.06f * p
                    alpha = p
                    scaleX = scale
                    scaleY = scale
                }
                .clip(shape)
                .border(BorderStroke(1.dp, AuroraIce.copy(alpha = 0.28f)), shape)
        ) {
            AuroraBackdrop(Modifier.matchParentSize(), time)
            // Velo oscuro para que el texto se lea sobre la aurora.
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(listOf(NightTop.copy(alpha = 0.30f), NightTop.copy(alpha = 0.62f)))
                )
            )
            SnowFall(Modifier.matchParentSize(), time)

            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PulsarStar(Modifier.size(18.dp), color = AuroraCyan)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        tr("SECRETO DE TEMPORADA"),
                        letterSpacing = 2.sp,
                        color = AuroraIce,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    tr("Novedades de temporada"),
                    color = IceText,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    tr("Encontraste el secreto del gorrito."),
                    color = lerp(AuroraViolet, IceText, 0.4f),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    tr("Pulsar RM se viste de invierno y trae novedades de personalización. ") +
                        tr("Abre Ajustes para ver las opciones disponibles y hacer la app más tuya."),
                    color = IceText.copy(alpha = 0.88f),
                    style = MaterialTheme.typography.bodyMedium
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SeasonFeatureRow(Icons.Rounded.Image, tr("Fondo del reproductor"), tr("Una imagen o un vídeo tuyos detrás de la música."))
                    SeasonFeatureRow(Icons.Rounded.Palette, tr("Colores a tu estilo"), tr("Siete temas de color con Light, Dark y AMOLED."))
                    SeasonFeatureRow(Icons.Rounded.Tune, tr("Movimiento a tu medida"), tr("Ajusta animaciones y efectos visuales."))
                }
                Spacer(Modifier.size(2.dp))
                Button(
                    onClick = onExploreSettings,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = AuroraIce, contentColor = NightTop)
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Explorar en Ajustes"), fontWeight = FontWeight.Bold, maxLines = 1)
                }
                TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("Cerrar"), color = IceText)
                }
            }
        }
    }
}

@Composable
private fun SeasonFeatureRow(icon: ImageVector, title: String, detail: String) {
    val tile = RoundedCornerShape(14.dp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(40.dp)
                .clip(tile)
                .background(Color.White.copy(alpha = 0.08f))
                .border(BorderStroke(1.dp, AuroraCyan.copy(alpha = 0.28f)), tile),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = AuroraCyan, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = IceText, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            Text(detail, color = IceText.copy(alpha = 0.72f), style = MaterialTheme.typography.bodySmall)
        }
    }
}

private class FallingFlake(val x: Float, val speed: Float, val radius: Float, val phase: Float, val drift: Float)

/**
 * Nieve suave de fondo: 26 copos cuyo recorrido sale del tiempo compartido (se lee al dibujar, sin recomposición ni
 * asignaciones por fotograma). Con el tiempo fijo, los copos quedan quietos.
 */
@Composable
private fun SnowFall(modifier: Modifier, time: () -> Float) {
    val flakes = remember {
        val random = Random(1225)
        List(26) {
            FallingFlake(
                x = random.nextFloat(),
                speed = 0.03f + random.nextFloat() * 0.045f,
                radius = 0.8f + random.nextFloat() * 1.4f,
                phase = random.nextFloat(),
                drift = random.nextFloat() * TAU
            )
        }
    }
    Canvas(modifier) {
        val t = time()
        val dot = 1.dp.toPx()
        val travel = size.height + 12f * dot
        for (f in flakes) {
            val y = ((t * f.speed + f.phase) % 1f) * travel - 6f * dot
            val x = f.x * size.width + sin(t * 0.6f + f.drift) * 8f * dot
            drawCircle(SnowWhite.copy(alpha = (0.28f + 0.14f * f.radius).coerceAtMost(0.7f)), f.radius * dot, Offset(x, y))
        }
    }
}
