package com.pulsarrm.nativeplayer

import android.content.Context
import android.media.audiofx.Equalizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

data class NativeEqBand(
    val index: Int,
    val frequencyHz: Int,
    val levelDb: Float
) {
    val label: String
        get() = if (frequencyHz >= 1000) {
            val khz = frequencyHz / 1000f
            if (khz % 1f == 0f) tr("{0} kHz", khz.toInt()) else "%.1f kHz".format(khz)
        } else tr("{0} Hz", frequencyHz)
}

object NativeAudioEqualizer {
    private const val PREFS = "pulsar_audio"
    private const val KEY_ENABLED = "equalizer_enabled"
    private const val KEY_LEVELS = "equalizer_levels"

    private val frequencies = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

    private var effect: Equalizer? = null
    private var lastContext: Context? = null
    private var lastSessionId: Int = 0
    private var preferences: android.content.SharedPreferences? = null

    var available by mutableStateOf(false)
        private set
    var enabled by mutableStateOf(false)
        private set
    var bands by mutableStateOf<List<NativeEqBand>>(emptyList())
        private set
    var minDb by mutableStateOf(-12f)
        private set
    var maxDb by mutableStateOf(12f)
        private set
    var unavailableReason by mutableStateOf<String?>(null)
        private set

    /** true cuando Android no pudo crear su efecto y se usa el ecualizador integrado de Pulsar RM. */
    var softwareMode by mutableStateOf(false)
        private set
    /** Motivo técnico por el que no se pudo usar el efecto del sistema (para mostrarlo con claridad). */
    var systemNote by mutableStateOf<String?>(null)
        private set

    @Synchronized
    fun attach(context: Context, audioSessionId: Int) {
        lastContext = context.applicationContext
        lastSessionId = audioSessionId
        if (audioSessionId <= 0) {
            enableSoftwareFallback(context.applicationContext, tr("Android no proporcionó una sesión de audio válida."))
            return
        }

        runCatching {
            effect?.release()
            preferences = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

            val equalizer = Equalizer(0, audioSessionId)
            val range = equalizer.bandLevelRange
            minDb = range[0] / 100f
            maxDb = range[1] / 100f

            val saved = preferences?.getStringSet(KEY_LEVELS, emptySet()).orEmpty()
                .mapNotNull { entry ->
                    val parts = entry.split(":")
                    val index = parts.getOrNull(0)?.toIntOrNull()
                    val level = parts.getOrNull(1)?.toFloatOrNull()
                    if (index == null || level == null) null else index to level
                }.toMap()

            val actualBands = (0 until equalizer.numberOfBands.toInt()).map { index ->
                val centerHz = (equalizer.getCenterFreq(index.toShort()) / 1000).coerceAtLeast(1)
                val savedLevel = saved[index]
                if (savedLevel != null) {
                    val clamped = savedLevel.coerceIn(minDb, maxDb)
                    equalizer.setBandLevel(index.toShort(), (clamped * 100f).roundToInt().toShort())
                }
                NativeEqBand(
                    index = index,
                    frequencyHz = centerHz,
                    levelDb = equalizer.getBandLevel(index.toShort()) / 100f
                )
            }

            val shouldEnable = preferences?.getBoolean(KEY_ENABLED, false) ?: false
            equalizer.enabled = shouldEnable
            effect = equalizer
            bands = actualBands
            enabled = equalizer.enabled
            available = actualBands.isNotEmpty()
            unavailableReason = if (available) null else tr("El dispositivo no ofrece bandas de ecualización.")
            softwareMode = false
            systemNote = null
            // El efecto del sistema está activo: el procesador integrado no debe aplicar un segundo ecualizador.
            NativeAudioProcessing.updateEqualizer(false, FloatArray(NativeAudioProcessing.EQ_FREQUENCIES.size))
        }.onFailure { error ->
            effect?.let { runCatching { it.release() } }
            effect = null
            // Error típico «Cannot initialize effect engine … -3»: el dispositivo no puede crear el efecto del sistema.
            enableSoftwareFallback(
                context.applicationContext,
                error.message ?: tr("El ecualizador del sistema no está disponible en este dispositivo.")
            )
        }
    }

    /** Ecualizador integrado de 10 bandas: procesa el PCM en la propia app, sin depender del efecto del sistema. */
    private fun enableSoftwareFallback(context: Context, systemError: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        preferences = prefs
        val saved = prefs.getStringSet(KEY_LEVELS, emptySet()).orEmpty()
            .mapNotNull { entry ->
                val parts = entry.split(":")
                val index = parts.getOrNull(0)?.toIntOrNull()
                val level = parts.getOrNull(1)?.toFloatOrNull()
                if (index == null || level == null) null else index to level
            }.toMap()
        minDb = -12f
        maxDb = 12f
        bands = frequencies.mapIndexed { index, hz ->
            NativeEqBand(index, hz, (saved[index] ?: 0f).coerceIn(minDb, maxDb))
        }
        softwareMode = true
        available = true
        enabled = prefs.getBoolean(KEY_ENABLED, false)
        unavailableReason = null
        systemNote = systemError
        pushSoftwareState()
    }

