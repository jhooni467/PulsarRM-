package com.pulsarrm.nativeplayer.ui

import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.composed
import androidx.compose.ui.layout.layout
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
 * Hace que la capa superpuesta sea la destinataria de los toques, de modo que no lleguen a la pantalla de debajo.
 *
 * No consume ningún evento a propósito: consumir aquí los movimientos (antes de superar el umbral de arrastre) hacía que las
 * listas y columnas desplazables de dentro cancelaran el gesto, y por eso la cola, las letras o el ecualizador no se
 * desplazaban bien. Basta con estar en el árbol de entrada: las capas hermanas de debajo ya no reciben el toque, y la
 * pantalla base se bloquea además con [lockInput].
 */
fun Modifier.captureAllTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Main)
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
fun Modifier.screenInsetsPadding(): Modifier = composed { stableSystemBarsPadding().imePadding() }

/**
 * Márgenes de las barras visibles y del recorte de la cámara. Si la barra de estado está oculta no se reserva su hueco.
 */
@Composable
fun Modifier.stableSystemBarsPadding(): Modifier =
    windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))

/** Alto de la zona superior del sistema, para usarlo como relleno de contenido (así las listas no se cortan ahí). */
@Composable
fun topInset(): androidx.compose.ui.unit.Dp =
    WindowInsets.statusBars.union(WindowInsets.displayCutout).asPaddingValues().calculateTopPadding()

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
                .themedBackground()
                .captureAllTouches()
        ) {
            content()
        }
    }
}

/**
 * Extiende una fila horizontal hasta los bordes de la pantalla aunque su lista tenga margen [margin]. Sin esto, las tarjetas
 * se cortan en seco en el margen y dejan un borde vertical visible.
 */
fun Modifier.fullBleed(margin: androidx.compose.ui.unit.Dp): Modifier = layout { measurable, constraints ->
    val extra = margin.roundToPx()
    val width = constraints.maxWidth + extra * 2
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}
