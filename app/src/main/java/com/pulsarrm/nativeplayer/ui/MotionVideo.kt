package com.pulsarrm.nativeplayer.ui

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.TextureView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import com.pulsarrm.nativeplayer.AnimationPreference
import com.pulsarrm.nativeplayer.ArtSize
import com.pulsarrm.nativeplayer.MusicTrack
import com.pulsarrm.nativeplayer.PlayerViewModel
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/** true mientras la app está al menos en estado «started»; evita decodificar vídeo en segundo plano. */
@Composable
private fun rememberAppStarted(): Boolean {
    val owner = LocalLifecycleOwner.current
    var started by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ ->
            started = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return started
}

/** Cómo se acomoda un vídeo dentro de su área. Nunca se deforma: solo cambia lo que sobra o lo que falta. */
enum class VideoFit {
    /** Llena toda el área con recorte proporcional centrado (Canvas, portadas cuadradas, fondos). */
    CROP,

    /** Se ve entero, con bandas si la proporción no coincide. */
    FIT,

    /**
     * Pantalla completa: llena el área si recortar es poco (un vídeo vertical en un teléfono) y, si la proporción
     * difiere mucho (un vídeo horizontal en vertical), lo muestra entero con bandas. Nunca deforma.
     */
    SMART
}

/** Con [VideoFit.SMART], diferencia máxima entre proporciones (>1) que todavía se resuelve recortando. */
private const val SMART_MAX_MISMATCH = 1.4f

/** Reintentos seguidos tras un error de reproducción antes de rendirse y avisar (se reinician con el primer fotograma). */
private const val MAX_PLAYBACK_RETRIES = 3

/**
 * Vídeo en bucle y sin sonido. Usa su propio ExoPlayer con la pista de audio desactivada y sin foco de audio, así
 * que nunca interfiere con la música ni con el ecualizador.
 */
@Composable
fun LoopingVideo(
    file: File,
    playing: Boolean,
    modifier: Modifier = Modifier,
    fit: VideoFit = VideoFit.CROP,
    onError: (() -> Unit)? = null
) {
    LoopingVideo(
        uri = Uri.fromFile(file),
        sourceKey = "${file.absolutePath}@${file.lastModified()}",
        playing = playing,
        modifier = modifier,
        fit = fit,
        onError = onError
    )
}

/**
 * Reproductor de vídeo y su estado de liberación. Es un [RememberObserver]: Compose lo libera cuando la
 * composición lo olvida o la abandona (p. ej. una transición interrumpida), así que ningún ExoPlayer queda vivo sin
 * dueño aunque el efecto que lo liberaba no llegara a ejecutarse.
 */
private class VideoHandle(val player: ExoPlayer) : RememberObserver {
    var released = false
        private set

    fun release() {
        if (released) return
        released = true
        player.release()
    }

    override fun onRemembered() = Unit
    override fun onForgotten() = release()
    override fun onAbandoned() = release()
}

/**
 * ExoPlayer exclusivo para vídeos decorativos: sin pista de audio, volumen 0 y, de forma explícita, sin foco de
 * audio ni pausa por auriculares desconectados. Así nunca compite con la música ni con el ecualizador.
 */
private fun buildSilentPlayer(context: Context, uri: Uri): ExoPlayer =
    ExoPlayer.Builder(context)
        .setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ false)
        .setHandleAudioBecomingNoisy(false)
        .build()
        .apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .build()
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
        }

