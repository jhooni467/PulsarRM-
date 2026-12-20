package com.pulsarrm.nativeplayer.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import com.pulsarrm.nativeplayer.AnimationPreference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

val LocalAnimationPreference = staticCompositionLocalOf { AnimationPreference.FULL }

class MotionClock {
    val time = mutableFloatStateOf(0f)
    var users by mutableIntStateOf(0)
}

val LocalMotionClock = staticCompositionLocalOf { MotionClock() }

@Composable
fun ProvideMotion(preference: AnimationPreference, content: @Composable () -> Unit) {
    val clock = remember { MotionClock() }
    val active = preference != AnimationPreference.OFF && clock.users > 0
    LaunchedEffect(active, preference) {
        if (!active) return@LaunchedEffect
        val minFrameMs = if (preference == AnimationPreference.FULL) 24L else 66L
        val speed = if (preference == AnimationPreference.FULL) 1f else 0.48f
        var last = androidx.compose.runtime.withFrameNanos { it }
        while (true) {
            val now = androidx.compose.runtime.withFrameNanos { it }
            if (now - last >= minFrameMs * 1_000_000L) {
                clock.time.floatValue = (clock.time.floatValue + (now - last) / 1_000_000_000f * speed) % 600f
                last = now
            }
        }
    }
    CompositionLocalProvider(LocalMotionClock provides clock, LocalAnimationPreference provides preference, content = content)
}

@Composable
fun rememberMotionTime(): () -> Float {
    val clock = LocalMotionClock.current
    val preference = LocalAnimationPreference.current
    DisposableEffect(clock, preference) {
        val counted = preference != AnimationPreference.OFF
        if (counted) clock.users += 1
        onDispose { if (counted) clock.users -= 1 }
    }
    return { if (preference == AnimationPreference.OFF) 3f else clock.time.floatValue }
}

fun Modifier.pressScale(pressedScale: Float = 0.975f): Modifier = composed {
    val preference = LocalAnimationPreference.current
    if (preference == AnimationPreference.OFF) return@composed this
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (pressed) pressedScale else 1f,
        spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "pulsar-press-scale"
    )
    this.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            pressed = true
            do {
                val event = awaitPointerEvent(PointerEventPass.Final)
            } while (event.changes.any { it.pressed })
            pressed = false
        }
    }.graphicsLayer { scaleX = scale; scaleY = scale }
}

fun Modifier.depthTilt(maxDegrees: Float = 5f, elevationDp: Float = 13f): Modifier = composed {
    val preference = LocalAnimationPreference.current
    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }
    var pressed by remember { mutableStateOf(false) }
    val full = preference == AnimationPreference.FULL
    val x by animateFloatAsState(tiltX, spring(0.65f, Spring.StiffnessLow), label = "album-tilt-x")
    val y by animateFloatAsState(tiltY, spring(0.65f, Spring.StiffnessLow), label = "album-tilt-y")
    val scale by animateFloatAsState(if (pressed) 0.975f else 1f, spring(), label = "album-depth-scale")
    this.pointerInput(preference) {
        if (preference == AnimationPreference.OFF) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            pressed = true
            var point = down.position
            do {
                val event = awaitPointerEvent(PointerEventPass.Final)
                event.changes.firstOrNull()?.let { point = it.position }
                if (full) {
                    tiltY = ((point.x / size.width.coerceAtLeast(1).toFloat()) - 0.5f) * maxDegrees * 2f
                    tiltX = -((point.y / size.height.coerceAtLeast(1).toFloat()) - 0.5f) * maxDegrees * 2f
                }
            } while (event.changes.any { it.pressed && !it.isConsumed })
            pressed = false
            tiltX = 0f
            tiltY = 0f
        }
    }.graphicsLayer {
        rotationX = if (full) x else 0f
        rotationY = if (full) y else 0f
        cameraDistance = 14f * density
        scaleX = scale
        scaleY = scale
        shadowElevation = elevationDp * density
        shape = RoundedCornerShape(18.dp)
        clip = false
        ambientShadowColor = Color.Black
        spotShadowColor = Color.Black
    }
}

/**
 * true mientras el Ahorro de batería de Android está activo. Los vídeos decorativos (fondos, Canvas y portadas
 * animadas) se pausan en ese caso y muestran su fotograma; la música no se ve afectada.
 */
@Composable
fun rememberPowerSaveMode(): Boolean {
    val context = LocalContext.current
    var saving by remember(context) { mutableStateOf(isPowerSaveOn(context)) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                saving = isPowerSaveOn(context)
            }
        }
        // Es una difusión del sistema: se registra como exportada (con NOT_EXPORTED en Android < 13 no llegaría).
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_EXPORTED
        )
        saving = isPowerSaveOn(context)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return saving
}

private fun isPowerSaveOn(context: Context): Boolean =
    runCatching { (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true }
        .getOrDefault(false)
