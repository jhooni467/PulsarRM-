package com.pulsarrm.nativeplayer

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Shared, live audio options. Instances of the processor on both playback decks read the same
 * volatile values, so changes from Settings apply without rebuilding the player.
 */
object NativeAudioProcessing {
    @Volatile var limiterEnabled: Boolean = false
        private set
    @Volatile var monoEnabled: Boolean = false
        private set
    @Volatile var balance: Float = 0f
        private set

    /** Expansión estéreo: ensancha la imagen aumentando la parte «lateral» (L−R) de la señal, banda a banda. */
    @Volatile var expansionEnabled: Boolean = false
        private set
    @Volatile var expansionAmount: Float = 0.5f
        private set

    /**
     * Refuerzo real que está aplicando ahora la expansión a los lados (dB, por encima de 150 Hz), ya limitado por la
     * propia mezcla. Lo publica el procesador mientras suena la música y lo muestran los Ajustes.
     */
    @Volatile var expansionSideGainDb: Float = 0f
        internal set

    /**
     * Expansión Speaker: ensanchado y profundidad de toda la mezcla para los altavoces integrados del teléfono (ver
     * PhoneSpeakerProcessor). Es independiente de la expansión estéreo (perfil y activación propios), pero las dos solo tocan los
     * lados: el centro y la suma mono no cambian nunca.
     */
    @Volatile var speakerEnabled: Boolean = false
        private set
    @Volatile var speakerAmount: Float = DEFAULT_SPEAKER_AMOUNT
        private set
    /** AUTO: solo con el altavoz integrado; ALWAYS: manual (para teléfonos donde Android no permite detectarlo). */
    @Volatile var speakerMode: SpeakerMode = SpeakerMode.AUTO
        private set
    /** Salida que está sonando ahora (la publica AudioRouteMonitor; no es la lista de dispositivos disponibles). */
    @Volatile var speakerRoute: SpeakerRoute = SpeakerRoute.UNKNOWN
        internal set

    /** Si el procesador de los decks debe aplicar la Expansión Speaker en este momento. */
    val speakerActive: Boolean
        get() = speakerEnabled && when (speakerMode) {
            SpeakerMode.ALWAYS -> true
            SpeakerMode.AUTO -> speakerRoute == SpeakerRoute.BUILT_IN_SPEAKER
        }

    fun updateSpeaker(enabled: Boolean, amount: Float, mode: SpeakerMode) {
        speakerEnabled = enabled
        speakerAmount = amount.coerceIn(0f, 1f)
        speakerMode = mode
    }

    fun load(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        update(
            limiter = prefs.getBoolean(KEY_LIMITER, false),
            mono = prefs.getBoolean(KEY_MONO, false),
            balanceValue = prefs.getInt(KEY_BALANCE, 0) / 100f
        )
        updateExpansion(
            enabled = prefs.getBoolean(KEY_EXPANSION, false),
            amount = prefs.getInt(KEY_EXPANSION_AMOUNT, 50) / 100f
        )
        updateLateral(
            prefs.getInt(KEY_LATERAL_LEFT, (LateralGain.DEFAULT_DB * 10).toInt()) / 10f,
            prefs.getInt(KEY_LATERAL_RIGHT, (LateralGain.DEFAULT_DB * 10).toInt()) / 10f
        )
        updateSpeaker(
            enabled = prefs.getBoolean(KEY_SPEAKER, false),
            amount = prefs.getInt(KEY_SPEAKER_AMOUNT, (DEFAULT_SPEAKER_AMOUNT * 100).toInt()) / 100f,
            mode = SpeakerMode.fromKey(prefs.getString(KEY_SPEAKER_MODE, null))
        )
    }

    const val KEY_LATERAL_LEFT = "lateral_left_db10"
    const val KEY_LATERAL_RIGHT = "lateral_right_db10"
    const val KEY_LATERAL_LINKED = "lateral_linked"

    @Volatile var lateralLeftDb: Float = LateralGain.DEFAULT_DB
        private set
    @Volatile var lateralRightDb: Float = LateralGain.DEFAULT_DB
        private set

    fun updateLateral(leftDb: Float, rightDb: Float) {
        lateralLeftDb = leftDb.coerceIn(0f, LateralGain.MAX_DB)
        lateralRightDb = rightDb.coerceIn(0f, LateralGain.MAX_DB)
    }

