package com.pulsarrm.nativeplayer.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import com.pulsarrm.nativeplayer.AnimationPreference
import com.pulsarrm.nativeplayer.PlayerViewModel
import kotlinx.coroutines.delay

/**
 * Anfitrión del «reinicio visual» controlado al activar o desactivar una experiencia.
 *
 * Reconstruye la interfaz una sola vez (`key(epoch)`) para que TODAS las secciones usen la identidad nueva, y lo hace
 * detrás de un velo con fundido para evitar parpadeos: el velo sube, se aplica el cambio pendiente y el velo baja.
 * Es un reinicio de la capa visual, no de la actividad: el ViewModel, el servicio y la reproducción de música
 * no se tocan, así que la música sigue sonando durante todo el proceso. Mientras dura el velo se bloquean los toques.
 */
@Composable
fun ExperienceRestartHost(vm: PlayerViewModel, content: @Composable () -> Unit) {
    val manager = vm.experiences
    val veil = remember { Animatable(0f) }
    val pending = manager.pendingSwitch
    val fadeMs = when (vm.animationPreference) {
        AnimationPreference.OFF -> 0
        AnimationPreference.REDUCED -> 120
        AnimationPreference.FULL -> 240
    }
    LaunchedEffect(pending) {
        val change = pending ?: return@LaunchedEffect
        if (fadeMs > 0) veil.animateTo(1f, tween(fadeMs)) else veil.snapTo(1f)
        change()
        // Un instante para que la interfaz nueva se componga detrás del velo antes de retirarlo.
        delay(80)
        if (fadeMs > 0) veil.animateTo(0f, tween(fadeMs + 120)) else veil.snapTo(0f)
        manager.finishSwitch()
    }
    Box(Modifier.fillMaxSize()) {
        key(manager.epoch) { content() }
        if (veil.value > 0.001f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = veil.value }
                    .background(MaterialTheme.colorScheme.background)
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            )
        }
    }
}
