package com.pulsarrm.nativeplayer

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

private const val TINY = 1e-24

/** Filtro de segundo orden (RBJ, forma II transpuesta, Double: hay polos cerca del círculo unidad a 45–150 Hz). */
private class Biquad {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var z1 = 0.0
    private var z2 = 0.0

    fun process(x: Double): Double {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }

    fun clear() {
        z1 = 0.0
        z2 = 0.0
    }

    /** Evita números subnormales (lentos en algunos ARM) cuando la señal se queda en silencio digital. */
    fun flushTiny() {
        if (abs(z1) < TINY) z1 = 0.0
        if (abs(z2) < TINY) z2 = 0.0
    }

    fun lowPass(fc: Double, q: Double, sr: Double) {
        val w = 2.0 * PI * fc / sr
        val alpha = sin(w) / (2.0 * q)
        val c = cos(w)
        val a0 = 1.0 + alpha
        b0 = (1.0 - c) / 2.0 / a0
        b1 = (1.0 - c) / a0
        b2 = b0
        a1 = -2.0 * c / a0
        a2 = (1.0 - alpha) / a0
    }

    fun highPass(fc: Double, q: Double, sr: Double) {
        val w = 2.0 * PI * fc / sr
        val alpha = sin(w) / (2.0 * q)
        val c = cos(w)
        val a0 = 1.0 + alpha
        b0 = (1.0 + c) / 2.0 / a0
        b1 = -(1.0 + c) / a0
        b2 = b0
        a1 = -2.0 * c / a0
        a2 = (1.0 - alpha) / a0
    }

    /** Paso banda con ganancia de pico 0 dB (sirve para medir y para sumar un refuerzo/recorte de esa banda). */
    fun bandPass(fc: Double, q: Double, sr: Double) {
        val w = 2.0 * PI * fc / sr
        val alpha = sin(w) / (2.0 * q)
        val c = cos(w)
        val a0 = 1.0 + alpha
        b0 = alpha / a0
        b1 = 0.0
        b2 = -alpha / a0
        a1 = -2.0 * c / a0
        a2 = (1.0 - alpha) / a0
    }
}

/**
 * Expansión Speaker: tratamiento psicoacústico pensado para el altavoz pequeño y mono de un teléfono.
 *
 * Trabaja SOLO sobre el centro de la mezcla M = (L+R)/2 y aplica el mismo resultado a los dos canales; el lado (L−R)
 * no se toca. Es decir, no depende de información estéreo que desaparezca al sumar los canales: lo que se oye por un
 * único altavoz es exactamente lo que se procesa. Con el efecto desactivado (o con intensidad 0) la salida es idéntica
 * a la entrada.
 *
 * Etapas (todas se escalan con la intensidad y se adaptan a la canción; ninguna identifica voces ni separa fuentes):
 *
 * 1. **Graves para altavoz pequeño.** Por debajo de ~90 Hz un teléfono no emite nada útil y solo gasta margen: se
 *    atenúa suavemente (hasta −3 dB en continua). A cambio se generan armónicos de 45–120 Hz (2.º y 3.er armónico,
 *    «bajo virtual»: el cerebro reconstruye la fundamental que falta), filtrados a 120–420 Hz. No se elimina el bajo:
 *    la fundamental sigue en la señal y los armónicos se suman a ella.
 * 2. **Equilibrio tonal adaptativo y lento (0,7 s).** Compara la energía de presencia (1,5–3,5 kHz) con la del cuerpo
 *    (250–500 Hz). Si la presencia queda muy por debajo (voces tapadas por el cuerpo de la mezcla), la sube hasta
 *    +3,5 dB; si los agudos de 5–9 kHz ya pesan demasiado respecto a la presencia (sonido chillón), los baja hasta
 *    −2,6 dB y no sube la presencia. En una mezcla ya equilibrada no hace casi nada.
 * 3. **Cola y ambiente (sustain).** En 700 Hz–7 kHz compara una envolvente rápida con otra lenta; cuando la rápida
 *    cae por debajo de la lenta (la nota o el golpe se está apagando) refuerza esa cola hasta ~+5 dB. Realza la
 *    reverberación y el detalle que ya están grabados; no añade eco, retardos ni reverberación artificial.
 * 4. **Dinámica suave.** Compresión muy ligera (umbral −20 dBFS, razón 1:1 a 1:1,4, rodilla de 10 dB, ataque 12 ms,
 *    relajación 300 ms) para que los pasajes bajos no se pierdan en un altavoz pequeño.
 * 5. **Igualación de sonoridad.** Una ganancia lenta (0,8 s, ±3 dB) deja la energía por encima de 150 Hz (lo que el
 *    altavoz realmente reproduce) en la de la entrada +0,3 dB·intensidad: activar el efecto no baja el volumen, y
 *    tampoco lo sube a base de ganancia.
 *
 * La protección contra recortes la hace el mezclador de [NativeAudioProcessor], que reduce solo lo AÑADIDO por este
 * procesador (y por el expansor estéreo) cuando no cabe, sin tocar nunca la señal original.
 *
 * Latencia: cero muestras (no hay anticipación). Coste: ~14 filtros de segundo orden por muestra.
 * Limitación: no es sonido 3D ni separación de fuentes; con un solo altavoz mono la sensación de «espacio» es una
 * ilusión psicoacústica moderada, y su efecto depende del teléfono y de la canción.
 */
