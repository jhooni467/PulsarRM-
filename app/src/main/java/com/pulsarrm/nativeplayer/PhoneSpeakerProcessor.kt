package com.pulsarrm.nativeplayer

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.roundToInt

/**
 * Expansión Speaker: «altavoces virtuales» algo separados, cercanos y cómodos, para los altavoces del teléfono.
 *
 * Los dos altavoces de un teléfono están muy juntos y cada oído oye casi lo mismo de ambos, así que la imagen se cierra.
 * Se compensa esa mezcla con una cancelación de diafonía suave: una copia del lado S = (L−R)/2, retrasada unos 90 µs,
 * atenuada y filtrada entre 250 Hz y 4,5 kHz, se realimenta sobre sí misma. A eso se suma un refuerzo moderado del lado
 * entre 300 Hz y 3,5 kHz y un recorte suave por encima de 5,5 kHz.
 *
 * A propósito: el centro M no se toca (la voz conserva nivel y claridad y la suma mono es idéntica), no se realzan los
 * agudos (evita el sonido afilado que cansa), no hay reverberación ni filtros de paso total (no aleja el sonido) y no hay
 * ganancia general ni compresión. Coste: un retardo y cinco filtros de primer orden por muestra.
 */
internal class PhoneSpeakerProcessor {
    private var sampleRate = 0
    private var delay = DoubleArray(4)
    private var position = 0

    private var highPassCoefficient = 0.0
    private var lowPassCoefficient = 0.0
    private var bandLowCoefficient = 0.0
    private var bandHighCoefficient = 0.0
    private var airCoefficient = 0.0
    private var wetCoefficient = 0.0

    private var loopLowState = 0.0
    private var loopLow2State = 0.0
    private var loopBassState = 0.0
    private var bandBass = 0.0
    private var bandTop = 0.0
    private var bandTop2 = 0.0
    private var airState = 0.0
    private var wet = 0.0 // 0 = desactivado, 1 = activo del todo (entrada gradual)

    private var inputEnergy = 0.0
    private var outputEnergy = 0.0
    private var midEnergy = 0.0

    fun configure(rate: Int) {
        if (rate == sampleRate) return
        sampleRate = rate
        val sr = rate.toDouble()
        delay = DoubleArray((DELAY_SECONDS * sr).roundToInt().coerceAtLeast(1))
        highPassCoefficient = onePole(250.0, sr)
        lowPassCoefficient = onePole(4_500.0, sr)
        bandLowCoefficient = onePole(300.0, sr)
        bandHighCoefficient = onePole(3_500.0, sr)
        airCoefficient = onePole(5_500.0, sr)
        wetCoefficient = 1.0 - exp(-1.0 / (0.05 * sr))
        reset()
    }

    fun invalidate() {
        sampleRate = 0
    }

    /** Olvida el historial de los filtros; la activación se conserva para no parpadear al saltar de posición. */
    fun reset() {
        delay.fill(0.0)
        position = 0
        loopLowState = 0.0; loopLow2State = 0.0; loopBassState = 0.0; bandBass = 0.0; bandTop = 0.0; bandTop2 = 0.0; airState = 0.0
        inputEnergy = 0.0; outputEnergy = 0.0; midEnergy = 0.0
    }

    fun isBusy(active: Boolean): Boolean = active || wet > WET_IDLE

    fun snapAmount(value: Double) = Unit // la intensidad se lee en cada muestra

    /** Devuelve el lado procesado para una muestra; el centro [mid] no cambia nunca. [intensity] va de 0 a 1. */
    fun processSide(mid: Double, side: Double, intensity: Double, active: Boolean): Double {
        wet += wetCoefficient * ((if (active) 1.0 else 0.0) - wet)
        if (!active && wet <= WET_IDLE) {
            wet = 0.0
            return side
        }
        val amount = intensity.coerceIn(0.0, 1.0)

        // Cancelación de diafonía: realimentación limitada en banda (estable: ganancia de bucle < 1).
        val delayed = delay[position]
        loopLowState += lowPassCoefficient * (delayed - loopLowState)
        loopLow2State += lowPassCoefficient * (loopLowState - loopLow2State)
        loopBassState += highPassCoefficient * (loopLow2State - loopBassState)
        val crossed = side + CROSSFEED_MAX * amount * (loopLow2State - loopBassState)
        delay[position] = if (abs(crossed) < TINY) 0.0 else crossed
        if (++position >= delay.size) position = 0

        // Cuerpo lateral moderado en los medios y suavizado del aire para que no resulte agresivo.
        bandBass += bandLowCoefficient * (side - bandBass)
        bandTop += bandHighCoefficient * ((side - bandBass) - bandTop)
        bandTop2 += bandHighCoefficient * (bandTop - bandTop2)
        var out = crossed + BODY_MAX * amount * bandTop2
        airState += airCoefficient * (out - airState)
        out -= AIR_CUT_MAX * amount * (out - airState)

        inputEnergy += 0.0002 * (side * side - inputEnergy)
        outputEnergy += 0.0002 * (out * out - outputEnergy)
        midEnergy += 0.0002 * (mid * mid - midEnergy)
        // Guardián: si los lados ya se acercan al centro (mezcla muy ancha o Expansión Estéreo activa) se añade menos, para
        // no subir el volumen ni llegar a la antifase.
        val guard = (1.0 - (outputEnergy / (midEnergy + 1e-12) - SIDE_LIMIT)).coerceIn(GUARD_FLOOR, 1.0)
        flush()
        return side + wet * guard * (out - side)
    }

    /** Refuerzo lateral (dB) de lo último procesado, para los Ajustes; null si no hay lado que medir. */
    fun takeReadoutDb(): Float? =
        if (inputEnergy < 1e-9) null else (10.0 * log10(outputEnergy / inputEnergy)).toFloat()

    private fun flush() {
        if (abs(loopLowState) < TINY) loopLowState = 0.0
        if (abs(loopLow2State) < TINY) loopLow2State = 0.0
        if (abs(loopBassState) < TINY) loopBassState = 0.0
        if (abs(bandBass) < TINY) bandBass = 0.0
        if (abs(bandTop) < TINY) bandTop = 0.0
        if (abs(bandTop2) < TINY) bandTop2 = 0.0
        if (abs(airState) < TINY) airState = 0.0
    }

    private fun onePole(cutoff: Double, sr: Double): Double = 1.0 - exp(-2.0 * PI * minOf(cutoff, sr * 0.45) / sr)

    private companion object {
        const val DELAY_SECONDS = 0.00009
        const val CROSSFEED_MAX = 0.62
        const val BODY_MAX = 0.95
        const val AIR_CUT_MAX = 0.36
        const val SIDE_LIMIT = 0.45
        const val GUARD_FLOOR = 0.25
        const val WET_IDLE = 1e-4
        const val TINY = 1e-24
    }
}