    private fun pushSoftwareState() {
        if (!softwareMode) return
        NativeAudioProcessing.updateEqualizer(
            enabled,
            FloatArray(NativeAudioProcessing.EQ_FREQUENCIES.size) { bands.getOrNull(it)?.levelDb ?: 0f }
        )
    }


    /** Reintenta crear el efecto con la última sesión de audio cuando Android no lo ofreció al inicio. */
    @Synchronized
    fun retry() {
        val context = lastContext ?: return
        if (lastSessionId > 0) attach(context, lastSessionId)
    }

    @Synchronized
    fun retryIfUnavailable() {
        // Con el ecualizador integrado ya activo no se vuelve a crear el efecto del sistema durante la reproducción.
        if (!available && !softwareMode) retry()
    }

    @Synchronized
    fun setEffectEnabled(value: Boolean) {
        if (softwareMode) {
            enabled = value
            preferences?.edit()?.putBoolean(KEY_ENABLED, value)?.apply()
            pushSoftwareState()
            return
        }
        val current = effect ?: return
        runCatching {
            current.enabled = value
            enabled = current.enabled
            preferences?.edit()?.putBoolean(KEY_ENABLED, enabled)?.apply()
        }.onFailure {
            enabled = false
            available = false
            unavailableReason = it.message ?: tr("No se pudo activar el ecualizador.")
        }
    }

    @Synchronized
    fun setBandLevel(index: Int, valueDb: Float) {
        if (softwareMode) {
            if (index !in bands.indices) return
            val level = valueDb.coerceIn(minDb, maxDb)
            bands = bands.mapIndexed { bandIndex, band -> if (bandIndex == index) band.copy(levelDb = level) else band }
            persistLevels()
            pushSoftwareState()
            return
        }
        val current = effect ?: return
        if (index !in bands.indices) return

        runCatching {
            val level = valueDb.coerceIn(minDb, maxDb)
            current.setBandLevel(index.toShort(), (level * 100f).roundToInt().toShort())
            bands = bands.mapIndexed { bandIndex, band ->
                if (bandIndex == index) {
                    band.copy(levelDb = current.getBandLevel(index.toShort()) / 100f)
                } else band
            }
            persistLevels()
        }.onFailure {
            unavailableReason = it.message ?: tr("No se pudo modificar esta banda.")
        }
    }

    @Synchronized
    fun applyPreset(name: String) {
        val curve = presets[name] ?: return
        bands.forEach { band ->
            val nearest = frequencies.minByOrNull { target ->
                abs(ln(band.frequencyHz.toDouble() / target.toDouble()))
            } ?: return@forEach
            val value = curve[frequencies.indexOf(nearest)].coerceIn(minDb, maxDb)
            setBandLevel(band.index, value)
        }
    }

    @Synchronized
    fun reset() {
        // Reset bands without changing the user's enabled/disabled state.
        bands.forEach { setBandLevel(it.index, 0f) }
    }

    @Synchronized
    fun release() {
        runCatching { effect?.release() }
        effect = null
        softwareMode = false
        NativeAudioProcessing.updateEqualizer(false, FloatArray(NativeAudioProcessing.EQ_FREQUENCIES.size))
        available = false
        enabled = false
        bands = emptyList()
    }

    private fun persistLevels() {
        val values = bands.map { "${it.index}:${it.levelDb}" }.toSet()
        preferences?.edit()?.putStringSet(KEY_LEVELS, values)?.apply()
    }

    private val presets = mapOf(
        "Plano" to listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
        "Bajos" to listOf(5f, 4f, 3f, 1.5f, 0f, -1f, -1.5f, -1f, 0f, 0f),
        "Voces" to listOf(-2f, -1f, 0f, 1f, 3f, 4f, 3f, 1f, 0f, -1f),
        "Agudos" to listOf(-2f, -1.5f, -1f, 0f, 0f, 1f, 2f, 3.5f, 4f, 4f),
        "Pop" to listOf(2f, 3f, 1.5f, 0f, -1f, 0.5f, 2f, 2.5f, 2f, 1f),
        "Rock" to listOf(4f, 3f, 1f, -1f, -2f, 1f, 3f, 4f, 3f, 3f),
        "Clásica" to listOf(3f, 2f, 1f, 0f, -1f, -1f, 0f, 2f, 3f, 4f),
        "Electrónica" to listOf(4f, 3f, 1f, 0f, -1f, 1f, 0f, 2f, 3f, 4f),
        "Jazz" to listOf(3f, 2f, 0f, 1f, -1f, -1f, 0f, 1.5f, 2f, 3f)
    )

    val presetNames: List<String> = presets.keys.toList()
}