    /** Volumen de la música en «Modo juego» (1 = sin cambios). */
    @Volatile var gameGain: Float = 1f

    fun updateExpansion(enabled: Boolean, amount: Float) {
        expansionEnabled = enabled
        expansionAmount = amount.coerceIn(0f, 1f)
    }

    /** Frecuencias centrales (Hz) del ecualizador integrado de 10 bandas. */
    val EQ_FREQUENCIES = intArrayOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

    @Volatile var eqEnabled: Boolean = false
        private set
    @Volatile var eqGains: FloatArray = FloatArray(EQ_FREQUENCIES.size)
        private set
    @Volatile var eqVersion: Int = 0
        private set

    /** Ganancias en dB por banda. Solo procesa audio cuando el ecualizador del sistema no está disponible. */
    fun updateEqualizer(enabled: Boolean, gainsDb: FloatArray) {
        eqGains = gainsDb.copyOf()
        eqEnabled = enabled
        eqVersion += 1
    }

    fun update(limiter: Boolean, mono: Boolean, balanceValue: Float) {
        limiterEnabled = limiter
        monoEnabled = mono
        balance = balanceValue.coerceIn(-1f, 1f)
    }

    private const val PREFS = "pulsar_prefs"
    private const val KEY_LIMITER = "audio_limiter"
    private const val KEY_MONO = "audio_mono"
    private const val KEY_BALANCE = "audio_balance"
    const val KEY_EXPANSION = "audio_stereo_expansion"
    const val KEY_EXPANSION_AMOUNT = "audio_stereo_expansion_amount"
    const val KEY_SPEAKER = "audio_speaker_expansion"
    const val KEY_SPEAKER_AMOUNT = "audio_speaker_expansion_amount"
    const val KEY_SPEAKER_MODE = "audio_speaker_expansion_mode"
    const val DEFAULT_SPEAKER_AMOUNT = 0.6f
}

enum class SpeakerMode(val key: String) {
    AUTO("auto"),
    ALWAYS("always");

    companion object {
        fun fromKey(key: String?): SpeakerMode = entries.firstOrNull { it.key == key } ?: AUTO
    }
}

/** Salida de audio que está reproduciendo la música. */
enum class SpeakerRoute { UNKNOWN, BUILT_IN_SPEAKER, EXTERNAL }

/**
 * Real PCM processing for local music: mono downmix, stereo balance and a soft peak limiter.
 * The processor deliberately remains active for supported PCM formats so its live settings can
 * change while a track is already playing. Encoded passthrough is left to Media3 untouched.
 */