internal class PhoneSpeakerProcessor {
    private var sampleRate = 0
    private var highBandsOk = false

    private val lp90 = Biquad()
    private val lp120 = Biquad()
    private val hp45 = Biquad()
    private val hpHarm = Biquad()
    private val lpHarm = Biquad()
    private val bpBody = Biquad()
    private val bpPresence = Biquad()
    private val bpHarsh = Biquad()
    private val hpSustain = Biquad()
    private val lpSustain = Biquad()
    private val hpMeterIn = Biquad()
    private val hpMeterOut = Biquad()

    private var bassEnv = 0.0
    private var eBody = 0.0
    private var ePresence = 0.0
    private var eHarsh = 0.0
    private var eIn = 0.0
    private var eOut = 0.0
    private var level = 0.0
    private var envFast = 0.0
    private var envSlow = 0.0

    private var presenceDb = 0.0
    private var presenceTargetDb = 0.0
    private var harshDb = 0.0
    private var harshTargetDb = 0.0
    private var sustainGain = 1.0
    private var sustainTarget = 1.0
    private var dynGain = 1.0
    private var dynTarget = 1.0
    private var makeup = 1.0
    private var makeupTarget = 1.0

    private var amount = 0.0     // intensidad suavizada (0..1)
    private var wet = 0.0        // activación suavizada (0..1): mezcla entre señal original y procesada
    private var controlCounter = 0

    private var kIntensity = 0.0
    private var kStat = 0.0
    private var kLevel = 0.0
    private var kFastUp = 0.0
    private var kFastDown = 0.0
    private var kSlowUp = 0.0
    private var kSlowDown = 0.0
    private var kDynAttack = 0.0
    private var kDynRelease = 0.0
    private var kControl = 0.0
    private var kMakeup = 0.0
    private var kActivation = 0.0
    private var kBassUp = 0.0
    private var kBassDown = 0.0

    /** Prepara los filtros para una frecuencia de muestreo; no hace nada si no ha cambiado. */
    fun configure(rate: Int) {
        if (rate == sampleRate) return
        sampleRate = rate
        val sr = rate.toDouble()
        highBandsOk = sr >= MIN_RATE_FOR_HIGH_BANDS
        lp90.lowPass(90.0, BUTTERWORTH_Q, sr)
        lp120.lowPass(120.0, BUTTERWORTH_Q, sr)
        hp45.highPass(45.0, BUTTERWORTH_Q, sr)
        hpHarm.highPass(120.0, BUTTERWORTH_Q, sr)
        lpHarm.lowPass(420.0, BUTTERWORTH_Q, sr)
        bpBody.bandPass(354.0, 1.4, sr)
        bpPresence.bandPass(2300.0, 1.1, sr)
        if (highBandsOk) {
            bpHarsh.bandPass(6700.0, 1.7, sr)
            lpSustain.lowPass(7000.0, BUTTERWORTH_Q, sr)
        }
        hpSustain.highPass(700.0, BUTTERWORTH_Q, sr)
        hpMeterIn.highPass(150.0, BUTTERWORTH_Q, sr)
        hpMeterOut.highPass(150.0, BUTTERWORTH_Q, sr)
        kIntensity = coefficient(0.4, sr)
        kStat = coefficient(0.7, sr)
        kLevel = coefficient(0.06, sr)
        kFastUp = coefficient(0.0015, sr)
        kFastDown = coefficient(0.025, sr)
        kSlowUp = coefficient(0.02, sr)
        kSlowDown = coefficient(0.15, sr)
        kDynAttack = coefficient(0.012, sr)
        kDynRelease = coefficient(0.30, sr)
        kControl = coefficient(0.005, sr)
        kMakeup = coefficient(0.8, sr)
        kActivation = coefficient(0.05, sr)
        kBassUp = coefficient(0.005, sr)
        kBassDown = coefficient(0.05, sr)
        reset()
    }

