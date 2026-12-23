package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.pulsarrm.nativeplayer.AnimationPreference
import com.pulsarrm.nativeplayer.ArtSize
import com.pulsarrm.nativeplayer.MusicTrack
import com.pulsarrm.nativeplayer.PlayerViewModel
import java.io.File

/**
 * Estado del Canvas del reproductor grande (Native u Original): solo «¿está a pantalla completa?».
 *
 * El Canvas tiene dos presentaciones independientes:
 * - [CanvasCard]: el vídeo ocupa el hueco de la portada dentro del reproductor.
 * - [CanvasFullscreen]: un visor aparte, en su propia ventana, que cubre toda la pantalla (sin los elementos del
 *   reproductor) y se cierra con Atrás, con el gesto de retroceso, con la «X» o tocando.
 *
 * Nunca hay dos reproductores de vídeo a la vez: mientras el visor está abierto la tarjeta muestra solo la portada
 * estática y su reproductor se libera. La música es independiente de todo esto y no se interrumpe.
 */
@Stable
class CanvasStageState internal constructor(private val state: MutableState<Boolean>) {
    /** true = Canvas a pantalla completa. */
    var expanded: Boolean
        get() = state.value
        set(value) { state.value = value }
}

/** [active] = la canción actual tiene un Canvas que mostrar. Sin Canvas el visor se cierra siempre. */
@Composable
fun rememberCanvasStage(active: Boolean): CanvasStageState {
    // rememberSaveable: tras girar el teléfono (la actividad se recrea) el visor sigue abierto.
    val state = rememberSaveable { mutableStateOf(false) }
    val stage = remember(state) { CanvasStageState(state) }
    LaunchedEffect(active) { if (!active) stage.expanded = false }
    return stage
}

/**
 * Canvas integrado en el reproductor: ocupa el hueco de la portada (vertical 9:16 sin sobrepasar
 * [maxWidth] × [maxHeight]). Tocar el vídeo o el icono de ampliar abre el visor a pantalla completa; no abre el
 * editor ni ninguna otra acción del reproductor. La portada estática queda detrás como respaldo.
 */
@Composable
fun CanvasCard(
    vm: PlayerViewModel,
    stage: CanvasStageState,
    track: MusicTrack?,
    file: File,
    maxWidth: Dp,
    maxHeight: Dp,
    corner: Dp,
    modifier: Modifier = Modifier
) {
    val width = minOf(maxWidth, maxHeight * 9f / 16f)
    Box(
        modifier
            .size(width, maxHeight)
            .clip(RoundedCornerShape(corner))
            .semantics { contentDescription = tr("Canvas. Toca para ver a pantalla completa") }
            .clickable { stage.expanded = true }
    ) {
        Cover(track, Modifier.fillMaxSize(), 0.dp, ArtSize.LARGE)
        // Con el visor abierto la tarjeta no decodifica: un solo reproductor de vídeo a la vez.
        if (!stage.expanded) {
            LoopingVideo(
                file = file,
                playing = vm.isPlaying && vm.animationPreference != AnimationPreference.OFF,
                modifier = Modifier.fillMaxSize(),
                fit = VideoFit.CROP,
                onError = { vm.reportMotionMediaError(file) }
            )
        }
        // Icono de ampliar: zona táctil de 44 dp que hace lo mismo que tocar el vídeo.
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
                .size(44.dp)
                .clip(CircleShape)
                .clickable { stage.expanded = true },
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier.size(32.dp).background(Color.Black.copy(alpha = 0.38f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Fullscreen, contentDescription = tr("Ver Canvas a pantalla completa"), tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * Visor del Canvas a pantalla completa: una ventana propia (no una ampliación de la tarjeta) con fondo negro, sin
 * barras del sistema y sin ningún elemento del reproductor. Respeta la proporción del vídeo: lo llena cuando el recorte
 * es pequeño y, si la proporción difiere mucho (vídeo horizontal en vertical o al revés), lo muestra entero con bandas
 * ([VideoFit.SMART]); nunca lo estira. Se cierra con Atrás o el gesto de retroceso (el diálogo lo gestiona), con la «X»
 * o tocando; al cerrar se vuelve al reproductor tal como estaba, con la misma canción y la misma posición.
 */
@Composable
fun CanvasFullscreen(vm: PlayerViewModel, stage: CanvasStageState, file: File?) {
    if (!stage.expanded || file == null) return
    val close = { stage.expanded = false }
    val interaction = remember { MutableInteractionSource() }
    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false
        )
    ) {
        ImmersiveDialogWindow()
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .semantics { contentDescription = tr("Canvas a pantalla completa. Toca para volver") }
                .clickable(interactionSource = interaction, indication = null) { close() }
        ) {
            LoopingVideo(
                file = file,
                // Es una visualización pedida expresamente: no depende de que suene música, pero sí respeta
                // «animaciones desactivadas» y el Ahorro de batería (LoopingVideo).
                playing = vm.animationPreference != AnimationPreference.OFF,
                modifier = Modifier.fillMaxSize(),
                fit = VideoFit.SMART,
                onError = { vm.reportMotionMediaError(file) }
            )
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(8.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.40f))
                    .clickable { close() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Close, contentDescription = tr("Cerrar Canvas"), tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
    }
}

/** Configura la ventana del diálogo: de borde a borde, sobre el recorte de pantalla y sin barras del sistema. */
@Composable
private fun ImmersiveDialogWindow() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (window != null) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val attributes = window.attributes
                attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                window.attributes = attributes
            }
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { }
    }
}