@UnstableApi
class NativeAudioProcessor : BaseAudioProcessor() {
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> inputAudioFormat
            else -> AudioProcessor.AudioFormat.NOT_SET
        }
    }

    // Ancho actual (1 = sin cambios). Se acerca poco a poco al objetivo para que activar o mover la opción no haga «clic».
    private var currentWidth = 1f

    // --- Expansión estéreo (Mid/Side multibanda adaptativo; ver StereoExpander) y Expansión Speaker (ver PhoneSpeakerProcessor) ---
    // Hay una instancia del procesador por deck y cada una tiene sus propios expansor y procesador de altavoz, con el mismo
    // código y los mismos ajustes compartidos, así que ambos decks se procesan igual. Los dos efectos solo cambian los lados (S) y
    // nunca el centro (M): comparten una única descomposición M/S y una única reconstrucción. Si están los dos activos, el
    // de altavoz trabaja sobre el lado ya ensanchado por el estéreo.
    private val expander = StereoExpander()
    private var expIdle = true
    private val speaker = PhoneSpeakerProcessor()
    private var speakerIdle = true

    // Escala común (0..1) que se aplica a lo AÑADIDO por los dos efectos cuando no cabe bajo el techo digital.
    private var addedScale = 1f

    private fun readSample(input: ByteBuffer, pcm16: Boolean): Float =
        if (pcm16) input.getShort().toFloat() / 32768f else input.getFloat()

    private fun writeSample(output: ByteBuffer, pcm16: Boolean, value: Float) {
        if (pcm16) output.putShort((value * 32767f).toInt().coerceIn(-32768, 32767).toShort())
        else output.putFloat(value)
    }

    /** Escala (0..1) máxima de [added] que cabe sin que [base] + escala • [added] pase de max(|base|, techo). */
    private fun headroomScale(base: Float, added: Float): Float {
        if (added == 0f) return 1f
        val allowed = max(abs(base), EFFECT_CEILING)
        if (abs(base + added) <= allowed) return 1f
        val target = if (added > 0f) allowed else -allowed
        return ((target - base) / added).coerceIn(0f, 1f)
    }

    /**
     * Mezclador de los efectos: suma lo añadido a cada canal reduciendo SOLO lo añadido (nunca la señal original) lo justo
     * para no pasar de 0,98 (o del pico que ya tuviera la muestra original). La misma escala en ambos canales mantiene la
     * imagen. Ataque instantáneo y recuperación de ~8 ms para no modular lo añadido de forma audible.
     */
    private val lateral = LateralGain()

    private fun nextAddedScale(left: Float, right: Float, addLeft: Float, addRight: Float): Float {
        var wanted = min(headroomScale(left, addLeft), headroomScale(right, addRight))
        if (!wanted.isFinite()) wanted = 0f
        addedScale = if (wanted < addedScale) wanted else addedScale + (wanted - addedScale) * ADDED_SCALE_RELEASE
        return addedScale
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val encoding = inputAudioFormat.encoding
        val pcm16 = encoding == C.ENCODING_PCM_16BIT
        val channels = inputAudioFormat.channelCount
        val frameBytes = inputAudioFormat.bytesPerFrame
        val remaining = inputBuffer.remaining()
        if (remaining <= 0 || frameBytes <= 0 || channels <= 0) return

        val frameCount = remaining / frameBytes
        val byteCount = frameCount * frameBytes
        val output = replaceOutputBuffer(byteCount).order(ByteOrder.nativeOrder())
        val input = inputBuffer.duplicate().order(ByteOrder.nativeOrder())

        // Read the live preferences once per PCM buffer, not once per sample.
        val equalize = prepareEqualizer()
        val mono = NativeAudioProcessing.monoEnabled
        val limiter = NativeAudioProcessing.limiterEnabled
        val pan = NativeAudioProcessing.balance
        val game = NativeAudioProcessing.gameGain
        val leftGain = (if (pan > 0f) 1f - pan else 1f) * game
        val rightGain = (if (pan < 0f) 1f + pan else 1f) * game
        // Mono manda sobre la expansión; y esta solo tiene sentido en audio de dos canales.
        val targetWidth = if (NativeAudioProcessing.expansionEnabled && !mono && channels == 2) {
            1f + NativeAudioProcessing.expansionAmount * MAX_EXTRA_WIDTH
        } else 1f
        val widen = targetWidth != 1f || currentWidth != 1f
        if (widen && channels == 2) {
            expander.configure(inputAudioFormat.sampleRate)
            // Al activar el efecto se parte de un estado limpio (los promedios se calientan en ~0,3 s: entrada suave).
            if (expIdle) { expander.reset(); expIdle = false }
        } else {
            expIdle = true
        }

        // Expansión Speaker: necesita dos canales (actúa sobre el lado) y, como la expansión estéreo, cede ante «Audio mono».
        val speakerWanted = NativeAudioProcessing.speakerActive && !mono && channels == 2
        val speakerAmount = NativeAudioProcessing.speakerAmount.toDouble()
        val speakerRunning = channels == 2 && !mono && speaker.isBusy(speakerWanted)
        if (speakerRunning) {
            speaker.configure(inputAudioFormat.sampleRate)
            if (speakerIdle) {
                // Al activar se parte de un estado limpio y con la intensidad ya puesta (sin esperar a que «llegue»).
                speaker.reset()
                speaker.snapAmount(speakerAmount)
                speakerIdle = false
            }
        } else {
            speakerIdle = true
        }
        var widenedFrames = 0

        repeat(frameCount) {
            if (mono && channels > 1) {
                var sum = 0f
                repeat(channels) { sum += readSample(input, pcm16) }
                var merged = if (sum.isFinite()) sum / channels else 0f
                if (equalize) merged = applyEqualizer(merged, 0)
                // Mono must keep every output channel identical. The stored stereo balance
                // is retained and resumes when mono is disabled, but cannot split a mono signal.
                val sample = applyLimiter(merged, limiter)
                for (channel in 0 until channels) writeSample(output, pcm16, sample)
            } else if (channels == 2 && (widen || speakerRunning)) {
                var left = readSample(input, pcm16)
                var right = readSample(input, pcm16)
                if (!left.isFinite()) left = 0f
                if (!right.isFinite()) right = 0f
                if (equalize) {
                    left = applyEqualizer(left, 0)
                    right = applyEqualizer(right, 1)
                }
                // Una única descomposición M/S para los dos efectos.
                val mid = (left + right) * 0.5f
                val side = (left - right) * 0.5f
                var addSide = 0f
                if (widen) {
                    currentWidth += (targetWidth - currentWidth) * WIDTH_SMOOTHING
                    if (abs(targetWidth - currentWidth) < 0.0005f) currentWidth = targetWidth
                    // Expansión Mid/Side adaptativa. El centro (M) NO se toca nunca: ni se atenúa ni se filtra, así que la voz
                    // principal, el bajo y el bombo conservan su nivel y, al sumar L+R (altavoz mono, Bluetooth que
                    // convierte a mono), el resultado es exactamente el mismo que sin efecto. Solo cambia el lado (S).
                    addSide = expander.processSide(mid.toDouble(), side.toDouble(), currentWidth.toDouble()).toFloat() - side
                    if (!addSide.isFinite()) { addSide = 0f; expander.reset() }
                    widenedFrames++
                }
                if (speakerRunning) {
                    // Expansión Speaker: anchura y profundidad de toda la mezcla, solo en el lado (el centro no se toca).
                    val sideIn = side + addSide
                    // Con la Expansión estéreo (y su ganancia lateral) activa, Speaker aporta la mitad para no acumular.
                    val share = if (widen) speakerAmount * 0.4 else speakerAmount
                    val extra = speaker.processSide(mid.toDouble(), sideIn.toDouble(), share, speakerWanted).toFloat() - sideIn
                    if (extra.isFinite()) addSide += extra else speaker.reset()
                }
                var outLeft: Float
                var outRight: Float
                if (widen) {
                    // Ganancia lateral por canal; el margen se toma con una ganancia común a L y R, sin anular el refuerzo.
                    lateral.configure(inputAudioFormat.sampleRate)
                    lateral.process((side + addSide).toDouble(), NativeAudioProcessing.lateralLeftDb, NativeAudioProcessing.lateralRightDb)
                    outLeft = mid + lateral.left.toFloat()
                    outRight = mid - lateral.right.toFloat()
                    val room = lateral.headroom(left, right, outLeft, outRight, EFFECT_CEILING)
                    outLeft *= room
                    outRight *= room
                } else {
                    // Lo añadido (Speaker) se reduce si no cabe; la señal original nunca se modifica.
                    val scale = nextAddedScale(left, right, addSide, -addSide)
                    outLeft = left + addSide * scale
                    outRight = right - addSide * scale
                }
                writeSample(output, pcm16, applyLimiter(outLeft * leftGain, limiter))
                writeSample(output, pcm16, applyLimiter(outRight * rightGain, limiter))
            } else {
                for (channel in 0 until channels) {
                    var sample = readSample(input, pcm16)
                    if (equalize) sample = applyEqualizer(sample, channel)
                    if (channel == 0) sample *= leftGain
                    else if (channel == 1) sample *= rightGain
                    sample = applyLimiter(sample, limiter)
                    writeSample(output, pcm16, sample)
                }
            }
        }

        if (widenedFrames > 0) {
            expander.takeReadoutDb()?.let { NativeAudioProcessing.expansionSideGainDb = it }
        }
        inputBuffer.position(inputBuffer.position() + byteCount)
        output.flip()
    }

    override fun onFlush() {
        // Tras un salto de posición o un cambio de pista no se arrastra el ancho anterior ni el estado de los filtros.
        currentWidth = 1f
        expander.reset()
        expander.invalidate()
        expIdle = true
        // El procesador de altavoz conserva su activación (el efecto no «parpadea» al saltar de posición) y solo olvida
        // los filtros, los retardos y las ganancias adaptativas.
        speaker.reset()
        speaker.invalidate()
        speakerIdle = true
        addedScale = 1f
    }

    // --- Ecualizador integrado: 10 filtros peaking (RBJ) en cascada, un estado por canal ---
    private var eqSeenVersion = -1
    private var eqSampleRate = 0
    private var eqChannels = 0
    private val eqCoefficients = FloatArray(EQ_BANDS * 5) // b0, b1, b2, a1, a2 por banda
    private val eqBandOn = BooleanArray(EQ_BANDS)
    private var eqState = Array(0) { FloatArray(0) }

    private fun prepareEqualizer(): Boolean {
        if (!NativeAudioProcessing.eqEnabled) return false
        val format = inputAudioFormat
        val version = NativeAudioProcessing.eqVersion
        if (version != eqSeenVersion || format.sampleRate != eqSampleRate || format.channelCount != eqChannels) {
            if (format.sampleRate != eqSampleRate || format.channelCount != eqChannels) {
                eqState = Array(format.channelCount) { FloatArray(EQ_BANDS * 2) }
            }
            eqSampleRate = format.sampleRate
            eqChannels = format.channelCount
            eqSeenVersion = version
            computeEqualizerCoefficients(format.sampleRate.toFloat())
        }
        return eqBandOn.any { it }
    }

    private fun computeEqualizerCoefficients(sampleRate: Float) {
        val gains = NativeAudioProcessing.eqGains
        for (band in 0 until EQ_BANDS) {
            val gainDb = gains.getOrElse(band) { 0f }
            val frequency = NativeAudioProcessing.EQ_FREQUENCIES[band].toFloat()
            // Sin ganancia, o una banda por encima del rango útil de este audio: el filtro no se aplica.
            if (abs(gainDb) < 0.05f || frequency >= sampleRate * 0.45f) {
                eqBandOn[band] = false
                continue
            }
            val a = Math.pow(10.0, gainDb / 40.0)
            val w0 = 2.0 * Math.PI * frequency / sampleRate
            val alpha = Math.sin(w0) / (2.0 * EQ_Q)
            val cosW0 = Math.cos(w0)
            val a0 = 1.0 + alpha / a
            val c = band * 5
            eqCoefficients[c] = ((1.0 + alpha * a) / a0).toFloat()
            eqCoefficients[c + 1] = ((-2.0 * cosW0) / a0).toFloat()
            eqCoefficients[c + 2] = ((1.0 - alpha * a) / a0).toFloat()
            eqCoefficients[c + 3] = ((-2.0 * cosW0) / a0).toFloat()
            eqCoefficients[c + 4] = ((1.0 - alpha / a) / a0).toFloat()
            eqBandOn[band] = true
        }
    }

    private fun applyEqualizer(input: Float, channel: Int): Float {
        if (eqState.isEmpty()) return input
        val state = eqState[channel.coerceAtMost(eqState.size - 1)]
        var value = input
        for (band in 0 until EQ_BANDS) {
            if (!eqBandOn[band]) continue
            val c = band * 5
            val s = band * 2
            val out = eqCoefficients[c] * value + state[s]
            state[s] = eqCoefficients[c + 1] * value - eqCoefficients[c + 3] * out + state[s + 1]
            state[s + 1] = eqCoefficients[c + 2] * value - eqCoefficients[c + 4] * out
            value = out
        }
        return value
    }

    private fun applyLimiter(sample: Float, enabled: Boolean): Float {
        if (!sample.isFinite()) return 0f
        if (!enabled) return sample
        val magnitude = abs(sample)
        if (magnitude <= LIMITER_THRESHOLD) return sample
        val over = ((magnitude - LIMITER_THRESHOLD) / (1f - LIMITER_THRESHOLD)).coerceIn(0f, 1f)
        val softened = LIMITER_THRESHOLD + (1f - LIMITER_THRESHOLD) * tanh(over)
        return sign(sample) * softened
    }

    private companion object {
        const val LIMITER_THRESHOLD = 0.8912509f // -1 dBFS
        const val EQ_BANDS = 10
        const val MAX_EXTRA_WIDTH = StereoExpander.MAX_EXTRA_WIDTH.toFloat() // al 100 %, los lados (150 Hz–16 kHz) pueden llegar a ×4,4 antes de los límites
        const val WIDTH_SMOOTHING = 0.0008f
        const val EFFECT_CEILING = 0.98f // techo para lo que añaden los efectos (−0,18 dBFS)
        const val ADDED_SCALE_RELEASE = 0.0026f // ≈ 8 ms a 48 kHz
        const val EQ_Q = 1.414 // ancho de una octava, adecuado para bandas separadas por octavas
    }
}

@UnstableApi
class PulsarRenderersFactory(context: Context, private val analyzeBeat: Boolean = false) : DefaultRenderersFactory(context) {
    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean
    ): AudioSink {
        val sink = DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioProcessors(arrayOf(NativeAudioProcessor()))
            .build()
        return if (analyzeBeat) BeatSink(sink) else sink
    }
}