    /** Olvida la frecuencia configurada (tras un flush); la siguiente llamada a [configure] reconstruye todo. */
    fun invalidate() {
        sampleRate = 0
    }

    /**
     * Estado de análisis limpio (tras un salto de posición, un cambio de pista o al activar el efecto). La activación
     * [wet] NO se reinicia: así un salto de posición no hace que el efecto «parpadee». Las ganancias adaptativas
     * arrancan neutras y convergen en menos de un segundo.
     */
    fun reset() {
        lp90.clear(); lp120.clear(); hp45.clear(); hpHarm.clear(); lpHarm.clear()
        bpBody.clear(); bpPresence.clear(); bpHarsh.clear(); hpSustain.clear(); lpSustain.clear()
        hpMeterIn.clear(); hpMeterOut.clear()
        bassEnv = 0.0; eBody = 0.0; ePresence = 0.0; eHarsh = 0.0; eIn = 0.0; eOut = 0.0
        level = 0.0; envFast = 0.0; envSlow = 0.0
        presenceDb = 0.0; presenceTargetDb = 0.0; harshDb = 0.0; harshTargetDb = 0.0
        sustainGain = 1.0; sustainTarget = 1.0; dynGain = 1.0; dynTarget = 1.0
        makeup = 1.0; makeupTarget = 1.0
        controlCounter = 0
    }

    /** true mientras haya que seguir procesando: efecto activo o todavía desvaneciéndose. */
    fun isBusy(active: Boolean): Boolean = active || wet > WET_IDLE

    /** Pone la intensidad directamente (al arrancar con el efecto ya activo no hay que esperar a que «llegue»). */
    fun snapAmount(value: Double) {
        amount = value.coerceIn(0.0, 1.0)
    }

    /**
     * Procesa el centro [mid] de una muestra. [intensity] va de 0 a 1; [active] indica si el efecto debe estar activo
     * (si no, se desvanece en ~150 ms). Devuelve el centro procesado; el llamador suma la diferencia a ambos canales.
     */
    fun process(mid: Double, intensity: Double, active: Boolean): Double {
        amount += kIntensity * (intensity - amount)
        wet += kActivation * ((if (active) 1.0 else 0.0) - wet)
        if (!active && wet < WET_IDLE) {
            wet = 0.0
            return mid
        }
        val a = amount
        val m = mid

        // 1) Graves: recorte de subgraves y armónicos del bajo
        val sub = lp90.process(m)
        val bass = hp45.process(lp120.process(m))
        val absBass = abs(bass)
        bassEnv += (if (absBass > bassEnv) kBassUp else kBassDown) * (absBass - bassEnv)
        var norm = bass / (bassEnv + 2e-4)
        if (norm > 4.0) norm = 4.0 else if (norm < -4.0) norm = -4.0
        val harmonics = (0.6 * tanh(2.2 * norm) + 0.4 * (abs(norm) - 0.64)) * bassEnv
        val harmonicBand = lpHarm.process(hpHarm.process(harmonics))
        val subCut = 1.0 - dbToLinear(-3.0 * a)
        val d1 = -subCut * sub + 1.6 * a * harmonicBand

        // 2) Equilibrio tonal adaptativo
        val body = bpBody.process(m)
        val presence = bpPresence.process(m)
        eBody += kStat * (body * body - eBody)
        ePresence += kStat * (presence * presence - ePresence)
        var d2 = (dbToLinear(presenceDb) - 1.0) * presence
        if (highBandsOk) {
            val harsh = bpHarsh.process(m)
            eHarsh += kStat * (harsh * harsh - eHarsh)
            d2 += (dbToLinear(-harshDb) - 1.0) * harsh
        }

        // 3) Cola y ambiente
        var d3 = 0.0
        if (highBandsOk) {
            val band = lpSustain.process(hpSustain.process(m))
            val absBand = abs(band)
            envFast += (if (absBand > envFast) kFastUp else kFastDown) * (absBand - envFast)
            envSlow += (if (absBand > envSlow) kSlowUp else kSlowDown) * (absBand - envSlow)
            sustainGain += kControl * (sustainTarget - sustainGain)
            d3 = (sustainGain - 1.0) * band
        }

        val sum = m + d1 + d2 + d3

        // 4) Dinámica suave
        level += kLevel * (sum * sum - level)
        dynGain += (if (dynTarget < dynGain) kDynAttack else kDynRelease) * (dynTarget - dynGain)
        val compressed = sum * dynGain

        // 5) Igualación de sonoridad por encima de 150 Hz
        val heardIn = hpMeterIn.process(m)
        val heardOut = hpMeterOut.process(compressed)
        eIn += kStat * 0.5 * (heardIn * heardIn - eIn)
        eOut += kStat * 0.5 * (heardOut * heardOut - eOut)
        makeup += kMakeup * (makeupTarget - makeup)
        val processed = compressed * makeup

        if (++controlCounter >= CONTROL_PERIOD) {
            controlCounter = 0
            updateTargets(a)
        }
        return m + wet * (processed - m)
    }