/**
 * Versión con cualquier URI legible (por ejemplo content:// con permiso persistente) y opacidad.
 *
 * - **Proporciones:** un TextureView estira el fotograma al tamaño de la vista (el modo de escalado del códec solo
 *   afecta a superficies), así que la vista se dimensiona con la relación de aspecto real del vídeo y el
 *   contenedor recorta lo que sobre. Mientras no se conoce el tamaño o no hay primer fotograma la vista es
 *   transparente y se ve lo que haya debajo (la portada), nunca una superficie negra.
 * - **Un solo reproductor por vídeo:** se crea cuando cambia [sourceKey] y lo libera Compose al olvidarlo
 *   ([VideoHandle]). La superficie se conecta UNA vez por vista: antes se reasignaba en cada recomposición (cada
 *   fotograma durante el fundido de entrada), recreando la superficie del códec, una causa de congelaciones.
 * - **Ciclo de vida:** decodifica solo con la app al menos «started», con [playing] activo y sin el Ahorro de batería
 *   del sistema. Al pasar la app a segundo plano se pausa en el acto y se reanuda al volver; el observador del ciclo
 *   de vida actúa de inmediato porque Compose deja de recomponer con la app detenida. Con [releaseInBackground] el
 *   reproductor además se libera por completo y se crea uno nuevo al volver.
 * - **Audio:** sin pista de audio, volumen 0 y sin foco de audio (ver [buildSilentPlayer]).
 * - **Errores y bloqueos:** un fallo se reintenta hasta [MAX_PLAYBACK_RETRIES] veces con una pausa creciente y el
 *   contador se reinicia al renderizar un fotograma, de modo que un fallo suelto después de muchos ciclos no agota el
 *   presupuesto. Si el bucle llegara a «terminado» se reinicia. Solo tras agotar los reintentos se avisa con
 *   [onError] (la interfaz entonces muestra la portada estática y la animación se reintenta más tarde).
 */
@Composable
fun LoopingVideo(
    uri: Uri,
    sourceKey: Any,
    playing: Boolean,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    fit: VideoFit = VideoFit.CROP,
    releaseInBackground: Boolean = false,
    onError: (() -> Unit)? = null
) {
    val reportError by rememberUpdatedState(onError)
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val started = rememberAppStarted()
    val powerSave = rememberPowerSaveMode()
    val shouldPlay = playing && !powerSave
    val currentShouldPlay by rememberUpdatedState(shouldPlay)
    // Sube al volver a primer plano cuando el reproductor se liberó en segundo plano: crea uno nuevo.
    var generation by remember(sourceKey) { mutableIntStateOf(0) }
    val handle = remember(sourceKey, generation) { VideoHandle(buildSilentPlayer(context, uri)) }
    val player = handle.player
    // Relación de aspecto mostrada (ancho / alto); 0 mientras se desconoce.
    var aspect by remember(handle) { mutableFloatStateOf(0f) }
    var firstFrame by remember(handle) { mutableStateOf(false) }
    // Vista a la que ya está conectado este reproductor (se conecta una sola vez).
    val attachedView = remember(handle) { arrayOfNulls<TextureView>(1) }
    // Si el vídeo arranca con un tramo sin movimiento, se reproduce en bucle solo la parte animada.
    androidx.compose.runtime.LaunchedEffect(handle) {
        val window = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.pulsarrm.nativeplayer.VideoTimingReader.window(context, uri, sourceKey.toString())
        }
        if (!window.isWholeFile && !handle.released) {
            val clipping = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(window.startUs / 1000)
            window.endUs?.let { clipping.setEndPositionMs(it / 1000) }
            handle.player.setMediaItem(MediaItem.Builder().setUri(uri).setClippingConfiguration(clipping.build()).build())
            handle.player.prepare()
        }
    }

    DisposableEffect(handle) {
        var retries = 0
        val retryHandler = Handler(Looper.getMainLooper())
        fun updateAspect(size: VideoSize) {
            aspect = if (size.width > 0 && size.height > 0) size.width * size.pixelWidthHeightRatio / size.height else 0f
        }
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) = updateAspect(videoSize)
            override fun onRenderedFirstFrame() {
                firstFrame = true
                retries = 0
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                // Con REPEAT_MODE_ONE no debería llegar a ENDED; si ocurre (decodificador que se pierde el bucle),
                // se vuelve al principio en lugar de dejar la animación congelada en el último fotograma.
                if (playbackState == Player.STATE_ENDED && !handle.released) player.seekToDefaultPosition()
            }
            override fun onPlayerError(error: PlaybackException) {
                if (handle.released) return
                if (retries < MAX_PLAYBACK_RETRIES) {
                    retries += 1
                    retryHandler.postDelayed({
                        if (!handle.released) {
                            player.seekToDefaultPosition()
                            player.prepare()
                        }
                    }, 250L * retries)
                } else {
                    reportError?.invoke()
                }
            }
        }
        player.addListener(listener)
        updateAspect(player.videoSize)
        onDispose {
            retryHandler.removeCallbacksAndMessages(null)
            if (!handle.released) player.removeListener(listener)
            handle.release()
        }
    }
    DisposableEffect(owner, handle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (releaseInBackground) {
                        handle.release()
                    } else if (!handle.released) {
                        player.playWhenReady = false
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (!handle.released) {
                        player.playWhenReady = currentShouldPlay
                    } else if (releaseInBackground) {
                        generation += 1
                    }
                }
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(handle, shouldPlay, started) { if (!handle.released) player.playWhenReady = shouldPlay && started }
    val reveal by animateFloatAsState(if (firstFrame) 1f else 0f, tween(220), label = "video-reveal")
    val shownAlpha = alpha * reveal
    Box(modifier.clipToBounds()) {
        AndroidView(
            modifier = Modifier.layout { measurable, constraints ->
                val containerW = constraints.maxWidth
                val containerH = constraints.maxHeight
                val bounded = containerW != Constraints.Infinity && containerH != Constraints.Infinity
                val videoAspect = aspect
                if (!bounded || videoAspect <= 0f || containerW == 0 || containerH == 0) {
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                } else {
                    val containerAspect = containerW.toFloat() / containerH
                    val widthDriven = when (fit) {
                        VideoFit.CROP -> videoAspect < containerAspect
                        VideoFit.FIT -> videoAspect >= containerAspect
                        VideoFit.SMART -> {
                            val mismatch = max(videoAspect / containerAspect, containerAspect / videoAspect)
                            if (mismatch <= SMART_MAX_MISMATCH) videoAspect < containerAspect else videoAspect >= containerAspect
                        }
                    }
                    val targetW = if (widthDriven) containerW else (containerH * videoAspect).roundToInt()
                    val targetH = if (widthDriven) (containerW / videoAspect).roundToInt() else containerH
                    val placeable = measurable.measure(Constraints.fixed(targetW.coerceAtLeast(1), targetH.coerceAtLeast(1)))
                    layout(containerW, containerH) {
                        placeable.place((containerW - placeable.width) / 2, (containerH - placeable.height) / 2)
                    }
                }
            },
            factory = { TextureView(it) },
            update = { view ->
                view.alpha = shownAlpha
                if (!handle.released && attachedView[0] !== view) {
                    player.setVideoTextureView(view)
                    attachedView[0] = view
                }
            }
        )
    }
}

