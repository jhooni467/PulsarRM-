package com.pulsarrm.nativeplayer

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

private const val TINY = 1e-24

/** Filtro de segundo orden (RBJ, forma II transpuesta, Double). */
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
}

/** Filtro paso todo de Schroeder (y[n] = −g·x[n] + x[n−D] + g·y[n−D]): cambia la fase, no el nivel de cada frecuencia. */
private class SchroederAllPass(private val g: Double) {
    private var delay = 1
    private var bufX = DoubleArray(1)
    private var bufY = DoubleArray(1)
    private var pos = 0

    fun configure(delaySamples: Int) {
        delay = delaySamples.coerceAtLeast(1)
        bufX = DoubleArray(delay)
        bufY = DoubleArray(delay)
        pos = 0
    }

    fun process(x: Double): Double {
        val xd = bufX[pos]
        val yd = bufY[pos]
        val y = -g * x + xd + g * yd
        bufX[pos] = x
        bufY[pos] = y
        if (++pos >= delay) pos = 0
        return y
    }

    fun clear() {
        bufX.fill(0.0)
        bufY.fill(0.0)
        pos = 0
    }
}

/**
 * Expansión Speaker: ensanchado y profundidad de TODA la mezcla pensado para los altavoces pequeños y muy juntos de un teléfono.
 *
 * Qué hacía antes (hasta 0.9.4) y por qué se sustituyó: trabajaba solo sobre el centro de la mezcla M = (L+R)/2 y aplicaba lo
 * mismo a L y R (graves virtuales, realce de presencia en 1,5–3,5 kHz, compresión y sonoridad). Eso no abre la imagen
 * (lado = 0 dB de cambio en todas las bandas) y, al subir la presencia y la sonoridad del centro, lo que más se notaba eran las
 * voces. Además cambiaba el centro y la suma mono.
 *
 * Qué hace ahora: nada sobre el centro (M no se toca nunca: ni nivel, ni filtro, ni fase ⇒ las voces no suben y la suma L+R
 * es idéntica a la original) y todo sobre el lado S = (L−R)/2, en toda la banda de 200 Hz a 16 kHz, no solo donde están las voces:
 *
 * 1. **Anchura multibanda adaptativa** ([StereoExpander] con el perfil [StereoExpander.Profile.SPEAKER]): cada una de las 6 bandas
 *    (200–500, 500–1,2k, 1,2–3k, 3–6k, 6–10k, 10–16k Hz) refuerza su propio lado en función de lo que hay en esa banda (lo
 *    decorrelado del centro —ambiente, dobles, reverberación, sintetizadores anchos— más; lo ya muy correlado menos, aunque también
 *    se empujan hacia fuera los instrumentos situados a un lado). Con dos altavoces tan juntos hace falta bastante más lado que con
 *    auriculares para que la imagen se abra, de ahí que este perfil sea más intenso que el de la Expansión Estéreo.
 * 2. **Profundidad por difusión.** Una copia del lado (600 Hz–9 kHz) pasada por tres filtros paso todo (retardos de 4,3 / 7,1 /
 *    11,3 ms) y sumada con poco nivel (hasta ≈ −8 dB respecto a ese lado con la intensidad al máximo): ensancha la «nube» de lo que
 *    ya es lateral (colas, ambiente, coros abiertos) sin añadir eco audible, y se desactiva sola en grabaciones casi mono (no hay
 *    lado del que difundir). Se suma solo al lado, así que tampoco toca el centro.
 * 3. **Sin cambios de volumen general.** No hay ganancia sobre el centro ni compresión; el crecimiento de energía total lo limita
 *    el propio expansor (hasta ≈ +2 dB con la intensidad al máximo, mucho menos con mezclas ya anchas) y NativeAudioProcessor
 *    reduce solo lo AÑADIDO cuando no cabe bajo el techo digital (nunca la señal original).
 *
 * Activación y desactivación graduales (~150 ms). Latencia cero. Coste: ≈ 14 filtros de segundo orden + 3 paso todo por muestra.
 * Limitación: con UN único altavoz mono (o con la suma mono de un Bluetooth) el lado desaparece al sumar y, por diseño, no se oye
 * ningún cambio (en ese caso el efecto no puede hacer nada).
 */
internal class PhoneSpeakerProcessor {
    private val expander = StereoExpander(StereoExpander.Profile.SPEAKER)

    private var sampleRate = 0
    private val depthHigh = Biquad()
    private val depthLow = Biquad()
    private val allPass = arrayOf(SchroederAllPass(0.55), SchroederAllPass(0.55), SchroederAllPass(0.55))

    // Presencia de lado (promedios lentos) para desactivar la profundidad en grabaciones casi mono.
    private var eMid = 0.0
    private var eSide = 0.0
    private var depthGate = 0.0
    private var statCoef = 0.0
    private var gateCoef = 0.0