    private fun updateTargets(a: Double) {
        val audible = if (eBody > 1e-8) 1.0 else 0.0
        val presenceRatioDb = 10.0 * log10((ePresence + 1e-12) / (eBody + 1e-12))
        val harshRatioDb = 10.0 * log10((eHarsh + 1e-12) / (ePresence + 1e-12))
        val harsh = ((harshRatioDb + 2.0) / 5.0).coerceIn(0.0, 1.0) * audible * (if (highBandsOk) 1.0 else 0.0)
        val need = ((-5.0 - presenceRatioDb) / 5.0).coerceIn(0.0, 1.0) * audible
        presenceTargetDb = 3.5 * a * need * (1.0 - harsh)
        harshTargetDb = 2.6 * a * harsh
        presenceDb += 0.25 * (presenceTargetDb - presenceDb)
        harshDb += 0.25 * (harshTargetDb - harshDb)

        val tail = (envSlow - envFast) / (envSlow + 1e-6)
        val enough = if (envSlow > 3e-4) 1.0 else 0.0
        sustainTarget = 1.0 + 0.9 * a * (2.2 * tail).coerceIn(0.0, 1.0) * enough

        val levelDb = 10.0 * log10(level + 1e-12)
        val ratio = 1.0 + 0.4 * a
        val over = levelDb - COMPRESSOR_THRESHOLD_DB
        val reduction = when {
            over < -COMPRESSOR_KNEE_DB / 2.0 -> 0.0
            over > COMPRESSOR_KNEE_DB / 2.0 -> over * (1.0 - 1.0 / ratio)
            else -> {
                val x = over + COMPRESSOR_KNEE_DB / 2.0
                x * x / (2.0 * COMPRESSOR_KNEE_DB) * (1.0 - 1.0 / ratio)
            }
        }
        dynTarget = dbToLinear(-reduction)

        makeupTarget = if (eIn > 1e-9 && eOut > 1e-12) {
            (sqrt(eIn / eOut) * dbToLinear(0.3 * a)).coerceIn(dbToLinear(-3.0), dbToLinear(3.0))
        } else 1.0
        flushTinyValues()
    }

    private fun flushTinyValues() {
        lp90.flushTiny(); lp120.flushTiny(); hp45.flushTiny(); hpHarm.flushTiny(); lpHarm.flushTiny()
        bpBody.flushTiny(); bpPresence.flushTiny(); bpHarsh.flushTiny(); hpSustain.flushTiny(); lpSustain.flushTiny()
        hpMeterIn.flushTiny(); hpMeterOut.flushTiny()
        if (bassEnv < TINY) bassEnv = 0.0
        if (eBody < TINY) eBody = 0.0
        if (ePresence < TINY) ePresence = 0.0
        if (eHarsh < TINY) eHarsh = 0.0
        if (eIn < TINY) eIn = 0.0
        if (eOut < TINY) eOut = 0.0
        if (level < TINY) level = 0.0
        if (envFast < TINY) envFast = 0.0
        if (envSlow < TINY) envSlow = 0.0
    }

    private fun coefficient(tauSeconds: Double, sr: Double): Double = 1.0 - exp(-1.0 / (tauSeconds * sr))

    private fun dbToLinear(db: Double): Double = 10.0.pow(db / 20.0)

    companion object {
        private const val CONTROL_PERIOD = 32
        private const val BUTTERWORTH_Q = 0.7071
        private const val MIN_RATE_FOR_HIGH_BANDS = 32000.0
        private const val WET_IDLE = 1e-4
        private const val COMPRESSOR_THRESHOLD_DB = -20.0
        private const val COMPRESSOR_KNEE_DB = 10.0
    }
}
