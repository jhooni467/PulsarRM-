package com.pulsarrm.nativeplayer

import android.app.PendingIntent
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var player: ExoPlayer? = null
    private var crossfadePlayer: ExoPlayer? = null

    private val handler = Handler(Looper.getMainLooper())
    private var crossfadeEnabled = false
    private var crossfadeSeconds = 4
    private var gaplessEnabled = true
    // Crossfade en tres fases: (1) el segundo deck deja lista la siguiente pista, en pausa; (2) fundido, con el volumen
    // calculado a partir de lo que le queda a la pista actual (así el fundido termina justo con ella, también si el usuario
    // pausa, busca o la cola cambia); (3) traspaso: el deck principal ya está en la pista siguiente y se coloca en la
    // posición del segundo deck SIN cortar el sonido de este hasta que el principal suena.
    private var crossfadeFromIndex = C.INDEX_UNSET
    private var crossfadeToIndex = C.INDEX_UNSET
    private var crossfadeDurationMs = 0L
    private var crossfadeFading = false
    private var crossfadeFadeStartedAt = 0L
    private var deckStalledSince = 0L
    private var crossfadeSuppressedMediaId: String? = null // pista cuyo crossfade falló: no se reintenta en bucle
    private var handoverActive = false
    private var handoverMediaId: String? = null
    private var handoverStartedAt = 0L
    private var handoverBlendStartedAt = 0L
    private var handoverOwnSeekPending = false
    private var handoverTargetMs = 0L
    private var seekLatencyMs = DEFAULT_SEEK_LATENCY_MS

    // Recuperación de errores de reproducción: una pista defectuosa no debe dejar la cola detenida.
    private var consecutiveErrors = 0
    private var retriedMediaId: String? = null
    private var lastPositionSaveAt = 0L
    private val qualifier = PlayQualifier()
    private var lastListenTick = 0L

    private var sleepTimerMode = "none"
    private var sleepTimerEndAtMs = 0L
    private var timerFadeStartedAt = 0L
    private var timerFadeDurationMs = 0L
    private var timerStartVolume = 1f

    private val mixTicker = object : Runnable {
        override fun run() {
            updateCrossfade()
            updateSleepTimer()
            savePositionPeriodically()
            countListening()
            watchCalls()
            // Durante el fundido y el traspaso se actualiza más a menudo para que el volumen cambie sin escalones; en
            // pausa y sin temporizador, mucho menos (batería).
            val idle = player?.isPlaying != true && !handoverActive && sleepTimerMode == "none"
            handler.postDelayed(this, if (crossfadeFading || handoverActive) FAST_TICK_MS else if (idle) IDLE_TICK_MS else TICK_MS)
        }
    }

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(ACTION_UPDATE_PLAYBACK_OPTIONS, Bundle.EMPTY))
                .add(SessionCommand(ACTION_SET_SLEEP_TIMER, Bundle.EMPTY))
                .add(SessionCommand(ACTION_CANCEL_SLEEP_TIMER, Bundle.EMPTY))
                .add(SessionCommand(ACTION_ENQUEUE, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .build()
        }

        /** Si Android cerró el servicio, los auriculares o la notificación pueden retomar la cola guardada. */
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val saved = QueueStore.load(this@PlaybackService)
                ?: return Futures.immediateFailedFuture(UnsupportedOperationException("No hay cola guardada"))
            return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(saved.items, saved.index, saved.position))
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_UPDATE_PLAYBACK_OPTIONS -> {
                    applyGameMode()
                    gaplessEnabled = args.getBoolean(ARG_GAPLESS, true)
                    crossfadeEnabled = args.getBoolean(ARG_CROSSFADE, false)
                    crossfadeSeconds = args.getInt(ARG_CROSSFADE_SECONDS, 4).coerceIn(1, 12)
                    player?.setPreloadConfiguration(
                        if (gaplessEnabled) ExoPlayer.PreloadConfiguration(GAPLESS_PRELOAD_US)
                        else ExoPlayer.PreloadConfiguration.DEFAULT
                    )
                    if (!crossfadeEnabled) cancelCrossfade()
                }
                ACTION_SET_SLEEP_TIMER -> {
                    when (args.getString(ARG_TIMER_MODE, "time")) {
                        "track" -> startSleepTimerAtTrackEnd()
                        else -> startSleepTimer(args.getLong(ARG_TIMER_END_AT, 0L))
                    }
                }
                ACTION_CANCEL_SLEEP_TIMER -> cancelSleepTimer()
                ACTION_ENQUEUE -> enqueueInPlaybackOrder(args)
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    override fun onCreate() {
        super.onCreate()
        val preferences = getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
        NativeAudioProcessing.load(this)
        AudioRouteMonitor.start(this)
        gaplessEnabled = preferences.getBoolean(KEY_GAPLESS_PLAYBACK, true)
        crossfadeEnabled = preferences.getBoolean(KEY_CROSSFADE_ENABLED, false)
        crossfadeSeconds = preferences.getInt(KEY_CROSSFADE_SECONDS, 4).coerceIn(1, 12)
        sleepTimerMode = preferences.getString(KEY_SLEEP_TIMER_MODE, "none") ?: "none"
        sleepTimerEndAtMs = preferences.getLong(KEY_SLEEP_TIMER_END_AT, 0L)
        if (sleepTimerMode == "track") {
            // «Al terminar la canción» solo vale para la sesión en la que se activó. Si el servicio se
            // vuelve a crear, un valor viejo haría que la música se pausara sola al final de cada tema.
            sleepTimerMode = "none"
            preferences.edit()
                .remove(KEY_SLEEP_TIMER_MODE)
                .remove(KEY_SLEEP_TIMER_PREVIOUS_REPEAT)
                .apply()
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        val audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        val sessionId = audioManager.generateAudioSessionId()

        val mainPlayer = ExoPlayer.Builder(this, PulsarRenderersFactory(this, analyzeBeat = true))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        mainPlayer.setPreloadConfiguration(
            if (gaplessEnabled) ExoPlayer.PreloadConfiguration(GAPLESS_PRELOAD_US)
            else ExoPlayer.PreloadConfiguration.DEFAULT
        )
        if (sessionId > 0) {
            mainPlayer.setAudioSessionId(sessionId)
            NativeAudioEqualizer.attach(this, sessionId)
        }
        mainPlayer.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                if (handoverActive) {
                    // Durante el traspaso solo cambia de pista alguien externo (el usuario, un error): se abandona el traspaso.
                    if (mediaItem?.mediaId != handoverMediaId) cancelCrossfade()
                    return
                }
                crossfadeSuppressedMediaId = null
                val activePlayer = player
                val nextDeck = crossfadePlayer
                if (
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                    crossfadeFading &&
                    activePlayer?.currentMediaItemIndex == crossfadeToIndex &&
                    nextDeck?.isPlaying == true
                ) {
                    beginHandover()
                } else {
                    cancelCrossfade()
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (!handoverActive || reason != Player.DISCONTINUITY_REASON_SEEK) return
                // Nuestra propia búsqueda del traspaso no cuenta; una búsqueda del usuario abandona el traspaso.
                if (handoverOwnSeekPending) handoverOwnSeekPending = false else cancelCrossfade()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    NativeAudioEqualizer.retryIfUnavailable()
                    AudioRouteMonitor.refresh()
                    consecutiveErrors = 0
                    retriedMediaId = null
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                recoverFromPlayerError(error)
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady && sleepTimerMode == "track" &&
                    reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM
                ) {
                    finishSleepTimer()
                }
                if (!playWhenReady) cancelCrossfade()
            }
        })
        if (sleepTimerMode == "track") {
            mainPlayer.repeatMode = Player.REPEAT_MODE_OFF
            mainPlayer.setPauseAtEndOfMediaItems(true)
        }
        // Si el sistema cerró el proceso, se recupera la cola (en pausa) antes de registrar los avisos.
        if (mainPlayer.mediaItemCount == 0) runCatching { QueueStore.restore(this, mainPlayer) }
            .onFailure { Log.w(TAG, "No se pudo recuperar la cola guardada", it) }
        mainPlayer.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.contains(Player.EVENT_TIMELINE_CHANGED)) QueueStore.saveItems(this@PlaybackService, player)
                if (events.containsAny(
                        Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_PLAY_WHEN_READY_CHANGED,
                        Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED
                    )
                ) QueueStore.savePosition(this@PlaybackService, player)
            }

            // Interrupción temporal (llamada, asistente): el reproductor principal se pausa solo y vuelve después; el
            // segundo deck del fundido no gestiona el foco de audio, así que se detiene aquí.
            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                qualifier.start(mediaItem?.mediaId) // también al repetir la misma canción: es otra escucha
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && mainPlayer.shuffleModeEnabled) reshuffleFromCurrent()
            }

            // Al activar el aleatorio o cargar otra lista con él puesto, el ciclo empieza en la canción actual.
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                if (shuffleModeEnabled) reshuffleFromCurrent()
            }

            override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
                if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) cancelCrossfade()
            }
        })
        player = mainPlayer
        applyGameMode()

        // A second silent deck is used only during an enabled crossfade. Both decks share
        // the same audio session so Android's equalizer remains attached to the combined output.
        crossfadePlayer = ExoPlayer.Builder(this, PulsarRenderersFactory(this))
            .setAudioAttributes(audioAttributes, false)
            .setHandleAudioBecomingNoisy(false)
            .build()
            .also {
                if (sessionId > 0) it.setAudioSessionId(sessionId)
                it.volume = 0f
                it.addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        // Si falla la pista del segundo deck no se toca la reproducción principal: sigue con su transición normal.
                        Log.w(TAG, "Error en el segundo deck (${error.errorCodeName}); se omite el crossfade de esta pista", error)
                        crossfadeSuppressedMediaId = player?.currentMediaItem?.mediaId
                        cancelCrossfade()
                    }
                })
            }

        val openApp = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, openApp,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        mediaSession = MediaSession.Builder(this, mainPlayer)
            .setSessionActivity(pendingIntent)
            .setCallback(sessionCallback)
            .setBitmapLoader(CacheBitmapLoader(SystemArtwork(this)))
            .build()

        handler.post(mixTicker)
    }

    /**
     * Tras un error Media3 deja el reproductor parado (STATE_IDLE) aunque haya más canciones en la cola.
     * Los fallos transitorios del decodificador o de la salida de audio se reintentan una vez en la misma
     * posición; si persisten, o el archivo está dañado, se pasa a la siguiente canción conservando
     * playWhenReady. Si fallan varias seguidas se detiene para no entrar en un bucle.
     */
    private fun recoverFromPlayerError(error: PlaybackException) {
        val active = player ?: return
        Log.e(TAG, "Error de reproducción (${error.errorCodeName}) en ${active.currentMediaItem?.mediaId}", error)
        cancelCrossfade()

        val mediaId = active.currentMediaItem?.mediaId
        val transient = error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED
        if (transient && mediaId != null && retriedMediaId != mediaId) {
            retriedMediaId = mediaId
            active.prepare()
            return
        }

        consecutiveErrors++
        if (consecutiveErrors > MAX_CONSECUTIVE_ERRORS || consecutiveErrors > active.mediaItemCount) {
            Log.w(TAG, "Demasiados errores seguidos; se detiene la reproducción.")
            return
        }
        if (active.hasNextMediaItem()) {
            active.seekToNextMediaItem()
            active.prepare()
        }
    }

    private fun updateCrossfade() {
        val main = player ?: return
        val nextPlayer = crossfadePlayer ?: return
        if (handoverActive) {
            updateHandover(main, nextPlayer)
            return
        }

        if (!crossfadeEnabled || sleepTimerMode == "track" || !main.isPlaying || main.repeatMode == Player.REPEAT_MODE_ONE) {
            if (crossfadeToIndex != C.INDEX_UNSET) cancelCrossfade()
            return
        }

        val duration = main.duration
        val nextIndex = main.nextMediaItemIndex
        if (duration <= MIN_CROSSFADE_TRACK_MS || nextIndex == C.INDEX_UNSET ||
            nextIndex !in 0 until main.mediaItemCount ||
            nextIndex == main.currentMediaItemIndex
        ) {
            if (crossfadeToIndex != C.INDEX_UNSET) cancelCrossfade()
            return
        }

        val fadeMs = (crossfadeSeconds * 1_000L).coerceAtMost(duration / 2L).coerceAtLeast(500L)
        val remaining = duration - main.currentPosition
        val currentId = main.currentMediaItem?.mediaId

        if (crossfadeToIndex != C.INDEX_UNSET) {
            // La cola cambió (orden aleatorio, pista insertada…) o el usuario retrocedió: se empieza de cero.
            if (main.currentMediaItemIndex != crossfadeFromIndex || nextIndex != crossfadeToIndex ||
                remaining > fadeMs + PREPARE_AHEAD_MS + SEEK_BACK_MARGIN_MS
            ) {
                cancelCrossfade()
                return
            }
            if (!crossfadeFading) {
                if (remaining > fadeMs) return // el segundo deck espera, ya preparado, a que llegue el momento
                if (nextPlayer.playbackState == Player.STATE_READY) {
                    crossfadeFading = true
                    crossfadeFadeStartedAt = SystemClock.elapsedRealtime()
                    deckStalledSince = 0L
                    nextPlayer.volume = 0f
                    nextPlayer.play()
                } else if (remaining < fadeMs - DECK_READY_GRACE_MS.coerceAtMost(fadeMs / 2L) ||
                    nextPlayer.playbackState == Player.STATE_IDLE
                ) {
                    // El segundo deck no llegó a tiempo: se renuncia al crossfade en esta pista (transición normal).
                    crossfadeSuppressedMediaId = currentId
                    cancelCrossfade()
                }
                return
            }
            // Fundido: el progreso sale de lo que queda de la pista actual; termina justo cuando ella termina.
            if (!nextPlayer.isPlaying) {
                val now = SystemClock.elapsedRealtime()
                if (deckStalledSince == 0L) deckStalledSince = now
                if (now - deckStalledSince > DECK_STALL_LIMIT_MS) {
                    crossfadeSuppressedMediaId = currentId
                    cancelCrossfade()
                }
            } else {
                deckStalledSince = 0L
            }
            val progress = (1f - remaining.toFloat() / crossfadeDurationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
            main.volume = 1f - progress
            nextPlayer.volume = progress
            return
        }

        if (currentId != null && currentId == crossfadeSuppressedMediaId) {
            // Ya falló en esta pista; se vuelve a permitir si el usuario retrocede lo bastante.
            if (remaining > fadeMs + PREPARE_AHEAD_MS + SEEK_BACK_MARGIN_MS) crossfadeSuppressedMediaId = null
            return
        }
        if (remaining <= fadeMs + PREPARE_AHEAD_MS) prepareNextDeck(main, nextPlayer, nextIndex, fadeMs)
    }

    /** Deja la pista siguiente cargada y en pausa en el segundo deck, para que el fundido empiece sin esperas. */
    private fun prepareNextDeck(main: ExoPlayer, nextPlayer: ExoPlayer, nextIndex: Int, fadeMs: Long) {
        runCatching {
            crossfadeFromIndex = main.currentMediaItemIndex
            crossfadeToIndex = nextIndex
            crossfadeDurationMs = fadeMs
            crossfadeFading = false
            nextPlayer.playWhenReady = false
            nextPlayer.clearMediaItems()
            nextPlayer.volume = 0f
            nextPlayer.setMediaItem(main.getMediaItemAt(nextIndex))
            nextPlayer.prepare()
        }.onFailure {
            crossfadeSuppressedMediaId = main.currentMediaItem?.mediaId
            cancelCrossfade()
        }
    }

    /**
     * La cola ya pasó de forma natural a la pista siguiente en el deck principal (en silencio, porque el fundido lo dejó a
     * volumen 0). Se coloca allí donde va el segundo deck, sumando el tiempo que tarda una búsqueda, y el segundo deck sigue
     * sonando hasta que el principal está listo: no hay hueco. Después se mezclan ~100 ms y se libera el segundo deck.
     */
    private fun beginHandover() {
        val main = player ?: return
        val nextPlayer = crossfadePlayer ?: return
        val nextIndex = crossfadeToIndex
        if (nextIndex !in 0 until main.mediaItemCount ||
            main.currentMediaItemIndex != nextIndex ||
            !nextPlayer.isPlaying
        ) {
            cancelCrossfade()
            return
        }
        handoverActive = true
        handoverMediaId = main.currentMediaItem?.mediaId
        handoverStartedAt = SystemClock.elapsedRealtime()
        handoverBlendStartedAt = 0L
        handoverOwnSeekPending = true
        main.volume = 0f
        nextPlayer.volume = 1f
        handoverTargetMs = nextPlayer.currentPosition.coerceAtLeast(0L) + seekLatencyMs
        main.seekTo(nextIndex, handoverTargetMs)
    }

    private fun updateHandover(main: ExoPlayer, nextPlayer: ExoPlayer) {
        val now = SystemClock.elapsedRealtime()
        if (main.currentMediaItem?.mediaId != handoverMediaId || !main.playWhenReady) {
            cancelCrossfade()
            return
        }
        if (handoverOwnSeekPending && now - handoverStartedAt > 500L) handoverOwnSeekPending = false
        if (handoverBlendStartedAt == 0L) {
            // Listo cuando el principal suena y ya está en la zona a la que lo mandamos (no en el principio de la pista).
            val ready = main.playbackState == Player.STATE_READY && main.isPlaying &&
                main.currentPosition >= handoverTargetMs - 100L
            if (ready) {
                // Se aprende lo que tarda una búsqueda para colocar mejor el deck principal la próxima vez.
                val measured = now - handoverStartedAt
                seekLatencyMs = ((seekLatencyMs * 3 + measured) / 4).coerceIn(40L, 600L)
                handoverBlendStartedAt = now
            } else if (now - handoverStartedAt > HANDOVER_TIMEOUT_MS) {
                // El principal no llegó a ponerse en marcha: se coloca donde va el segundo deck y se libera este.
                main.seekTo(main.currentMediaItemIndex, nextPlayer.currentPosition.coerceAtLeast(0L))
                finishHandover()
            } else {
                // El segundo deck sigue sonando a pleno volumen mientras el principal se coloca.
                nextPlayer.volume = 1f
            }
            return
        }
        val t = ((now - handoverBlendStartedAt).toFloat() / HANDOVER_BLEND_MS).coerceIn(0f, 1f)
        main.volume = t
        nextPlayer.volume = 1f - t
        if (t >= 1f) finishHandover()
    }

    private fun finishHandover() {
        val main = player
        main?.volume = 1f
        handoverActive = false
        handoverMediaId = null
        handoverOwnSeekPending = false
        crossfadePlayer?.let {
            it.pause()
            it.clearMediaItems()
            it.volume = 0f
        }
        clearCrossfadeState()
    }

    private fun cancelCrossfade() {
        val main = player
        val nextPlayer = crossfadePlayer
        main?.volume = 1f
        nextPlayer?.let {
            it.pause()
            it.clearMediaItems()
            it.volume = 0f
        }
        handoverActive = false
        handoverMediaId = null
        handoverOwnSeekPending = false
        clearCrossfadeState()
    }

    private fun clearCrossfadeState() {
        crossfadeFromIndex = C.INDEX_UNSET
        crossfadeToIndex = C.INDEX_UNSET
        crossfadeDurationMs = 0L
        crossfadeFading = false
        crossfadeFadeStartedAt = 0L
        deckStalledSince = 0L
    }

    /**
     * «Reproducir a continuación» y «Añadir a la cola» respetando el orden real de reproducción. Con el orden aleatorio
     * activado, Media3 coloca las pistas nuevas en un sitio al azar de la secuencia; aquí se fija a continuación de la
     * actual o al final de la secuencia.
     */
    private fun enqueueInPlaybackOrder(args: Bundle) {
        val main = player ?: return
        val item = MediaItem.Builder()
            .setMediaId(args.getString(ARG_ITEM_ID) ?: return)
            .setUri(Uri.parse(args.getString(ARG_ITEM_URI) ?: return))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(args.getString(ARG_ITEM_TITLE))
                    .setArtist(args.getString(ARG_ITEM_ARTIST))
                    .setAlbumTitle(args.getString(ARG_ITEM_ALBUM))
                    .setArtworkUri(args.getString(ARG_ITEM_ARTWORK)?.let { Uri.parse(it) })
                    .build()
            )
            .build()
        val playNext = args.getBoolean(ARG_PLAY_NEXT, false)
        val count = main.mediaItemCount
        if (count == 0) {
            main.setMediaItem(item)
            main.prepare()
            return
        }
        if (!main.shuffleModeEnabled) {
            main.addMediaItem(if (playNext) main.currentMediaItemIndex + 1 else count, item)
            return
        }
        val timeline = main.currentTimeline
        val order = ArrayList<Int>(count + 1)
        var index = timeline.getFirstWindowIndex(true)
        while (index != C.INDEX_UNSET && order.size <= count) {
            order.add(index)
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true)
        }
        main.addMediaItem(count, item)
        if (order.size != count) return // línea de tiempo inesperada: se deja el comportamiento normal de Media3
        val position = if (playNext) order.indexOf(main.currentMediaItemIndex) + 1 else order.size
        order.add(position.coerceIn(0, order.size), count)
        main.setShuffleOrder(DefaultShuffleOrder(order.toIntArray(), System.nanoTime()))
    }

    private fun startSleepTimer(endAtMs: Long) {
        if (endAtMs <= System.currentTimeMillis()) {
            cancelSleepTimer()
            return
        }
        cancelSleepTimer()
        sleepTimerMode = "time"
        sleepTimerEndAtMs = endAtMs
        timerFadeStartedAt = 0L
        timerFadeDurationMs = 0L
        timerStartVolume = 1f
        player?.setPauseAtEndOfMediaItems(false)
        getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE).edit()
            .putString(KEY_SLEEP_TIMER_MODE, "time")
            .putLong(KEY_SLEEP_TIMER_END_AT, endAtMs)
            .apply()
    }

    private fun startSleepTimerAtTrackEnd() {
        cancelSleepTimer()
        val main = player ?: return
        sleepTimerMode = "track"
        sleepTimerEndAtMs = 0L
        timerFadeStartedAt = 0L
        timerFadeDurationMs = 0L
        timerStartVolume = 1f
        getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE).edit()
            .putString(KEY_SLEEP_TIMER_MODE, "track")
            .remove(KEY_SLEEP_TIMER_END_AT)
            .putInt(KEY_SLEEP_TIMER_PREVIOUS_REPEAT, main.repeatMode)
            .apply()
        main.repeatMode = Player.REPEAT_MODE_OFF
        main.setPauseAtEndOfMediaItems(true)
        cancelCrossfade()
    }

    private fun cancelSleepTimer() {
        // Stop any secondary deck before restoring the session player's normal volume.
        cancelCrossfade()
        val main = player
        if (sleepTimerMode == "track") {
            main?.setPauseAtEndOfMediaItems(false)
            val preferences = getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
            val previousRepeat = preferences.getInt(KEY_SLEEP_TIMER_PREVIOUS_REPEAT, Player.REPEAT_MODE_OFF)
            if (main != null && main.repeatMode == Player.REPEAT_MODE_OFF &&
                previousRepeat in Player.REPEAT_MODE_OFF..Player.REPEAT_MODE_ALL
            ) {
                main.repeatMode = previousRepeat
            }
        }
        sleepTimerMode = "none"
        sleepTimerEndAtMs = 0L
        timerFadeStartedAt = 0L
        timerFadeDurationMs = 0L
        timerStartVolume = 1f
        main?.volume = 1f
        getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE).edit()
            .remove(KEY_SLEEP_TIMER_END_AT)
            .remove(KEY_SLEEP_TIMER_MODE)
            .remove(KEY_SLEEP_TIMER_PREVIOUS_REPEAT)
            .apply()
    }

    private fun finishSleepTimer() {
        player?.pause()
        cancelSleepTimer()
    }

    private fun updateSleepTimer() {
        if (sleepTimerMode != "time" || sleepTimerEndAtMs <= 0L) return
        val main = player ?: return
        val remaining = sleepTimerEndAtMs - System.currentTimeMillis()
        if (remaining <= 0L) {
            main.pause()
            main.volume = 1f
            cancelSleepTimer()
            return
        }
        if (remaining <= TIMER_FADE_MS && timerFadeStartedAt == 0L && main.isPlaying) {
            // Preserve the current audible level if the timer starts during a crossfade.
            val audibleVolume = (main.volume + (crossfadePlayer?.volume ?: 0f)).coerceIn(0f, 1f)
            cancelCrossfade()
            timerStartVolume = audibleVolume
            main.volume = timerStartVolume
            timerFadeDurationMs = remaining.coerceAtLeast(1L)
            timerFadeStartedAt = SystemClock.elapsedRealtime()
        }
        if (timerFadeStartedAt > 0L && main.isPlaying) {
            val elapsed = SystemClock.elapsedRealtime() - timerFadeStartedAt
            val fraction = (elapsed.toFloat() / timerFadeDurationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
            main.volume = timerStartVolume * (1f - fraction)
            if (fraction >= 1f) {
                main.pause()
                main.volume = 1f
                cancelSleepTimer()
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    private var gameMode = false
    private var pausedForCall = false

    /**
     * «Modo juego»: la música no pide ni atiende el foco de audio (un juego que lo pida ya no la pausa; suenan a la vez).
     * Las llamadas se siguen respetando vigilando el modo de audio del teléfono.
     */
    private fun applyGameMode() {
        val main = player ?: return
        val prefs = getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
        val enabled = prefs.getBoolean("game_mode", false)
        NativeAudioProcessing.gameGain = if (enabled) prefs.getInt("game_volume", 100).coerceIn(30, 100) / 100f else 1f
        if (enabled == gameMode) return
        gameMode = enabled
        val attributes = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        main.setAudioAttributes(attributes, !enabled)
    }

    private fun watchCalls() {
        val main = player ?: return
        if (!gameMode) { pausedForCall = false; return }
        val inCall = (getSystemService(AUDIO_SERVICE) as AudioManager).mode != AudioManager.MODE_NORMAL
        if (inCall && main.isPlaying) {
            pausedForCall = true
            cancelCrossfade()
            main.pause()
        } else if (!inCall && pausedForCall) {
            pausedForCall = false
            main.play()
        }
    }

    private fun reshuffleFromCurrent() {
        val main = player ?: return
        val count = main.mediaItemCount
        if (count < 2) return
        main.setShuffleOrder(DefaultShuffleOrder(shuffleStartingAt(count, main.currentMediaItemIndex, kotlin.random.Random.Default), System.nanoTime()))
    }

    /** Suma el tiempo que de verdad ha sonado y anota la escucha cuando cumple el umbral. */
    private fun countListening() {
        val active = player ?: return
        val now = SystemClock.elapsedRealtime()
        val delta = if (active.isPlaying && lastListenTick > 0L) now - lastListenTick else 0L
        lastListenTick = if (active.isPlaying) now else 0L
        val id = qualifier.listened(active.currentMediaItem?.mediaId, delta, active.duration) ?: return
        if (id.toLongOrNull() == null) return
        val prefs = getSharedPreferences("pulsar_prefs", MODE_PRIVATE)
        val counts = prefs.getStringSet("play_counts", emptySet()).orEmpty()
        val old = counts.firstOrNull { it.startsWith("$id:") }
        val value = (old?.substringAfter(':')?.toIntOrNull() ?: 0) + 1
        prefs.edit().putStringSet("play_counts", HashSet(counts).apply { remove(old); add("$id:$value") }).apply()
    }

    private fun savePositionPeriodically() {
        val active = player ?: return
        val now = SystemClock.elapsedRealtime()
        if (active.isPlaying && now - lastPositionSaveAt >= POSITION_SAVE_MS) {
            lastPositionSaveAt = now
            QueueStore.savePosition(this, active)
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        player?.let { if (it.mediaItemCount > 0) QueueStore.savePosition(this, it) }
        val activePlayer = player
        if ((activePlayer == null || !activePlayer.playWhenReady || activePlayer.mediaItemCount == 0) &&
            sleepTimerMode == "none"
        ) stopSelf()
    }

    override fun onDestroy() {
        player?.let { if (it.mediaItemCount > 0) QueueStore.savePosition(this, it) }
        handler.removeCallbacks(mixTicker)
        cancelCrossfade()
        AudioRouteMonitor.stop()
        mediaSession?.release()
        mediaSession = null
        crossfadePlayer?.release()
        crossfadePlayer = null
        player?.release()
        player = null
        NativeAudioEqualizer.release()
        super.onDestroy()
    }

    companion object {
        private const val IDLE_TICK_MS = 1_000L
        private const val POSITION_SAVE_MS = 5_000L
        const val ACTION_UPDATE_PLAYBACK_OPTIONS = "com.pulsarrm.nativeplayer.UPDATE_PLAYBACK_OPTIONS"
        const val ACTION_SET_SLEEP_TIMER = "com.pulsarrm.nativeplayer.SET_SLEEP_TIMER"
        const val ACTION_CANCEL_SLEEP_TIMER = "com.pulsarrm.nativeplayer.CANCEL_SLEEP_TIMER"
        const val ARG_GAPLESS = "gapless"
        const val ARG_CROSSFADE = "crossfade"
        const val ARG_CROSSFADE_SECONDS = "crossfade_seconds"
        const val ARG_TIMER_END_AT = "timer_end_at"
        const val ARG_TIMER_MODE = "timer_mode"
        const val ACTION_ENQUEUE = "com.pulsarrm.nativeplayer.ENQUEUE"
        const val ARG_ITEM_ID = "item_id"
        const val ARG_ITEM_URI = "item_uri"
        const val ARG_ITEM_TITLE = "item_title"
        const val ARG_ITEM_ARTIST = "item_artist"
        const val ARG_ITEM_ALBUM = "item_album"
        const val ARG_ITEM_ARTWORK = "item_artwork"
        const val ARG_PLAY_NEXT = "play_next"

        private const val PREFERENCES_NAME = "pulsar_prefs"
        private const val KEY_GAPLESS_PLAYBACK = "gapless_playback"
        private const val KEY_CROSSFADE_ENABLED = "crossfade_enabled"
        private const val KEY_CROSSFADE_SECONDS = "crossfade_seconds"
        private const val KEY_SLEEP_TIMER_END_AT = "sleep_timer_end_at"
        private const val KEY_SLEEP_TIMER_MODE = "sleep_timer_mode"
        private const val KEY_SLEEP_TIMER_PREVIOUS_REPEAT = "sleep_timer_previous_repeat"
        private const val GAPLESS_PRELOAD_US = 5_000_000L
        private const val MIN_CROSSFADE_TRACK_MS = 2_000L
        private const val PREPARE_AHEAD_MS = 6_000L          // el segundo deck prepara la siguiente pista con este margen
        private const val SEEK_BACK_MARGIN_MS = 1_500L
        private const val DECK_READY_GRACE_MS = 1_500L
        private const val DECK_STALL_LIMIT_MS = 600L
        private const val DEFAULT_SEEK_LATENCY_MS = 150L
        private const val HANDOVER_TIMEOUT_MS = 3_000L
        private const val HANDOVER_BLEND_MS = 100f
        private const val FAST_TICK_MS = 30L
        private const val TIMER_FADE_MS = 8_000L
        private const val TICK_MS = 80L
        private const val TAG = "PulsarPlayback"
        private const val MAX_CONSECUTIVE_ERRORS = 5
    }
}
