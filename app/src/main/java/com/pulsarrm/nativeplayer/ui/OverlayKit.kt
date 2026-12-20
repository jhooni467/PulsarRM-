package com.pulsarrm.nativeplayer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics

/** true mientras la pantalla base está tapada por una pantalla superpuesta. */
val LocalBaseCovered = compositionLocalOf { false }

/** Estado de visibilidad que permanece activo durante las animaciones de entrada y salida. */
@Composable
fun rememberOverlayState(visible: Boolean): MutableTransitionState<Boolean> {
    val state = remember { MutableTransitionState(visible) }
    state.targetState = visible
    return state
}

/** La capa está visible, entrando o saliendo. */
val MutableTransitionState<Boolean>.isOverlayActive: Boolean
    get() = currentState || targetState

/**
 * Captura los toques que no hayan sido gestionados por los controles de la pantalla superpuesta.
 * Evita que toques en zonas vacías lleguen a la pantalla que queda debajo.
 */
fun Modifier.captureAllTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            event.changes.forEach { change -> if (!change.isConsumed) change.consume() }
        }
    }
}

/**
 * Bloquea los toques y la semántica accesible del árbol base desde el primer fotograma de apertura
 * hasta que termina la animación de cierre.
 */
fun Modifier.lockInput(locked: Boolean): Modifier =
    if (!locked) {
        this
    } else {
        this
            .clearAndSetSemantics { }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { change -> change.consume() }
                    }
                }
            }
    }

/** Respeta barra de estado, recortes de cámara, navegación y teclado en pantallas completas. */
@Composable
fun Modifier.screenInsetsPadding(): Modifier = windowInsetsPadding(WindowInsets.safeDrawing)

/** Capa de pantalla completa con fondo opaco y captura de los toques restantes. */
@Composable
fun OverlayLayer(
    state: MutableTransitionState<Boolean>,
    enter: EnterTransition,
    exit: ExitTransition,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(visibleState = state, enter = enter, exit = exit) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .captureAllTouches()
        ) {
            content()
        }
    }
}