/**
 * Portada del reproductor: imagen estática y, encima, la portada animada de la canción si existe.
 * El vídeo se recorta al cuadrado sin deformarse y la imagen estática queda siempre detrás: es lo que se ve mientras
 * carga, si se elimina la portada animada o si el vídeo no se puede reproducir (no hay huecos vacíos).
 *
 * [motion] = false para el contenido que está saliendo en una transición entre canciones: así no hay dos
 * decodificadores a la vez ni se ve vídeo antiguo sobre la canción nueva.
 */
@Composable
fun CoverWithMotion(
    vm: PlayerViewModel,
    track: MusicTrack?,
    modifier: Modifier,
    corner: Dp,
    size: ArtSize = ArtSize.LARGE,
    motion: Boolean = true
) {
    // Cada canción que entra da otra oportunidad a un vídeo que hubiera fallado antes.
    LaunchedEffect(track?.id) { vm.retryMotionMedia() }
    Box(modifier) {
        Cover(track, Modifier.fillMaxSize(), corner, size)
        val file = if (motion) track?.let { vm.activeAnimatedCoverFor(it.id) } else null
        if (file != null) {
            LoopingVideo(
                file = file,
                playing = vm.isPlaying && vm.animationPreference != AnimationPreference.OFF,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(corner)),
                fit = VideoFit.CROP,
                onError = { vm.reportMotionMediaError(file) }
            )
        }
    }
}