    private var wet = 0.0 // 0 = desactivado, 1 = activo del todo (activación gradual)
    private var wetCoef = 0.0
    private var lastAmount = 0.0

    /** Prepara los filtros para una frecuencia de muestreo; no hace nada si no ha cambiado. */
    fun configure(rate: Int) {
        if (rate == sampleRate) return
        sampleRate = rate
        val sr = rate.toDouble()
        expander.configure(rate)
        depthHigh.highPass(600.0, 0.707, sr)
        depthLow.lowPass(minOf(9000.0, sr * 0.40), 0.707, sr)
        for ((i, ms) in DEPTH_DELAYS_MS.withIndex()) allPass[i].configure((ms * sr / 1000.0).roundToInt())
        statCoef = coefficient(STAT_TAU_SECONDS, sr)
        gateCoef = coefficient(GATE_TAU_SECONDS, sr)
        wetCoef = coefficient(WET_TAU_SECONDS, sr)
        reset()
    }

    /** Olvida que había una frecuencia configurada (tras un flush); la siguiente llamada a [configure] reconstruye todo. */
    fun invalidate() {
        sampleRate = 0
        expander.invalidate()
    }

    /** Olvida filtros y estadísticas. La activación (wet) se conserva: el efecto no «parpadea» al saltar de posición. */
    fun reset() {
        expander.reset()
        depthHigh.clear(); depthLow.clear()
        for (a in allPass) a.clear()
        eMid = 0.0; eSide = 0.0; depthGate = 0.0
    }

    /** Hay que seguir llamando a [processSide] mientras esté activo o todavía se esté desvaneciendo. */
    fun isBusy(active: Boolean): Boolean = active || wet > WET_IDLE

    /** Al activar el efecto se parte de un estado limpio; la intensidad se lee en cada muestra, así que no hay nada que «alcanzar». */
    fun snapAmount(value: Double) {
        lastAmount = value
    }

    /**
     * Procesa una muestra estéreo ya separada en centro [mid] y lado [side]. [intensity] va de 0 a 1. Devuelve el lado procesado; el
     * centro no cambia nunca. Con el efecto desactivado (y ya desvanecido) devuelve [side] tal cual.
     */
    fun processSide(mid: Double, side: Double, intensity: Double, active: Boolean): Double {
        wet += wetCoef * ((if (active) 1.0 else 0.0) - wet)
        if (!active && wet <= WET_IDLE) {
            wet = 0.0
            return side
        }
        val amount = intensity.coerceIn(0.0, 1.0)
        lastAmount = amount

        // 1. Anchura multibanda sobre toda la mezcla.
        val widened = expander.processSide(mid, side, 1.0 + amount * StereoExpander.Profile.SPEAKER.maxExtraWidth)

        // 2. Profundidad: lado difuso (solo si hay lado del que partir).
        eMid += statCoef * (mid * mid - eMid)
        eSide += statCoef * (side * side - eSide)
        val sideShare = eSide / (eMid + eSide + 1e-18)
        val gateTarget = ((sideShare - GATE_LOW) / (GATE_HIGH - GATE_LOW)).coerceIn(0.0, 1.0)
        depthGate += gateCoef * (gateTarget - depthGate)
        var diffuse = depthLow.process(depthHigh.process(side))
        for (a in allPass) diffuse = a.process(diffuse)
        val depth = DEPTH_MAX * amount * depthGate * diffuse

        flushTinyValues()
        return side + wet * (widened - side + depth)
    }

    /** Lectura (dB) del refuerzo lateral en las bandas procesadas, para los Ajustes. */
    fun takeReadoutDb(): Float? = expander.takeReadoutDb()

    private fun flushTinyValues() {
        depthHigh.flushTiny(); depthLow.flushTiny()
        if (eMid < TINY) eMid = 0.0
        if (eSide < TINY) eSide = 0.0
        if (depthGate < TINY) depthGate = 0.0
    }

    private fun coefficient(tauSeconds: Double, sr: Double): Double = 1.0 - exp(-1.0 / (tauSeconds * sr))

    private companion object {
        val DEPTH_DELAYS_MS = doubleArrayOf(4.3, 7.1, 11.3)
        const val DEPTH_MAX = 0.40        // ≈ −8 dB del lado filtrado con la intensidad al máximo
        const val STAT_TAU_SECONDS = 0.30
        const val GATE_TAU_SECONDS = 0.20
        const val WET_TAU_SECONDS = 0.05  // ≈ 150 ms hasta casi 1
        const val WET_IDLE = 1e-4
        const val GATE_LOW = 0.004        // lado < −24 dB del total: casi mono, sin profundidad
        const val GATE_HIGH = 0.04        // lado ≥ −14 dB del total: profundidad completa
    }
}
