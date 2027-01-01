package com.pulsarrm.nativeplayer

import android.app.Application
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.os.PowerManager
import android.provider.OpenableColumns
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import com.pulsarrm.nativeplayer.experience.ExperienceManager
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class ThemeMode { LIGHT, DARK, AMOLED }

enum class AnimationPreference { FULL, REDUCED, OFF }

/**
 * Único dueño del estado de la app: biblioteca, cola, reproducción y ajustes.
 * Sobrevive a rotaciones y se conecta una sola vez al PlaybackService.
 */
class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("pulsar_prefs", Context.MODE_PRIVATE)

    /**
     * Sistema de Experiencias (identidades visuales completas, p. ej. Vinyl). Es independiente de los temas
     * originales: guarda en su propio archivo, toma una copia de [VISUAL_SNAPSHOT_KEYS] al activarse y la devuelve al
     * desactivarse. Mientras hay una experiencia activa los ajustes visuales originales quedan suspendidos: los
     * setters de abajo los ignoran para que nada los modifique por debajo de la experiencia.
     */
    val experiences = ExperienceManager(app, prefs, VISUAL_SNAPSHOT_KEYS) { reloadVisualPrefs() }

    /** true mientras una experiencia está activa: los ajustes visuales originales están bloqueados. */
    val visualsLocked: Boolean get() = experiences.isActive

    // ---- Ajustes ----
    var themeMode by mutableStateOf(readThemeMode())
        private set

    // Puro modifica el modo: Oscuro + Puro se guarda como AMOLED (así migra solo el ajuste antiguo).
    var pureBase by mutableStateOf(readPureBase())

    fun changePureBase(on: Boolean) {
        pureBase = on
        prefs.edit().putBoolean("pure_base", on).apply()
        changeThemeMode(themeMode)
    }

    private fun readPureBase(): Boolean =
        readThemeMode() == ThemeMode.AMOLED || prefs.getBoolean("pure_base", false)

    var glassy by mutableStateOf(readGlassy())

    fun changeGlassy(on: Boolean) {
        glassy = on
        prefs.edit().putBoolean("glassy", on).apply()
    }

    private fun readGlassy(): Boolean = prefs.getBoolean("glassy", prefs.getString("mini_player_style", null) == "glassy")

    fun changeThemeMode(selected: ThemeMode) {
        val mode = when {
            selected == ThemeMode.LIGHT -> ThemeMode.LIGHT
            pureBase -> ThemeMode.AMOLED
            else -> ThemeMode.DARK
        }
        if (visualsLocked) return
        themeMode = mode
        prefs.edit().putString(KEY_THEME, mode.name).apply()
    }

    private fun readThemeMode(): ThemeMode =
        runCatching { ThemeMode.valueOf(prefs.getString(KEY_THEME, ThemeMode.DARK.name) ?: ThemeMode.DARK.name) }
            .getOrDefault(ThemeMode.DARK)

    var accentThemeId by mutableStateOf(prefs.getString(KEY_ACCENT_THEME, "pulsar") ?: "pulsar")
        private set

    fun changeAccentTheme(id: String) {
        if (visualsLocked) return
        val normalized = id.takeIf { it in ACCENT_THEME_IDS } ?: "pulsar"
        accentThemeId = normalized
        prefs.edit().putString(KEY_ACCENT_THEME, normalized).apply()
    }

    var animationPreference by mutableStateOf(
        runCatching {
            AnimationPreference.valueOf(
                prefs.getString(KEY_ANIMATIONS, AnimationPreference.FULL.name) ?: AnimationPreference.FULL.name
            )
        }.getOrDefault(AnimationPreference.FULL)
    )
        private set

    fun changeAnimationPreference(value: AnimationPreference) {
        animationPreference = value
        prefs.edit().putString(KEY_ANIMATIONS, value.name).apply()
    }

    var visualEffects by mutableStateOf(prefs.getBoolean(KEY_VISUAL_EFFECTS, true))
        private set

    fun changeVisualEffects(enabled: Boolean) {
        visualEffects = enabled
        prefs.edit().putBoolean(KEY_VISUAL_EFFECTS, enabled).apply()
    }

    var refreshRateHz by mutableIntStateOf(prefs.getInt(KEY_REFRESH_RATE_HZ, 0))
        private set
    var hideStatusBar by mutableStateOf(prefs.getBoolean(KEY_HIDE_STATUS_BAR, false))
        private set

    fun changeRefreshRatePreference(value: Int) {
        refreshRateHz = value.coerceIn(0, 240)
        prefs.edit().putInt(KEY_REFRESH_RATE_HZ, refreshRateHz).apply()
    }

    fun changeHideStatusBar(hidden: Boolean) {
        hideStatusBar = hidden
        prefs.edit().putBoolean(KEY_HIDE_STATUS_BAR, hidden).apply()
    }

    var limiterEnabled by mutableStateOf(prefs.getBoolean(KEY_AUDIO_LIMITER, false))
        private set
    var monoAudio by mutableStateOf(prefs.getBoolean(KEY_AUDIO_MONO, false))
        private set
    var audioBalance by mutableIntStateOf(prefs.getInt(KEY_AUDIO_BALANCE, 0).coerceIn(-100, 100))
        private set

    private fun applyAudioProcessing() {
        NativeAudioProcessing.update(limiterEnabled, monoAudio, audioBalance / 100f)
        prefs.edit()
            .putBoolean(KEY_AUDIO_LIMITER, limiterEnabled)
            .putBoolean(KEY_AUDIO_MONO, monoAudio)
            .putInt(KEY_AUDIO_BALANCE, audioBalance)
            .apply()
    }

    var stereoExpansion by mutableStateOf(prefs.getBoolean(NativeAudioProcessing.KEY_EXPANSION, false))
        private set
    var stereoExpansionAmount by mutableIntStateOf(prefs.getInt(NativeAudioProcessing.KEY_EXPANSION_AMOUNT, 50).coerceIn(0, 100))
        private set

    private fun applyStereoExpansion() {
        NativeAudioProcessing.updateExpansion(stereoExpansion, stereoExpansionAmount / 100f)
        prefs.edit()
            .putBoolean(NativeAudioProcessing.KEY_EXPANSION, stereoExpansion)
            .putInt(NativeAudioProcessing.KEY_EXPANSION_AMOUNT, stereoExpansionAmount)
            .apply()
    }

    fun changeStereoExpansion(enabled: Boolean) {
        stereoExpansion = enabled
        applyStereoExpansion()
    }

    private fun savedDb(key: String) =
        prefs.getInt(key, (LateralGain.DEFAULT_DB * 10).toInt()) / 10f
    var lateralLeftDb by mutableFloatStateOf(savedDb(NativeAudioProcessing.KEY_LATERAL_LEFT))
        private set
    var lateralRightDb by mutableFloatStateOf(savedDb(NativeAudioProcessing.KEY_LATERAL_RIGHT))
        private set
    var lateralLinked by mutableStateOf(prefs.getBoolean(NativeAudioProcessing.KEY_LATERAL_LINKED, true))
        private set

    fun changeLateralGain(leftChannel: Boolean, db: Float) {
        // Pasos de 0,5 dB; vinculados, los dos canales se mueven a la vez.
        val value = (kotlin.math.round(db * 2f) / 2f).coerceIn(0f, LateralGain.MAX_DB)
        if (lateralLinked || leftChannel) lateralLeftDb = value
        if (lateralLinked || !leftChannel) lateralRightDb = value
        saveLateral()
    }

    fun changeLateralLinked(linked: Boolean) {
        lateralLinked = linked
        if (linked) lateralRightDb = lateralLeftDb
        saveLateral()
    }

    fun resetLateralGain() {
        lateralLinked = true
        lateralLeftDb = LateralGain.DEFAULT_DB
        lateralRightDb = LateralGain.DEFAULT_DB
        saveLateral()
    }

    private fun saveLateral() {
        NativeAudioProcessing.updateLateral(lateralLeftDb, lateralRightDb)
        prefs.edit()
            .putInt(NativeAudioProcessing.KEY_LATERAL_LEFT, (lateralLeftDb * 10).toInt())
            .putInt(NativeAudioProcessing.KEY_LATERAL_RIGHT, (lateralRightDb * 10).toInt())
            .putBoolean(NativeAudioProcessing.KEY_LATERAL_LINKED, lateralLinked)
            .apply()
    }

    var gameMode by mutableStateOf(prefs.getBoolean("game_mode", false))
        private set
    var gameVolume by mutableIntStateOf(prefs.getInt("game_volume", 100))
        private set

    fun changeGameMode(enabled: Boolean) {
        gameMode = enabled
        prefs.edit().putBoolean("game_mode", enabled).apply()
        sendPlaybackOptions()
    }

    fun changeGameVolume(value: Int) {
        gameVolume = value.coerceIn(30, 100)
        prefs.edit().putInt("game_volume", gameVolume).apply()
        sendPlaybackOptions()
    }

    /** Vuelve a leer el estado real del reproductor (al regresar a la app). */
    fun resync() {
        controller?.let { syncState(it) }
    }

    var audioReactive by mutableStateOf(prefs.getBoolean("audio_reactive_artwork", true))
        private set

    fun changeAudioReactive(enabled: Boolean) {
        audioReactive = enabled
        prefs.edit().putBoolean("audio_reactive_artwork", enabled).apply()
    }

    fun changeStereoExpansionAmount(value: Int) {
        stereoExpansionAmount = value.coerceIn(0, 100)
        applyStereoExpansion()
    }

    // Expansión Speaker (independiente de la expansión estéreo)
    var speakerExpansion by mutableStateOf(prefs.getBoolean(NativeAudioProcessing.KEY_SPEAKER, false))
        private set
    var speakerExpansionAmount by mutableIntStateOf(
        prefs.getInt(NativeAudioProcessing.KEY_SPEAKER_AMOUNT, (NativeAudioProcessing.DEFAULT_SPEAKER_AMOUNT * 100).toInt()).coerceIn(0, 100)
    )
        private set
    var speakerExpansionMode by mutableStateOf(SpeakerMode.fromKey(prefs.getString(NativeAudioProcessing.KEY_SPEAKER_MODE, null)))
        private set

    private fun applySpeakerExpansion() {
        NativeAudioProcessing.updateSpeaker(speakerExpansion, speakerExpansionAmount / 100f, speakerExpansionMode)
        prefs.edit()
            .putBoolean(NativeAudioProcessing.KEY_SPEAKER, speakerExpansion)
            .putInt(NativeAudioProcessing.KEY_SPEAKER_AMOUNT, speakerExpansionAmount)
            .putString(NativeAudioProcessing.KEY_SPEAKER_MODE, speakerExpansionMode.key)
            .apply()
    }

    fun changeSpeakerExpansion(enabled: Boolean) {
        speakerExpansion = enabled
        applySpeakerExpansion()
        if (enabled) AudioRouteMonitor.refresh()
    }

    fun changeSpeakerExpansionAmount(value: Int) {
        speakerExpansionAmount = value.coerceIn(0, 100)
        applySpeakerExpansion()
    }

    fun changeSpeakerExpansionMode(mode: SpeakerMode) {
        speakerExpansionMode = mode
        applySpeakerExpansion()
        AudioRouteMonitor.refresh()
    }

    fun changeLimiterEnabled(enabled: Boolean) {
        limiterEnabled = enabled
        applyAudioProcessing()
    }

    fun changeMonoAudio(enabled: Boolean) {
        monoAudio = enabled
        applyAudioProcessing()
    }

    fun changeAudioBalance(value: Int) {
        audioBalance = value.coerceIn(-100, 100)
        applyAudioProcessing()
    }

    var gaplessPlayback by mutableStateOf(prefs.getBoolean(KEY_GAPLESS_PLAYBACK, true))
        private set
    var crossfadeEnabled by mutableStateOf(prefs.getBoolean(KEY_CROSSFADE_ENABLED, false))
        private set
    var crossfadeSeconds by mutableIntStateOf(prefs.getInt(KEY_CROSSFADE_SECONDS, 4).coerceIn(1, 12))
        private set
    var sleepTimerMode by mutableStateOf(prefs.getString(KEY_SLEEP_TIMER_MODE, "none") ?: "none")
        private set
    var sleepTimerEndAtMs by mutableLongStateOf(prefs.getLong(KEY_SLEEP_TIMER_END_AT, 0L))
        private set
    var sleepTimerRemainingMs by mutableLongStateOf(
        (prefs.getLong(KEY_SLEEP_TIMER_END_AT, 0L) - System.currentTimeMillis()).coerceAtLeast(0L)
    )
        private set

    var lyricsBackgroundMode by mutableStateOf(
        prefs.getString(KEY_LYRICS_BACKGROUND, "theme")?.takeIf { it == "theme" || it == "cover" } ?: "theme"
    )
        private set

    var keepLyricsScreenOn by mutableStateOf(prefs.getBoolean(KEY_KEEP_LYRICS_SCREEN_ON, false))
        private set

    fun changeKeepLyricsScreenOn(enabled: Boolean) {
        keepLyricsScreenOn = enabled
        prefs.edit().putBoolean(KEY_KEEP_LYRICS_SCREEN_ON, enabled).apply()
    }

    var customLyricsFontPath by mutableStateOf(prefs.getString(KEY_CUSTOM_FONT_PATH, null))
        private set
    var customLyricsFontName by mutableStateOf(prefs.getString(KEY_CUSTOM_FONT_NAME, null))
        private set

    fun changeGaplessPlayback(enabled: Boolean) {
        gaplessPlayback = enabled
        prefs.edit().putBoolean(KEY_GAPLESS_PLAYBACK, enabled).apply()
        sendPlaybackOptions()
    }

    fun changeCrossfadeEnabled(enabled: Boolean) {
        crossfadeEnabled = enabled
        prefs.edit().putBoolean(KEY_CROSSFADE_ENABLED, enabled).apply()
        sendPlaybackOptions()
    }

    fun changeCrossfadeSeconds(seconds: Int) {
        crossfadeSeconds = seconds.coerceIn(1, 12)
        prefs.edit().putInt(KEY_CROSSFADE_SECONDS, crossfadeSeconds).apply()
        sendPlaybackOptions()
    }

    private fun sendPlaybackOptions() {
        val args = Bundle().apply {
            putBoolean(PlaybackService.ARG_GAPLESS, gaplessPlayback)
            putBoolean(PlaybackService.ARG_CROSSFADE, crossfadeEnabled)
            putInt(PlaybackService.ARG_CROSSFADE_SECONDS, crossfadeSeconds)
        }
        controller?.sendCustomCommand(
            SessionCommand(PlaybackService.ACTION_UPDATE_PLAYBACK_OPTIONS, Bundle.EMPTY),
            args
        )
    }

    fun startSleepTimer(minutes: Int) {
        val safeMinutes = minutes.coerceIn(1, 480)
        sleepTimerMode = "time"
        sleepTimerEndAtMs = System.currentTimeMillis() + safeMinutes * 60_000L
        sleepTimerRemainingMs = safeMinutes * 60_000L
        prefs.edit()
            .putString(KEY_SLEEP_TIMER_MODE, "time")
            .putLong(KEY_SLEEP_TIMER_END_AT, sleepTimerEndAtMs)
            .apply()
        controller?.sendCustomCommand(
            SessionCommand(PlaybackService.ACTION_SET_SLEEP_TIMER, Bundle.EMPTY),
            Bundle().apply {
                putString(PlaybackService.ARG_TIMER_MODE, "time")
                putLong(PlaybackService.ARG_TIMER_END_AT, sleepTimerEndAtMs)
            }
        )
    }

    fun startSleepTimerAtTrackEnd() {
        sleepTimerMode = "track"
        sleepTimerEndAtMs = 0L
        sleepTimerRemainingMs = 0L
        prefs.edit()
            .putString(KEY_SLEEP_TIMER_MODE, "track")
            .remove(KEY_SLEEP_TIMER_END_AT)
            .apply()
        controller?.sendCustomCommand(
            SessionCommand(PlaybackService.ACTION_SET_SLEEP_TIMER, Bundle.EMPTY),
            Bundle().apply { putString(PlaybackService.ARG_TIMER_MODE, "track") }
        )
    }

    fun addSleepTimerMinutes(minutes: Int = 5) {
        val safeMinutes = minutes.coerceIn(1, 480)
        if (sleepTimerMode != "time" || sleepTimerEndAtMs <= System.currentTimeMillis()) {
            startSleepTimer(safeMinutes)
            return
        }
        sleepTimerEndAtMs += safeMinutes * 60_000L
        sleepTimerRemainingMs = (sleepTimerEndAtMs - System.currentTimeMillis()).coerceAtLeast(0L)
        prefs.edit().putLong(KEY_SLEEP_TIMER_END_AT, sleepTimerEndAtMs).apply()
        controller?.sendCustomCommand(
            SessionCommand(PlaybackService.ACTION_SET_SLEEP_TIMER, Bundle.EMPTY),
            Bundle().apply {
                putString(PlaybackService.ARG_TIMER_MODE, "time")
                putLong(PlaybackService.ARG_TIMER_END_AT, sleepTimerEndAtMs)
            }
        )
    }

    fun cancelSleepTimer() {
        sleepTimerMode = "none"
        sleepTimerEndAtMs = 0L
        sleepTimerRemainingMs = 0L
        prefs.edit().remove(KEY_SLEEP_TIMER_END_AT).remove(KEY_SLEEP_TIMER_MODE).apply()
        controller?.sendCustomCommand(
            SessionCommand(PlaybackService.ACTION_CANCEL_SLEEP_TIMER, Bundle.EMPTY),
            Bundle.EMPTY
        )
    }

    fun changeLyricsBackgroundMode(value: String) {
        val normalized = value.takeIf { it == "theme" || it == "cover" } ?: "theme"
        lyricsBackgroundMode = normalized
        prefs.edit().putString(KEY_LYRICS_BACKGROUND, normalized).apply()
    }

    fun importCustomLyricsFont(context: Context, uri: Uri, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val displayName = context.contentResolver.query(
                        uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    } ?: uri.lastPathSegment.orEmpty()
                    val extension = displayName.substringAfterLast('.', "").lowercase()
                    require(extension == "ttf" || extension == "otf") {
                        tr("Formato no compatible. Usa una fuente .ttf o .otf.")
                    }
                    val directory = File(context.filesDir, "lyrics-fonts")
                    check(directory.exists() || directory.mkdirs()) { tr("No se pudo crear la carpeta de fuentes.") }
                    val destination = File(directory, "lyrics-" + System.currentTimeMillis() + "." + extension)
                    var total = 0L
                    try {
                        val input = context.contentResolver.openInputStream(uri)
                            ?: error(tr("No se pudo abrir el archivo seleccionado."))
                        input.use { source ->
                            FileOutputStream(destination).use { output ->
                                val buffer = ByteArray(8192)
                                while (true) {
                                    val count = source.read(buffer)
                                    if (count < 0) break
                                    total += count
                                    require(total <= MAX_CUSTOM_FONT_BYTES) { tr("La fuente supera el límite de 10 MB.") }
                                    output.write(buffer, 0, count)
                                }
                            }
                        }
                        require(total > 0L) { tr("El archivo de fuente está vacío.") }
                        Typeface.createFromFile(destination.absolutePath)
                        destination to displayName
                    } catch (error: Throwable) {
                        destination.delete()
                        throw error
                    }
                }
            }
            result.onSuccess { (file, displayName) ->
                val previous = customLyricsFontPath
                customLyricsFontPath = file.absolutePath
                customLyricsFontName = displayName
                lyricFont = "custom"
                prefs.edit()
                    .putString(KEY_CUSTOM_FONT_PATH, file.absolutePath)
                    .putString(KEY_CUSTOM_FONT_NAME, customLyricsFontName)
                    .putString(KEY_LYRIC_FONT, "custom")
                    .apply()
                if (previous != null && previous != file.absolutePath) File(previous).delete()
                onResult(tr("Fuente importada: ") + displayName)
            }.onFailure { error ->
                onResult(error.message ?: tr("No se pudo importar la fuente."))
            }
        }
    }

    fun removeCustomLyricsFont() {
        customLyricsFontPath?.let { File(it).delete() }
        customLyricsFontPath = null
        customLyricsFontName = null
        if (lyricFont == "custom") {
            lyricFont = "pulsar"
            prefs.edit().putString(KEY_LYRIC_FONT, "pulsar").apply()
        }
        prefs.edit().remove(KEY_CUSTOM_FONT_PATH).remove(KEY_CUSTOM_FONT_NAME).apply()
    }

    // Album-cover color extraction is independent from other visual effects and disabled by default.
    var albumColorExtraction by mutableStateOf(prefs.getBoolean(KEY_ALBUM_COLOR_EXTRACTION, false))
        private set

    fun changeAlbumColorExtraction(enabled: Boolean) {
        if (visualsLocked) return
        albumColorExtraction = enabled
        prefs.edit().putBoolean(KEY_ALBUM_COLOR_EXTRACTION, enabled).apply()
    }

    var coverIntensity by mutableStateOf(CoverIntensity.fromKey(prefs.getString(KEY_COVER_INTENSITY, null)))
        private set

    fun changeCoverIntensity(key: String) {
        if (visualsLocked) return
        val value = CoverIntensity.values().firstOrNull { it.key == key } ?: return
        coverIntensity = value
        prefs.edit().putString(KEY_COVER_INTENSITY, value.key).apply()
    }

    // Mini player styles: Material You is the default; Glassy is an optional translucent variant.
    var miniPlayerStyle by mutableStateOf(
        prefs.getString(KEY_MINI_PLAYER_STYLE, "material")?.takeIf { it in MINI_PLAYER_STYLE_IDS } ?: "material"
    )
        private set

    fun changeMiniPlayerStyle(value: String) {
        if (visualsLocked) return
        val normalized = value.takeIf { it in MINI_PLAYER_STYLE_IDS } ?: "material"
        miniPlayerStyle = normalized
        prefs.edit().putString(KEY_MINI_PLAYER_STYLE, normalized).apply()
    }

    // "native" keeps the current Native design as the default; "original" selects the classic layout.
    private fun loadPlayerStyle(): String {
        val style = initialPlayerStyle(
            prefs.getString("player_style", null),
            chosenByUser = prefs.getBoolean("player_style_chosen", false),
            alreadyRestored = prefs.getBoolean("native_default_restored", false)
        )
        prefs.edit().putBoolean("native_default_restored", true).putString("player_style", style).apply()
        return style
    }

    var playerStyle by mutableStateOf(loadPlayerStyle())
        private set

    private fun useLyricProfile(from: String, to: String) {
        val editor = prefs.edit()
        swapLyricProfile(prefs.all, from, to).forEach { (key, value) ->
            if (value is Boolean) editor.putBoolean(key, value) else editor.putString(key, value.toString())
        }
        editor.apply()
        lyricsBackgroundMode = prefs.getString(KEY_LYRICS_BACKGROUND, "theme") ?: "theme"
        lyricFont = prefs.getString(KEY_LYRIC_FONT, "pulsar") ?: "pulsar"
        lyricSize = prefs.getString(KEY_LYRIC_SIZE, "medium") ?: "medium"
        lyricsDuet = prefs.getBoolean(KEY_LYRICS_DUET, true)
        lyricsBlur = prefs.getBoolean(KEY_LYRICS_BLUR, true)
        lyricsAutoScroll = prefs.getBoolean(KEY_LYRICS_AUTO_SCROLL, true)
        lyricsViewMode = prefs.getString(KEY_LYRICS_VIEW, "sync") ?: "sync"
        lyricSpacing = prefs.getString(KEY_LYRICS_SPACING, "normal") ?: "normal"
    }

    fun changePlayerStyle(value: String) {
        if (visualsLocked) return
        val normalized = value.takeIf { it in PLAYER_STYLE_IDS } ?: "native"
        prefs.edit().putBoolean("player_style_chosen", true).apply()
        if (normalized != playerStyle) useLyricProfile(playerStyle, normalized)
        playerStyle = normalized
        prefs.edit().putString(KEY_PLAYER_STYLE, normalized).apply()
    }

    // ---- Fondo personalizado del reproductor grande (imagen o vídeo local) ----
    var playerBackgroundKind by mutableStateOf(PlayerBackgroundKind.fromKey(prefs.getString(KEY_PLAYER_BG_KIND, null)))
        private set
    var playerBackgroundUri by mutableStateOf<Uri?>(
        prefs.getString(KEY_PLAYER_BG_URI, null)?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
    )
        private set
    var playerBackgroundName by mutableStateOf(prefs.getString(KEY_PLAYER_BG_NAME, null))
        private set
    var playerBackgroundOpacity by mutableIntStateOf(
        prefs.getInt(KEY_PLAYER_BG_OPACITY, PlayerBackgroundStore.DEFAULT_OPACITY).coerceIn(0, 100)
    )
        private set

    /** Desenfoque del fondo personalizado: apagado por defecto para no cambiar el aspecto de quien no lo active. */
    var playerBackgroundBlurEnabled by mutableStateOf(prefs.getBoolean(KEY_PLAYER_BG_BLUR_ENABLED, false))
        private set

    /** Intensidad del desenfoque, de 0 a 100 (se convierte a radio en [PlayerBackgroundStore.blurRadiusDp]). */
    var playerBackgroundBlurLevel by mutableIntStateOf(
        prefs.getInt(KEY_PLAYER_BG_BLUR_LEVEL, PlayerBackgroundStore.DEFAULT_BLUR_LEVEL).coerceIn(0, 100)
    )
        private set

    fun changePlayerBackgroundBlurEnabled(enabled: Boolean) {
        if (visualsLocked || enabled == playerBackgroundBlurEnabled) return
        playerBackgroundBlurEnabled = enabled
        prefs.edit().putBoolean(KEY_PLAYER_BG_BLUR_ENABLED, enabled).apply()
    }

    /** Se guarda en cada cambio (no hay botón de «guardar»); la vista previa se actualiza mientras se arrastra. */
    fun changePlayerBackgroundBlurLevel(level: Int) {
        if (visualsLocked) return
        val value = level.coerceIn(0, 100)
        if (value == playerBackgroundBlurLevel) return
        playerBackgroundBlurLevel = value
        prefs.edit().putInt(KEY_PLAYER_BG_BLUR_LEVEL, value).apply()
    }

    /** El archivo se borró, se movió o ya no hay permiso para leerlo: se vuelve al fondo predeterminado. */
    var playerBackgroundUnavailable by mutableStateOf(
        playerBackgroundKind != PlayerBackgroundKind.NONE &&
            playerBackgroundUri?.let { PlayerBackgroundStore.hasPersistedAccess(app, it) } != true
    )
        private set

    /** Fondo que los reproductores deben pintar ahora mismo (null = usar el fondo predeterminado). */
    val activePlayerBackground: Pair<PlayerBackgroundKind, Uri>?
        get() {
            val uri = playerBackgroundUri
            return if (playerBackgroundKind != PlayerBackgroundKind.NONE && uri != null && !playerBackgroundUnavailable) {
                playerBackgroundKind to uri
            } else null
        }

    /**
     * Aplica el archivo elegido en el selector. Todo ocurre en el hilo principal, así que ante cambios rápidos
     * siempre gana la última selección. Solo se sustituye el fondo anterior si el nuevo se pudo conservar.
     */
    fun selectPlayerBackground(kind: PlayerBackgroundKind, uri: Uri, onResult: (String) -> Unit) {
        val context = getApplication<Application>()
        if (visualsLocked) {
            onResult(tr("Los fondos personalizados están suspendidos mientras una experiencia está activa."))
            return
        }
        if (kind == PlayerBackgroundKind.NONE) return
        PlayerBackgroundStore.mimeProblem(context, kind, uri)?.let { onResult(it); return }
        if (!PlayerBackgroundStore.takeAccess(context, uri)) {
            onResult(tr("Pulsar RM no pudo conservar el acceso a ese archivo. Elige otro desde el almacenamiento del dispositivo."))
            return
        }
        val previous = playerBackgroundUri
        if (previous != null && previous != uri) PlayerBackgroundStore.releaseAccess(context, previous)
        val name = PlayerBackgroundStore.displayName(context, uri)
        playerBackgroundKind = kind
        playerBackgroundUri = uri
        playerBackgroundName = name
        playerBackgroundUnavailable = false
        prefs.edit()
            .putString(KEY_PLAYER_BG_KIND, kind.key)
            .putString(KEY_PLAYER_BG_URI, uri.toString())
            .putString(KEY_PLAYER_BG_NAME, name)
            .apply()
        onResult(if (kind == PlayerBackgroundKind.VIDEO) tr("Fondo de vídeo aplicado.") else tr("Fondo de imagen aplicado."))
    }

    /** La opacidad se guarda en cada cambio: no hay botón de «guardar». */
    fun changePlayerBackgroundOpacity(percent: Int) {
        if (visualsLocked) return
        val value = percent.coerceIn(0, 100)
        if (value == playerBackgroundOpacity) return
        playerBackgroundOpacity = value
        prefs.edit().putInt(KEY_PLAYER_BG_OPACITY, value).apply()
    }

    /** Quita el fondo y libera el permiso; conserva la opacidad elegida. */
    fun removePlayerBackground() {
        if (visualsLocked) return
        playerBackgroundUri?.let { PlayerBackgroundStore.releaseAccess(getApplication<Application>(), it) }
        playerBackgroundKind = PlayerBackgroundKind.NONE
        playerBackgroundUri = null
        playerBackgroundName = null
        playerBackgroundUnavailable = false
        prefs.edit().remove(KEY_PLAYER_BG_KIND).remove(KEY_PLAYER_BG_URI).remove(KEY_PLAYER_BG_NAME).apply()
    }

    /** Quita el fondo y devuelve también la opacidad a su valor inicial. */
    fun restorePlayerBackgroundDefaults() {
        if (visualsLocked) return
        removePlayerBackground()
        playerBackgroundOpacity = PlayerBackgroundStore.DEFAULT_OPACITY
        playerBackgroundBlurEnabled = false
        playerBackgroundBlurLevel = PlayerBackgroundStore.DEFAULT_BLUR_LEVEL
        prefs.edit().remove(KEY_PLAYER_BG_OPACITY).remove(KEY_PLAYER_BG_BLUR_ENABLED).remove(KEY_PLAYER_BG_BLUR_LEVEL).apply()
    }

    /**
     * Relee desde las preferencias principales los ajustes visuales originales. Se llama cuando el sistema de
     * Experiencias devuelve la copia guardada al volver al estilo principal, para que el estado en memoria coincida
     * exactamente con lo guardado.
     */
    private fun reloadVisualPrefs() {
        themeMode = readThemeMode()
        pureBase = readPureBase()
        glassy = readGlassy()
        accentThemeId = prefs.getString(KEY_ACCENT_THEME, "pulsar") ?: "pulsar"
        albumColorExtraction = prefs.getBoolean(KEY_ALBUM_COLOR_EXTRACTION, false)
        coverIntensity = CoverIntensity.fromKey(prefs.getString(KEY_COVER_INTENSITY, null))
        miniPlayerStyle = prefs.getString(KEY_MINI_PLAYER_STYLE, "material")?.takeIf { it in MINI_PLAYER_STYLE_IDS } ?: "material"
        playerStyle = prefs.getString(KEY_PLAYER_STYLE, "native")?.takeIf { it in PLAYER_STYLE_IDS } ?: "native"
        playerBackgroundKind = PlayerBackgroundKind.fromKey(prefs.getString(KEY_PLAYER_BG_KIND, null))
        playerBackgroundUri = prefs.getString(KEY_PLAYER_BG_URI, null)?.takeIf { it.isNotBlank() }
            ?.let { runCatching { Uri.parse(it) }.getOrNull() }
        playerBackgroundName = prefs.getString(KEY_PLAYER_BG_NAME, null)
        playerBackgroundOpacity = prefs.getInt(KEY_PLAYER_BG_OPACITY, PlayerBackgroundStore.DEFAULT_OPACITY).coerceIn(0, 100)
        playerBackgroundBlurEnabled = prefs.getBoolean(KEY_PLAYER_BG_BLUR_ENABLED, false)
        playerBackgroundBlurLevel = prefs.getInt(KEY_PLAYER_BG_BLUR_LEVEL, PlayerBackgroundStore.DEFAULT_BLUR_LEVEL).coerceIn(0, 100)
        playerBackgroundUnavailable = false
    }

    /** La interfaz avisa cuando la imagen no se decodifica o el vídeo no se reproduce. */
    fun reportPlayerBackgroundFailure(uri: Uri) {
        if (uri == playerBackgroundUri) playerBackgroundUnavailable = true
    }

    // ---- Canvas y portadas animadas ----
    // Ambos sistemas están SIEMPRE activos: si una canción tiene contenido compatible se usa. No hay interruptor
    // global. Lo que sí se puede hacer por canción es dejar de mostrar su Canvas o quitar el vídeo (Canvas o portada).
    private var motionMediaRevision by mutableIntStateOf(0)

    // Canvas que la persona decidió no mostrar en una canción (el vídeo sigue guardado y se puede volver a mostrar).
    private var hiddenCanvasIds by mutableStateOf<Set<Long>>(
        prefs.getStringSet(KEY_CANVAS_HIDDEN_IDS, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
    )

    fun isCanvasHidden(trackId: Long): Boolean = trackId in hiddenCanvasIds

    fun setCanvasHidden(trackId: Long, hidden: Boolean) {
        if (hidden == (trackId in hiddenCanvasIds)) return
        hiddenCanvasIds = if (hidden) hiddenCanvasIds + trackId else hiddenCanvasIds - trackId
        persistHiddenCanvas()
    }

    private fun persistHiddenCanvas() {
        prefs.edit().putStringSet(KEY_CANVAS_HIDDEN_IDS, hiddenCanvasIds.mapTo(HashSet()) { it.toString() }).apply()
    }

    /** Vídeos que este dispositivo no pudo reproducir (se vuelven a intentar, ver [retryMotionMedia]). */
    private var unplayableMotionMedia by mutableStateOf<Set<String>>(emptySet())

    private fun motionKey(file: File) = "${file.absolutePath}@${file.lastModified()}"

    /** El reproductor avisa cuando un vídeo no se puede decodificar (tras agotar sus reintentos). */
    fun reportMotionMediaError(file: File) {
        unplayableMotionMedia = unplayableMotionMedia + motionKey(file)
    }

    fun isMotionMediaUnplayable(file: File): Boolean = motionKey(file) in unplayableMotionMedia

    /**
     * Da otra oportunidad a los vídeos marcados como no reproducibles. Un fallo transitorio del decodificador (otra
     * app usando el códec, bloqueo de pantalla, memoria baja) no debe dejar la animación apagada para siempre: se
     * llama al cambiar de canción, al reabrir el reproductor y al volver a primer plano.
     */
    fun retryMotionMedia() {
        if (unplayableMotionMedia.isNotEmpty()) unplayableMotionMedia = emptySet()
    }

    // Memoria de la búsqueda en disco: la interfaz consulta esto en cada recomposición y no debe listar
    // la carpeta cada vez. Se vacía en cuanto cambia la revisión (importar, quitar o actualizar la biblioteca).
    private val motionFileCache = HashMap<String, File?>()
    private var motionFileCacheRevision = -1

    fun motionMediaFor(kind: MotionMediaKind, trackId: Long): File? {
        val revision = motionMediaRevision
        if (revision != motionFileCacheRevision) {
            motionFileCache.clear()
            motionFileCacheRevision = revision
        }
        val key = "${kind.prefix}-$trackId"
        if (!motionFileCache.containsKey(key)) {
            motionFileCache[key] = MotionMediaStore.file(getApplication<Application>(), kind, trackId)
        }
        return motionFileCache[key]
    }

    /** Canción por identificador (null si ya no está en la biblioteca). */
    fun trackById(id: Long): MusicTrack? = tracksById[id]

    /** Olvida los vídeos marcados como no reproducibles y vuelve a consultar el disco (p. ej. al actualizar la biblioteca). */
    private fun refreshMotionMedia() {
        unplayableMotionMedia = emptySet()
        motionMediaRevision += 1
    }

    /** Canvas que se debe mostrar para la canción: el que tenga guardado, salvo que se haya ocultado. */
    fun activeCanvasFor(trackId: Long): File? =
        if (trackId in hiddenCanvasIds) null
        else motionMediaFor(MotionMediaKind.CANVAS, trackId)?.takeUnless(::isMotionMediaUnplayable)

    /** Portada animada de la canción, si la tiene y se puede reproducir; si no, se usa la portada estática. */
    fun activeAnimatedCoverFor(trackId: Long): File? =
        motionMediaFor(MotionMediaKind.COVER, trackId)?.takeUnless(::isMotionMediaUnplayable)

    fun importMotionMedia(kind: MotionMediaKind, trackId: Long, uri: Uri, onResult: (String) -> Unit) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { MotionMediaStore.import(context, kind, trackId, uri) }
            }
            result.onSuccess {
                // Un Canvas nuevo se muestra aunque el anterior estuviera oculto.
                if (kind == MotionMediaKind.CANVAS) setCanvasHidden(trackId, false)
                retryMotionMedia()
                motionMediaRevision += 1
                onResult(tr("{0} guardado para esta canción.", kind.label))
            }.onFailure { error ->
                Log.w(TAG, "No se pudo importar ${kind.label}", error)
                onResult(
                    if (error is IllegalArgumentException || error is IllegalStateException) error.message.orEmpty()
                    else tr("No se pudo importar el vídeo.")
                )
            }
        }
    }

    /**
     * Borra el vídeo de la canción (solo el archivo de Canvas o de portada animada: nunca el audio ni los metadatos)
     * y lo devuelve a la presentación normal con la portada estática. Devuelve false si el archivo no se pudo borrar.
     */
    /** Copia y valida un vídeo en la zona temporal; nada cambia hasta [commitMotion]. */
    fun stageMotion(kind: MotionMediaKind, trackId: Long, uri: Uri, onResult: (java.io.File?, String?) -> Unit) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { MotionMediaStore.import(context, kind, trackId, uri, MotionMediaStore.stagingDirectory(context)) }
            }
            result.onSuccess { onResult(it, null) }.onFailure { error ->
                Log.w(TAG, "No se pudo preparar ${kind.label}", error)
                onResult(
                    null,
                    if (error is IllegalArgumentException || error is IllegalStateException) error.message
                    else tr("No se pudo importar el vídeo.")
                )
            }
        }
    }

    /** Aplica los vídeos pendientes del editor: un archivo nuevo, o null para quitarlo. */
    fun commitMotion(trackId: Long, changes: Map<MotionMediaKind, java.io.File?>): Boolean {
        val context = getApplication<Application>()
        var ok = true
        changes.forEach { (kind, file) ->
            val done = if (file == null) MotionMediaStore.remove(context, kind, trackId)
            else MotionMediaStore.commit(context, kind, trackId, file)
            if (done && kind == MotionMediaKind.CANVAS) setCanvasHidden(trackId, false)
            ok = ok && done
        }
        retryMotionMedia()
        motionMediaRevision += 1
        return ok
    }

    fun removeMotionMedia(kind: MotionMediaKind, trackId: Long): Boolean {
        val removed = MotionMediaStore.remove(getApplication<Application>(), kind, trackId)
        if (kind == MotionMediaKind.CANVAS) setCanvasHidden(trackId, false)
        motionMediaRevision += 1
        return removed
    }

    var lyricFont by mutableStateOf(prefs.getString(KEY_LYRIC_FONT, "pulsar") ?: "pulsar")
        private set
    // La animación de letras ya no es configurable: se retira el valor guardado de versiones anteriores.
    init {
        prefs.edit().remove(LEGACY_KEY_LYRIC_ANIMATION)
            // Los interruptores globales de Canvas y portadas animadas ya no existen: ambos están siempre activos.
            .remove(LEGACY_KEY_CANVAS_ENABLED).remove(LEGACY_KEY_ANIMATED_COVERS_ENABLED).apply()
    }
    var lyricSize by mutableStateOf(prefs.getString(KEY_LYRIC_SIZE, "medium") ?: "medium")
        private set
    var lyricsDuet by mutableStateOf(prefs.getBoolean(KEY_LYRICS_DUET, true))
        private set
    var lyricsBlur by mutableStateOf(prefs.getBoolean(KEY_LYRICS_BLUR, true))
        private set
    var lyricsAutoScroll by mutableStateOf(prefs.getBoolean(KEY_LYRICS_AUTO_SCROLL, true))
        private set
    var lyricsViewMode by mutableStateOf(prefs.getString(KEY_LYRICS_VIEW, "sync") ?: "sync")
        private set
    var lyricSpacing by mutableStateOf(prefs.getString(KEY_LYRICS_SPACING, "normal") ?: "normal")
        private set

    fun changeLyricFont(value: String) {
        if (value == "custom" && customLyricsFontPath == null) return
        updateStringSetting(
            KEY_LYRIC_FONT, value, setOf("pulsar", "serif", "mono", "cursive", "custom")
        ) { lyricFont = it }
    }
    fun changeLyricSize(value: String) = updateStringSetting(KEY_LYRIC_SIZE, value, setOf("small", "medium", "large")) { lyricSize = it }
    fun changeLyricsViewMode(value: String) = updateStringSetting(KEY_LYRICS_VIEW, value, setOf("sync", "letters", "plain")) { lyricsViewMode = it }
    fun changeLyricSpacing(value: String) = updateStringSetting(KEY_LYRICS_SPACING, value, setOf("compact", "normal", "wide")) { lyricSpacing = it }

    fun changeLyricsDuet(enabled: Boolean) {
        lyricsDuet = enabled
        prefs.edit().putBoolean(KEY_LYRICS_DUET, enabled).apply()
    }

    fun changeLyricsBlur(enabled: Boolean) {
        lyricsBlur = enabled
        prefs.edit().putBoolean(KEY_LYRICS_BLUR, enabled).apply()
    }

    fun changeLyricsAutoScroll(enabled: Boolean) {
        lyricsAutoScroll = enabled
        prefs.edit().putBoolean(KEY_LYRICS_AUTO_SCROLL, enabled).apply()
    }

    private fun updateStringSetting(
        key: String,
        value: String,
        allowed: Set<String>,
        updateState: (String) -> Unit
    ) {
        val normalized = value.takeIf { it in allowed } ?: return
        updateState(normalized)
        prefs.edit().putString(key, normalized).apply()
    }

    // ---- Biblioteca ----
    var tracks by mutableStateOf<List<MusicTrack>>(emptyList())
        private set
    var libraryLoaded by mutableStateOf(false)
        private set
    var libraryLoading by mutableStateOf(false)
        private set
    var authorizedFolders by mutableStateOf(NativeLibrarySources.folders(app))
        private set
    var missingTracks by mutableStateOf(NativeLibrarySources.missingTracks(app))
        private set
    var ignoredTrackCount by mutableIntStateOf(NativeLibrarySources.ignoredTrackIds(app).size)
        private set
    var lastLibraryUpdateSummary by mutableStateOf<String?>(null)
        private set
    private var tracksById: Map<Long, MusicTrack> = emptyMap()

    /** Agrupaciones locales calculadas al actualizar la biblioteca. */
    var albumGroups by mutableStateOf<List<AlbumGroup>>(emptyList())
        private set
    var artistGroups by mutableStateOf<List<ArtistGroup>>(emptyList())
        private set

    /** Metadatos personalizados (título, artista, álbum, portada) guardados dentro de la app. */
    private var metadataOverrides: Map<Long, TrackOverride> = TrackMetadataStore.all(app)

    private fun applyOverride(track: MusicTrack): MusicTrack {
        val custom = metadataOverrides[track.id] ?: return track
        val album = custom.album.ifBlank { track.album }
        return track.copy(
            title = custom.title.ifBlank { track.title },
            artist = custom.artist.ifBlank { track.artist },
            album = album,
            albumEdited = album != track.album
        )
    }

    /**
     * Guarda título, artista, álbum y portada de una canción como metadatos propios de la app.
     * No modifica el archivo de audio original. El audio en reproducción no se toca.
     */
    fun saveTrackMetadata(
        track: MusicTrack,
        title: String,
        artist: String,
        album: String,
        cover: CoverEdit,
        onResult: (Boolean, String?) -> Unit
    ) {
        val context = getApplication<Application>()
        val cleanTitle = title.trim().replace(Regex("\\s+"), " ")
        if (cleanTitle.isEmpty()) {
            onResult(false, tr("El nombre de la canción no puede estar vacío."))
            return
        }
        val cleanArtist = artist.trim().replace(Regex("\\s+"), " ").ifEmpty { "Artista desconocido" }
        val cleanAlbum = album.trim().replace(Regex("\\s+"), " ").ifEmpty { "Álbum desconocido" }
        viewModelScope.launch {
            val failure = withContext(Dispatchers.IO) {
                runCatching {
                    val current = TrackMetadataStore.get(context, track.id)
                    var coverPath = current?.coverPath
                    var coverRemoved = current?.coverRemoved ?: false
                    when (cover) {
                        is CoverEdit.Replace -> {
                            coverPath = TrackMetadataStore.importCover(context, track.id, cover.uri)
                            coverRemoved = false
                        }
                        CoverEdit.Remove -> {
                            TrackMetadataStore.deleteCover(context, track.id)
                            coverPath = null
                            coverRemoved = true
                        }
                        CoverEdit.Keep -> Unit
                    }
                    TrackMetadataStore.save(
                        context, track.id,
                        TrackOverride(cleanTitle, cleanArtist, cleanAlbum, coverPath, coverRemoved)
                    )
                }.exceptionOrNull()
            }
            if (failure != null) {
                Log.w(TAG, "No se pudieron guardar los metadatos de ${track.id}", failure)
                val message = if (failure is IllegalStateException || failure is IllegalArgumentException) {
                    failure.message
                } else null
                onResult(false, message ?: tr("No se pudieron guardar los cambios."))
                return@launch
            }
            metadataOverrides = TrackMetadataStore.all(context)
            tracks = tracks.map {
                if (it.id == track.id) {
                    it.copy(
                        title = cleanTitle,
                        artist = cleanArtist,
                        album = cleanAlbum,
                        albumEdited = it.albumEdited || cleanAlbum != it.album
                    )
                } else it
            }
            tracksById = tracks.associateBy { it.id }
            albumGroups = MusicGroups.buildAlbums(tracks)
            artistGroups = MusicGroups.buildArtists(tracks)
            ArtworkLoader.invalidate(track.id)
            controller?.let { rebuildQueue(it) }
            onResult(true, null)
        }
    }

    fun albumGroup(key: String): AlbumGroup? = albumGroups.firstOrNull { it.key == key }
    /** Perfil del artista, incluidas las colaboraciones y otras canciones donde participa. */
    fun artistGroup(key: String): ArtistGroup? =
        MusicGroups.buildArtistProfile(key, tracks) ?: artistGroups.firstOrNull { it.key == key }

    fun autoPlaylistTracks(id: String): List<MusicTrack> = when (id) {
        "recent" -> recentlyPlayedIds.mapNotNull { tracksById[it] }
        "most" -> mostPlayed(playCounts, tracksById)
        "liked" -> tracks.filter { it.id in favoriteIds }.sortedBy { it.title.lowercase() }
        "added" -> tracks.sortedByDescending { it.dateAdded }
        else -> emptyList()
    }

    // ---- Listas propias, recomendaciones y copia de seguridad ----
    // Las escuchas las anota el servicio (también en segundo plano); aquí solo se vuelven a leer.
    private val countsListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == KEY_PLAY_COUNTS) playCounts = readPlayCounts()
    }.also { prefs.registerOnSharedPreferenceChangeListener(it) }

    var playlists by mutableStateOf(PlaylistStore.load(app))
        private set

    fun playlistTracks(id: String): List<MusicTrack> =
        playlists.firstOrNull { it.id == id }?.trackIds?.mapNotNull { tracksById[it] }.orEmpty()

    private fun storePlaylists(updated: List<UserPlaylist>): Boolean =
        runCatching { PlaylistStore.save(getApplication<Application>(), updated) }
            .onSuccess { playlists = updated }
            .onFailure { Log.e(TAG, "No se pudieron guardar las listas", it) }.isSuccess

    fun createPlaylist(name: String): String? {
        val list = UserPlaylist(PlaylistStore.newId(), name.trim())
        return if (list.name.isNotEmpty() && storePlaylists(playlists + list)) list.id else null
    }

    fun updatePlaylist(id: String, change: (UserPlaylist) -> UserPlaylist) {
        storePlaylists(playlists.map { if (it.id == id) change(it) else it })
    }

    fun setPlaylistCover(id: String, cover: String?) {
        val old = playlists.firstOrNull { it.id == id }?.cover
        updatePlaylist(id) { it.copy(cover = cover) }
        if (old != cover) PlaylistStore.deleteCover(getApplication<Application>(), old)
    }

    fun deletePlaylist(id: String) {
        val list = playlists.firstOrNull { it.id == id } ?: return
        if (storePlaylists(playlists.filterNot { it.id == id })) {
            PlaylistStore.deleteCover(getApplication<Application>(), list.cover)
            PlaylistStore.deleteBackground(getApplication<Application>(), list.background.media)
        }
    }

    /** Cada lista guarda su propio fondo; los archivos sustituidos se borran solo si el cambio se guardó. */
    fun setPlaylistBackground(id: String, background: PlaylistBackground) {
        val old = playlists.firstOrNull { it.id == id }?.background?.media
        val clean = background.sanitized()
        updatePlaylist(id) { it.copy(background = clean) }
        if (old != clean.media && playlists.firstOrNull { it.id == id }?.background == clean) {
            PlaylistStore.deleteBackground(getApplication<Application>(), old)
        }
    }

    fun recommendations(): List<Pick> {
        // Los grupos «desconocidos» no se recomiendan como artista o álbum.
        val albumOf = HashMap<Long, String>()
        albumGroups.filter { it.title != MusicGroups.UNKNOWN_ALBUM }.forEach { g -> g.tracks.forEach { albumOf[it.id] = g.key } }
        val artistOf = HashMap<Long, String>()
        artistGroups.filter { it.name != MusicGroups.UNKNOWN_ARTIST }.forEach { g -> g.tracks.forEach { artistOf[it.id] = g.key } }
        return Recommender.recommend(
            tracks.map { SongInfo(it.id, artistOf[it.id].orEmpty(), albumOf[it.id].orEmpty(), it.dateAdded) },
            playCounts, recentlyPlayedIds, favoriteIds, playlists, System.currentTimeMillis() / 86_400_000L
        )
    }

    var backupMessage by mutableStateOf<String?>(null)
        private set
    /** true tras importar: hay que cerrar la app para que todo se vuelva a leer. */
    var restartNeeded by mutableStateOf(false)
        private set

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val done = withContext(Dispatchers.IO) { runCatching { BackupManager.export(getApplication<Application>(), uri) } }
            backupMessage = if (done.isSuccess) tr("Copia de seguridad guardada.") else tr("No se pudo guardar la copia.")
        }
    }

    fun importBackup(uri: Uri) {
        controller?.pause()
        viewModelScope.launch {
            val done = withContext(Dispatchers.IO) { runCatching { BackupManager.import(getApplication<Application>(), uri) } }
            done.onFailure { Log.e(TAG, "No se pudo importar la copia", it) }
            restartNeeded = done.isSuccess
            backupMessage = if (done.isSuccess) tr("Copia importada. Cierra la app y vuelve a abrirla.")
            else tr("El archivo no es una copia de seguridad válida.")
        }
    }

    // ---- Análisis musical local: BPM, energía, espectro y rango dinámico ----
    private val analysisStore by lazy {
        AnalysisCenter.store(getApplication<Application>().applicationContext)
    }
    private val analysisFailed get() = AnalysisCenter.failed
    private var analysisWatchJob: Job? = null
    private var screenVisible = false

    var analysisAuto by mutableStateOf(prefs.getBoolean(KEY_ANALYSIS_AUTO, true))
        private set
    var analysisRunning by mutableStateOf(AnalysisCenter.running)
        private set
    var analysisAnalyzed by mutableIntStateOf(0)
        private set
    var analysisRevision by mutableIntStateOf(0)
        private set

    fun analysisSnapshot(): Map<Long, TrackAnalysis> {
        val revision = analysisRevision
        return if (revision >= 0) analysisStore.snapshot() else emptyMap()
    }

    var analysisFailedCount by mutableIntStateOf(0)
        private set
    var analysisNote by mutableStateOf<String?>(null)
        private set

    private fun refreshAnalysisCount() {
        analysisAnalyzed = tracks.count { analysisStore.isCurrent(it) }
        analysisFailedCount = tracks.count { it.id in analysisFailed && !analysisStore.isCurrent(it) }
        analysisNote = AnalysisCenter.stopReason
        analysisRevision += 1
    }

    private fun pendingAnalysisTracks(): List<MusicTrack> {
        val recent = recentlyPlayedIds.toSet()
        return tracks.filter {
            it.duration >= 3_000L && it.id !in analysisFailed && !analysisStore.isCurrent(it)
        }.sortedWith(compareByDescending<MusicTrack> { it.id in recent }.thenByDescending { it.dateAdded })
    }

    private fun maybeAutoStartAnalysis() {
        if (!analysisAuto || !screenVisible || !libraryLoaded || AnalysisCenter.running) return
        val powerManager = getApplication<Application>().getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (powerManager?.isPowerSaveMode == true) return
        startAnalysisInternal(retryFailed = false)
    }

    /** Observa resultados compartidos del servicio; el trabajo continúa aunque la pantalla pase al fondo. */
    private fun watchAnalysis() {
        analysisWatchJob?.cancel()
        analysisWatchJob = viewModelScope.launch {
            snapshotFlow { AnalysisCenter.running to AnalysisCenter.revision }.collect { (running, revision) ->
                analysisRunning = running
                if (revision >= 0) refreshAnalysisCount()
            }
        }
    }

    /** Inicia el análisis en el dispositivo con una notificación de progreso (acción de la persona). */
    fun startAnalysis() = startAnalysisInternal(retryFailed = true)

    private fun startAnalysisInternal(retryFailed: Boolean) {
        if (AnalysisCenter.running) {
            analysisRunning = true
            return
        }
        var pending = pendingAnalysisTracks()
        if (pending.isEmpty() && retryFailed && analysisFailed.isNotEmpty()) {
            // Reintento manual de las canciones que fallaron; el automático nunca las repite en bucle.
            analysisFailed.clear()
            pending = pendingAnalysisTracks()
        }
        if (pending.isEmpty()) {
            refreshAnalysisCount()
            return
        }
        val ids = pending.map { it.id }.toLongArray()
        AnalysisCenter.enqueue(pending)
        val started = AnalysisService.start(
            getApplication<Application>().applicationContext,
            ids
        )
        if (started) {
            AnalysisCenter.running = true
            analysisRunning = true
        } else {
            AnalysisCenter.running = false
            analysisRunning = false
        }
    }

    fun stopAnalysis() {
        AnalysisService.stop(getApplication<Application>().applicationContext)
    }

    fun refreshAnalysis() {
        AnalysisService.stop(getApplication<Application>().applicationContext)
        viewModelScope.launch {
            while (AnalysisCenter.running) delay(50)
            analysisStore.clear()
            analysisFailed.clear()
            refreshAnalysisCount()
            if (screenVisible) startAnalysis()
        }
    }

    fun changeAnalysisAuto(enabled: Boolean) {
        analysisAuto = enabled
        prefs.edit().putBoolean(KEY_ANALYSIS_AUTO, enabled).apply()
        if (enabled) maybeAutoStartAnalysis() else stopAnalysis()
    }

    /** Reproduce una colección como cola cerrada: al acabar no salta a la biblioteca global. */
    fun playCollection(list: List<MusicTrack>, shuffle: Boolean = false) {
        val c = controller ?: return
        if (list.isEmpty()) return
        // «Repetir» se respeta; solo «repetir una» se quita para no quedarse en la primera canción de la colección.
        if (c.repeatMode == Player.REPEAT_MODE_ONE) c.repeatMode = Player.REPEAT_MODE_OFF
        c.shuffleModeEnabled = shuffle
        val startIndex = if (shuffle) list.indices.random() else 0
        c.setMediaItems(list.map { it.toMediaItem() }, startIndex, 0L)
        c.prepare()
        c.play()
    }

    var recentlyPlayedIds by mutableStateOf(readRecentlyPlayed())
        private set
    var playCounts by mutableStateOf(readPlayCounts())
        private set
    var favoriteIds by mutableStateOf(readFavoriteIds())
        private set

    fun isFavorite(trackId: Long): Boolean = trackId in favoriteIds

    fun toggleFavorite(trackId: Long) {
        val updated = favoriteIds.toMutableSet()
        if (!updated.add(trackId)) updated.remove(trackId)
        favoriteIds = updated
        prefs.edit().putStringSet(KEY_FAVORITES, updated.map(Long::toString).toSet()).apply()
    }

    private fun readRecentlyPlayed(): List<Long> =
        prefs.getString(KEY_PLAY_HISTORY, "").orEmpty()
            .split(",")
            .mapNotNull { it.toLongOrNull() }
            .distinct()
            .take(50)

    private fun readPlayCounts(): Map<Long, Int> =
        prefs.getStringSet(KEY_PLAY_COUNTS, emptySet()).orEmpty()
            .mapNotNull { value ->
                val parts = value.split(":")
                val id = parts.getOrNull(0)?.toLongOrNull()
                val count = parts.getOrNull(1)?.toIntOrNull()
                if (id == null || count == null) null else id to count
            }.toMap()

    private fun readFavoriteIds(): Set<Long> =
        prefs.getStringSet(KEY_FAVORITES, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

    private fun recordCurrentTrack() {
        val track = currentTrack ?: return
        val updatedRecent = (listOf(track.id) + recentlyPlayedIds.filterNot { it == track.id }).take(50)
        recentlyPlayedIds = updatedRecent

        prefs.edit()
            .putString(KEY_PLAY_HISTORY, updatedRecent.joinToString(","))
            .apply()
    }

    /** Todo lo que hay en la biblioteca guardada, antes de ocultar canciones quitadas o cortas. */
    private var libraryEntries: List<CachedTrack> = emptyList()
    private var libraryCacheRead = false
    private var refreshAgain = false
    private var unhideSources: Set<String> = emptySet()
    private var unhideUris: Set<String> = emptySet()

    /** true cuando ya se revisó MediaStore con permiso (para revisar de nuevo al concederlo). */
    var scannedWithPermission = false
        private set
    var foldersOnly by mutableStateOf(NativeLibrarySources.usesFoldersOnly(app))
        private set
    var hideShortTracks by mutableStateOf(NativeLibrarySources.hideShortTracks(app))
        private set
    var libraryProblem by mutableStateOf<String?>(null)
        private set

    /** Publica lo visible a partir de la caché, sin leer ningún archivo. */
    private var publishJob: kotlinx.coroutines.Job? = null

    /** Filtra, ordena y agrupa fuera del hilo principal (con miles de canciones bloqueaba la interfaz). */
    private fun publishLibrary(): kotlinx.coroutines.Job {
        publishJob?.cancel()
        return viewModelScope.launch {
            val context = getApplication<Application>()
            val entries = libraryEntries
            val onlyFolders = foldersOnly
            val hideShort = hideShortTracks
            class Result(
                val sorted: List<MusicTrack>, val byId: Map<Long, MusicTrack>, val albums: List<AlbumGroup>,
                val artists: List<ArtistGroup>, val ignored: Int, val folders: List<AuthorizedMusicFolder>
            )
            val result = withContext(Dispatchers.Default) {
                val ignored = NativeLibrarySources.ignoredTrackIds(context)
                val folders = NativeLibrarySources.folders(context)
                val folderSources = folders.map { LibraryStore.folderSource(it.uri) }.toSet()
                val visible = entries.filter { entry ->
                    when {
                        entry.source == LibraryStore.IMPORT -> true
                        onlyFolders -> entry.source in folderSources
                        else -> entry.source == LibraryStore.MEDIA
                    }
                }.map { it.track }
                    .filterNot { it.id in ignored || (hideShort && LibraryLogic.isShortTrack(it.duration)) }
                    .map { localized(applyOverride(it)) }
                Result(
                    visible.sortedBy { it.title.lowercase() }, visible.associateBy { it.id },
                    MusicGroups.buildAlbums(visible), MusicGroups.buildArtists(visible), ignored.size, folders
                )
            }
            ArtistNames.learn(result.sorted.map { it.artist })
            tracksById = result.byId
            tracks = result.sorted
            albumGroups = result.albums
            artistGroups = result.artists
            ignoredTrackCount = result.ignored
            authorizedFolders = result.folders
            refreshMotionMedia()
            refreshAnalysisCount()
            controller?.let { rebuildQueue(it) }
        }.also { publishJob = it }
    }

    /** La biblioteca guarda los nombres desconocidos en español; aquí se muestran en el idioma elegido. */
    private fun localized(track: MusicTrack): MusicTrack = track.copy(
        title = if (track.title == "Título desconocido") tr("Título desconocido") else track.title,
        artist = if (track.artist == "Artista desconocido") MusicGroups.UNKNOWN_ARTIST else track.artist,
        album = if (track.album == "Álbum desconocido") MusicGroups.UNKNOWN_ALBUM else track.album
    )

    fun changeLanguage(language: AppLanguage) {
        L10nLoader.select(getApplication<Application>(), language)
        publishLibrary()
        lastLibraryUpdateSummary = null
    }

    /** Muestra la biblioteca guardada y después busca cambios (solo se leen archivos nuevos o modificados). */
    fun loadLibrary() {
        if (libraryLoading) {
            refreshAgain = true
            return
        }
        libraryLoading = true
        viewModelScope.launch {
            val context = getApplication<Application>()
            try {
                if (!libraryCacheRead) {
                    libraryEntries = withContext(Dispatchers.IO) { LibraryStore.load(context) }
                    libraryCacheRead = true
                    if (libraryEntries.isNotEmpty()) {
                        publishLibrary().join()
                        libraryLoaded = true
                    }
                }
                do {
                    refreshAgain = false
                    val previous = libraryEntries
                    val withPermission = LibraryStore.hasMediaPermission(context)
                    val refreshed = withContext(Dispatchers.IO) {
                        LibraryStore.refresh(context, previous).also { LibraryStore.save(context, it.entries) }
                    }
                    libraryEntries = refreshed.entries
                    if (withPermission) scannedWithPermission = true

                    if (unhideSources.isNotEmpty() || unhideUris.isNotEmpty()) {
                        // Al volver a elegir una carpeta, sus canciones vuelven a verse aunque antes se hubieran quitado.
                        NativeLibrarySources.unignoreTrackIds(
                            context,
                            refreshed.entries.filter { it.source in unhideSources || it.track.uri.toString() in unhideUris }
                                .map { it.track.id }
                        )
                        unhideSources = emptySet()
                        unhideUris = emptySet()
                    }
                    val present = refreshed.entries.mapTo(HashSet()) { it.track.uri.toString() }
                    val missing = (missingTracks + refreshed.removed)
                        .filterNot { it.uri.toString() in present }
                        .distinctBy { it.uri.toString() }
                    if (missing != missingTracks) {
                        missingTracks = missing
                        NativeLibrarySources.saveMissingTracks(context, missing)
                    }
                    libraryProblem = if (refreshed.lostPermission.isNotEmpty()) {
                        tr("Se perdió el permiso de: {0}. Vuelve a elegir la carpeta en ", refreshed.lostPermission.joinToString()) +
                            tr("Ajustes › Biblioteca musical. Tu biblioteca se conserva.")
                    } else null

                    val before = previous.mapTo(HashSet()) { it.track.id }
                    publishLibrary().join()
                    libraryLoaded = true
                    lastLibraryUpdateSummary = buildString {
                        append(tr("{0} nuevas • {1} visibles", refreshed.entries.count { it.track.id !in before }, tracks.size))
                        if (missingTracks.isNotEmpty()) append(tr(" • {0} no disponibles", missingTracks.size))
                        if (refreshed.failed.isNotEmpty()) append(tr(" • no se pudo revisar: {0}", refreshed.failed.joinToString()))
                    }
                    maybeAutoStartAnalysis()
                } while (refreshAgain)
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e(TAG, "No se pudo actualizar la biblioteca musical", error)
                lastLibraryUpdateSummary = tr("No se pudo actualizar la biblioteca. Se conserva la anterior.")
            } finally {
                libraryLoading = false
            }
        }
    }

    fun updateLibrary() = loadLibrary()

    fun changeHideShortTracks(enabled: Boolean) {
        hideShortTracks = enabled
        NativeLibrarySources.setHideShortTracks(getApplication<Application>(), enabled)
        publishLibrary()
    }

    fun changeFoldersOnly(enabled: Boolean) {
        foldersOnly = enabled
        NativeLibrarySources.setFoldersOnly(getApplication<Application>(), enabled)
        publishLibrary()
        loadLibrary()
    }

    fun addAuthorizedFolder(uri: Uri, name: String): Boolean {
        val context = getApplication<Application>()
        val permissionGranted = runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }.isSuccess
        if (!permissionGranted) return false
        NativeLibrarySources.addFolder(context, AuthorizedMusicFolder(uri.toString(), name))
        NativeLibrarySources.setFoldersOnly(context, true)
        foldersOnly = true
        unhideSources = unhideSources + LibraryStore.folderSource(uri.toString())
        authorizedFolders = NativeLibrarySources.folders(context)
        return true
    }

    fun removeAuthorizedFolder(uri: String) {
        val context = getApplication<Application>()
        LibraryStore.releasePermission(context, uri)
        NativeLibrarySources.removeFolder(context, uri)
        publishLibrary()
    }

    fun importMusicFiles(uris: List<Uri>): Int {
        val context = getApplication<Application>()
        val permitted = mutableListOf<String>()
        uris.distinctBy { it.toString() }.forEach { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                permitted += uri.toString()
            }.onFailure { Log.w(TAG, "No se pudo conservar el permiso de $uri", it) }
        }
        if (permitted.isNotEmpty()) {
            NativeLibrarySources.addImportedUris(context, permitted)
            unhideUris = unhideUris + permitted
            loadLibrary()
        }
        return permitted.size
    }

    fun ignoreTrack(track: MusicTrack) {
        NativeLibrarySources.ignoreTrackIds(getApplication<Application>(), listOf(track.id))
        publishLibrary()
    }

    fun clearLibrary() {
        NativeLibrarySources.ignoreTrackIds(getApplication<Application>(), tracks.map { it.id })
        publishLibrary()
        controller?.clearMediaItems()
    }

    fun restoreIgnoredTracks() {
        NativeLibrarySources.restoreIgnored(getApplication<Application>())
        publishLibrary()
    }

    fun pruneMissingTracks() {
        val context = getApplication<Application>()
        NativeLibrarySources.pruneMissingUris(context, missingTracks)
        val gone = missingTracks.mapTo(HashSet()) { it.uri.toString() }
        missingTracks = emptyList()
        libraryEntries = libraryEntries.filterNot { it.track.uri.toString() in gone }
        publishLibrary()
        val entries = libraryEntries
        viewModelScope.launch(Dispatchers.IO) { LibraryStore.save(context, entries) }
    }

    // ---- Estado del reproductor ----
    var queue by mutableStateOf<List<MusicTrack>>(emptyList())
        private set
    var currentIndex by mutableIntStateOf(-1)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var shuffle by mutableStateOf(false)
        private set
    var repeatMode by mutableIntStateOf(Player.REPEAT_MODE_OFF)
        private set

    val currentTrack: MusicTrack? get() = queue.getOrNull(currentIndex)

    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var tickerJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.contains(Player.EVENT_TIMELINE_CHANGED)) rebuildQueue(player)
            syncState(player)
            if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) recordCurrentTrack()
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "Error durante la reproducción", error)
        }
    }

    init {
        val context = app.applicationContext
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching { future.get() }
                .onSuccess { c ->
                    controller = c
                    c.addListener(listener)
                    if (c.mediaItemCount == 0) c.repeatMode = Player.REPEAT_MODE_OFF
                    rebuildQueue(c)
                    syncState(c)
                    sendPlaybackOptions()
                    when (sleepTimerMode) {
                        "time" -> if (sleepTimerEndAtMs > System.currentTimeMillis()) {
                            c.sendCustomCommand(
                                SessionCommand(PlaybackService.ACTION_SET_SLEEP_TIMER, Bundle.EMPTY),
                                Bundle().apply {
                                    putString(PlaybackService.ARG_TIMER_MODE, "time")
                                    putLong(PlaybackService.ARG_TIMER_END_AT, sleepTimerEndAtMs)
                                }
                            )
                        } else cancelSleepTimer()
                        "track" -> if (c.mediaItemCount > 0) {
                            c.sendCustomCommand(
                                SessionCommand(PlaybackService.ACTION_SET_SLEEP_TIMER, Bundle.EMPTY),
                                Bundle().apply { putString(PlaybackService.ARG_TIMER_MODE, "track") }
                            )
                        } else cancelSleepTimer()
                    }
                }
                .onFailure { Log.e(TAG, "No se pudo conectar con PlaybackService", it) }
        }, ContextCompat.getMainExecutor(context))
    }

    /** La pantalla avisa si está visible: solo entonces se actualiza el tiempo cada medio segundo. */
    fun setScreenVisible(visible: Boolean) {
        screenVisible = visible
        // Al volver a primer plano (p. ej. tras bloquear y desbloquear) se reintentan los vídeos que habían fallado.
        if (visible) retryMotionMedia()
        if (visible) {
            watchAnalysis()
            maybeAutoStartAnalysis()
        } else {
            analysisWatchJob?.cancel()
            analysisWatchJob = null
        }
        tickerJob?.cancel()
        tickerJob = null
        if (!visible) return
        controller?.let { syncState(it) }
        tickerJob = viewModelScope.launch {
            while (true) {
                controller?.let { c ->
                    if (c.isPlaying) positionMs = c.currentPosition.coerceAtLeast(0L)
                }
                val storedTimerMode = prefs.getString(KEY_SLEEP_TIMER_MODE, "none") ?: "none"
                if (storedTimerMode != sleepTimerMode) {
                    sleepTimerMode = storedTimerMode
                    sleepTimerEndAtMs = prefs.getLong(KEY_SLEEP_TIMER_END_AT, 0L)
                }
                sleepTimerRemainingMs = if (sleepTimerMode == "time") {
                    (sleepTimerEndAtMs - System.currentTimeMillis()).coerceAtLeast(0L)
                } else 0L
                if (sleepTimerMode == "time" && sleepTimerEndAtMs > 0L && sleepTimerRemainingMs == 0L) {
                    sleepTimerMode = "none"
                    sleepTimerEndAtMs = 0L
                    prefs.edit().remove(KEY_SLEEP_TIMER_END_AT).remove(KEY_SLEEP_TIMER_MODE).apply()
                }
                delay(500)
            }
        }
    }

    private fun syncState(p: Player) {
        isPlaying = p.playWhenReady &&
            p.playbackState != Player.STATE_IDLE &&
            p.playbackState != Player.STATE_ENDED
        currentIndex = if (p.mediaItemCount == 0) -1 else p.currentMediaItemIndex
        shuffle = p.shuffleModeEnabled
        repeatMode = p.repeatMode
        positionMs = p.currentPosition.coerceAtLeast(0L)
        durationMs = p.duration.takeIf { it != C.TIME_UNSET && it > 0 }
            ?: currentTrack?.duration
            ?: 0L
    }

    private fun rebuildQueue(p: Player) {
        val list = ArrayList<MusicTrack>(p.mediaItemCount)
        for (i in 0 until p.mediaItemCount) list += resolve(p.getMediaItemAt(i))
        queue = list
    }

    /**
     * Resolve the actual Media3 order. Queue list indices do not represent playback
     * order when shuffle is enabled, so the UI must follow the player's timeline.
     */
    fun upcomingQueueIndices(): List<Int> = traverseQueue(forward = true)

    fun previousQueueIndices(): List<Int> = traverseQueue(forward = false)

    private fun traverseQueue(forward: Boolean): List<Int> {
        val player = controller ?: return emptyList()
        val count = player.mediaItemCount
        val current = player.currentMediaItemIndex
        if (count <= 1 || current !in 0 until count || player.currentTimeline.isEmpty) return emptyList()

        val timeline = player.currentTimeline
        val visited = mutableSetOf(current)
        val result = mutableListOf<Int>()
        var cursor = current
        var attempts = 0
        while (attempts < count) {
            cursor = if (forward) {
                timeline.getNextWindowIndex(cursor, player.repeatMode, player.shuffleModeEnabled)
            } else {
                timeline.getPreviousWindowIndex(cursor, player.repeatMode, player.shuffleModeEnabled)
            }
            if (cursor == C.INDEX_UNSET || cursor !in 0 until count || !visited.add(cursor)) break
            result += cursor
            attempts++
        }
        return result
    }

    private fun resolve(item: MediaItem): MusicTrack {
        val id = item.mediaId.toLongOrNull()
        if (id != null) tracksById[id]?.let { return it }
        if (id != null) libraryEntries.firstOrNull { it.track.id == id }?.let { return applyOverride(it.track) }
        return MusicTrack(
            id = id ?: -1L,
            title = item.mediaMetadata.title?.toString() ?: tr("Título desconocido"),
            artist = item.mediaMetadata.artist?.toString() ?: tr("Artista desconocido"),
            album = item.mediaMetadata.albumTitle?.toString() ?: tr("Álbum desconocido"),
            albumId = 0L,
            duration = 0L,
            uri = item.localConfiguration?.uri ?: Uri.EMPTY,
            dateAdded = 0L
        )
    }

    private fun MusicTrack.toMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setArtworkUri(SystemArtwork.uriFor(id, albumId, uri))
                .build()
        )
        .build()

    // ---- Acciones ----
    fun play(track: MusicTrack, list: List<MusicTrack> = tracks) {
        val c = controller ?: return
        if (list.isEmpty()) return
        val index = list.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        c.setMediaItems(list.map { it.toMediaItem() }, index, 0L)
        c.prepare()
        c.play()
    }

    fun playShuffled(list: List<MusicTrack> = tracks) {
        val c = controller ?: return
        if (list.isEmpty()) return
        c.shuffleModeEnabled = true
        c.setMediaItems(list.map { it.toMediaItem() }, list.indices.random(), 0L)
        c.prepare()
        c.play()
    }

    fun togglePlayPause() {
        val c = controller ?: return
        // Se decide con playWhenReady (igual que la interfaz): durante el buffering isPlaying es false
        // aunque la música deba sonar, y un toque no debe interpretarse como «reanudar».
        val shouldPause = c.playWhenReady &&
            c.playbackState != Player.STATE_IDLE &&
            c.playbackState != Player.STATE_ENDED
        if (shouldPause) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE && c.mediaItemCount > 0) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(0, 0L)
            c.play()
        }
    }

    fun next() {
        controller?.seekToNextMediaItem()
    }

    /** Igual que en el original: si ya pasaron 3 s, «Anterior» reinicia la canción. */
    fun previous() {
        controller?.let { player ->
            if (player.currentPosition > PREVIOUS_RESTART_THRESHOLD_MS) {
                player.seekTo(0L)
            } else {
                player.seekToPrevious()
            }
        }
    }

    /** Posición estimada ahora mismo (cálculo local del MediaController); solo desde el hilo principal. */
    fun livePosition(): Long = controller?.currentPosition?.coerceAtLeast(0L) ?: positionMs

    fun seekTo(ms: Long) {
        controller?.seekTo(ms)
        positionMs = ms
    }

    fun toggleShuffle() {
        controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    }

    fun cycleRepeat() {
        controller?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
                else -> Player.REPEAT_MODE_ALL
            }
        }
    }

    fun playAt(index: Int) {
        val c = controller ?: return
        if (index !in 0 until c.mediaItemCount) return
        c.seekTo(index, 0L)
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        c.play()
    }

    fun removeAt(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount) c.removeMediaItem(index)
    }

    fun playNext(track: MusicTrack) = enqueue(track, playNext = true)

    fun addToQueue(track: MusicTrack) = enqueue(track, playNext = false)

    /**
     * Con el orden aleatorio activado, el índice siguiente de la lista no es la siguiente canción que sonará, y Media3
     * colocaría la pista nueva en un sitio al azar. En ese caso el servicio la inserta en el orden real de reproducción.
     */
    private fun enqueue(track: MusicTrack, playNext: Boolean) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) {
            play(track, listOf(track))
            return
        }
        val item = track.toMediaItem()
        if (!c.shuffleModeEnabled) {
            c.addMediaItem(if (playNext) c.currentMediaItemIndex + 1 else c.mediaItemCount, item)
            return
        }
        c.sendCustomCommand(
            SessionCommand(PlaybackService.ACTION_ENQUEUE, Bundle.EMPTY),
            Bundle().apply {
                putString(PlaybackService.ARG_ITEM_ID, item.mediaId)
                putString(PlaybackService.ARG_ITEM_URI, track.uri.toString())
                putString(PlaybackService.ARG_ITEM_TITLE, track.title)
                putString(PlaybackService.ARG_ITEM_ARTIST, track.artist)
                putString(PlaybackService.ARG_ITEM_ALBUM, track.album)
                putString(PlaybackService.ARG_ITEM_ARTWORK, item.mediaMetadata.artworkUri?.toString())
                putBoolean(PlaybackService.ARG_PLAY_NEXT, playNext)
            }
        )
    }

    override fun onCleared() {
        tickerJob?.cancel()
        analysisWatchJob?.cancel()
        controller?.removeListener(listener)
        controllerFuture?.let { runCatching { MediaController.releaseFuture(it) } }
        controller = null
        controllerFuture = null
        super.onCleared()
    }

    private companion object {
        const val TAG = "PulsarRM-Native"
        const val KEY_THEME = "theme_mode"
        const val KEY_ACCENT_THEME = "accent_theme"
        const val KEY_ANIMATIONS = "animation_preference"
        const val KEY_VISUAL_EFFECTS = "visual_effects"
        const val KEY_REFRESH_RATE_HZ = "refresh_rate_hz"
        const val KEY_HIDE_STATUS_BAR = "hide_status_bar"
        const val KEY_AUDIO_LIMITER = "audio_limiter"
        const val KEY_AUDIO_MONO = "audio_mono"
        const val KEY_AUDIO_BALANCE = "audio_balance"
        const val KEY_GAPLESS_PLAYBACK = "gapless_playback"
        const val KEY_CROSSFADE_ENABLED = "crossfade_enabled"
        const val KEY_CROSSFADE_SECONDS = "crossfade_seconds"
        const val KEY_SLEEP_TIMER_END_AT = "sleep_timer_end_at"
        const val KEY_SLEEP_TIMER_MODE = "sleep_timer_mode"
        const val KEY_LYRICS_BACKGROUND = "lyrics_background"
        const val KEY_KEEP_LYRICS_SCREEN_ON = "keep_lyrics_screen_on"
        const val KEY_CUSTOM_FONT_PATH = "custom_lyrics_font_path"
        const val KEY_CUSTOM_FONT_NAME = "custom_lyrics_font_name"
        const val MAX_CUSTOM_FONT_BYTES = 10L * 1024L * 1024L
        const val PREVIOUS_RESTART_THRESHOLD_MS = 3_000L
        const val KEY_ALBUM_COLOR_EXTRACTION = "album_color_extraction"
        const val KEY_COVER_INTENSITY = "cover_color_intensity"
        const val KEY_ANALYSIS_AUTO = "music_analysis_auto"
        const val KEY_MINI_PLAYER_STYLE = "mini_player_style"
        val MINI_PLAYER_STYLE_IDS = setOf("material", "glassy")
        const val LEGACY_KEY_CANVAS_ENABLED = "canvas_enabled"
        const val LEGACY_KEY_ANIMATED_COVERS_ENABLED = "animated_covers_enabled"
        const val KEY_PLAYER_STYLE = "player_style"
        const val KEY_PLAYER_BG_KIND = "player_background_kind"
        const val KEY_PLAYER_BG_URI = "player_background_uri"
        const val KEY_PLAYER_BG_NAME = "player_background_name"
        const val KEY_PLAYER_BG_OPACITY = "player_background_opacity"
        const val KEY_PLAYER_BG_BLUR_ENABLED = "player_background_blur_enabled"
        const val KEY_PLAYER_BG_BLUR_LEVEL = "player_background_blur_level"
        const val KEY_CANVAS_HIDDEN_IDS = "canvas_hidden_track_ids"

        /** Ajustes visuales principales que las Experiencias suspenden y de los que guardan una copia. */
        val VISUAL_SNAPSHOT_KEYS = setOf(
            KEY_THEME, KEY_ACCENT_THEME, KEY_ALBUM_COLOR_EXTRACTION, KEY_COVER_INTENSITY, KEY_MINI_PLAYER_STYLE,
            KEY_PLAYER_STYLE, KEY_PLAYER_BG_KIND, KEY_PLAYER_BG_URI, KEY_PLAYER_BG_NAME, KEY_PLAYER_BG_OPACITY,
            KEY_PLAYER_BG_BLUR_ENABLED, KEY_PLAYER_BG_BLUR_LEVEL
        )
        val PLAYER_STYLE_IDS = setOf("immersive", "native", "original")
        const val KEY_LYRIC_FONT = "lyric_font"
        const val LEGACY_KEY_LYRIC_ANIMATION = "lyric_animation"
        const val KEY_LYRIC_SIZE = "lyric_size"
        const val KEY_LYRICS_DUET = "lyrics_duet"
        const val KEY_LYRICS_BLUR = "lyrics_blur"
        const val KEY_LYRICS_AUTO_SCROLL = "lyrics_auto_scroll"
        const val KEY_LYRICS_VIEW = "lyrics_view"
        const val KEY_LYRICS_SPACING = "lyrics_spacing"
        val ACCENT_THEME_IDS = setOf("pulsar", "ocean", "sunset", "forest", "rose", "crimson", "gold")
        const val KEY_PLAY_HISTORY = "recently_played"
        const val KEY_PLAY_COUNTS = "play_counts"
        const val KEY_FAVORITES = "favorite_track_ids"
    }
}
