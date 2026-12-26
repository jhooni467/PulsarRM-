package com.pulsarrm.nativeplayer

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow

/**
 * Ganancia lateral por canal de la Expansión estéreo. Trabaja sobre el lado S ya ensanchado: L = M + S·gI, R = M − S·gD,
 * por encima de ~120 Hz (los graves quedan centrados). El centro M no se toca. Con los canales vinculados la suma mono no
 * cambia. El margen se gestiona con [headroom]: una sola ganancia para L y R, de modo que no altera el equilibrio ni anula el
 * refuerzo lateral en grabaciones masterizadas muy fuerte.
 */
internal class LateralGain {
    var left = 0.0
        private set
    var right = 0.0
        private set
    private var sampleRate = 0
    private var cachedLeftDb = Float.NaN
    private var cachedRightDb = Float.NaN
    private var targetL = 1.0
    private var targetR = 1.0
    private var gainL = 1.0
    private var gainR = 1.0
    private var low = 0.0
    private var lowCoefficient = 0.0
    private var smooth = 0.0
    private var release = 0.0
    private var hold = 1.0f

    fun configure(rate: Int) {
        if (rate == sampleRate || rate <= 0) return
        sampleRate = rate
        lowCoefficient = 1.0 - exp(-2.0 * PI * BASS_HZ / rate)
        smooth = 1.0 - exp(-1.0 / (0.05 * rate))
        release = 1.0 - exp(-1.0 / (0.25 * rate))
        reset()
    }

    fun reset() {
        low = 0.0; hold = 1.0f; gainL = 1.0; gainR = 1.0
    }

    /** Calcula en [left] y [right] el lado que corresponde a cada canal. */
    fun process(side: Double, leftDb: Float, rightDb: Float) {
        // La potencia solo se calcula cuando cambia el ajuste (no 88.000 veces por segundo en el hilo de audio).
        if (leftDb != cachedLeftDb) {
            cachedLeftDb = leftDb
            targetL = 10.0.pow(leftDb.coerceIn(0f, MAX_DB) / 20.0)
        }
        if (rightDb != cachedRightDb) {
            cachedRightDb = rightDb
            targetR = 10.0.pow(rightDb.coerceIn(0f, MAX_DB) / 20.0)
        }
        gainL += smooth * (targetL - gainL)
        gainR += smooth * (targetR - gainR)
        low += lowCoefficient * (side - low)
        if (abs(low) < 1e-20) low = 0.0
        left = gainL * side - (gainL - 1.0) * low
        right = gainR * side - (gainR - 1.0) * low
    }

    /**
     * Ganancia común (≤ 1) para que ninguno de los dos canales pase del techo: baja al instante y se recupera despacio. El
     * techo es [ceiling] o, si la muestra original ya era mayor, su propio nivel.
     */
    fun headroom(originalL: Float, originalR: Float, outL: Float, outR: Float, ceiling: Float): Float {
        val allowed = max(ceiling, max(abs(originalL), abs(originalR)))
        val peak = max(abs(outL), abs(outR))
        val wanted = if (peak > allowed) allowed / peak else 1.0f
        hold = if (wanted < hold) wanted else hold + ((wanted - hold) * release).toFloat()
        return hold
    }

    companion object {
        const val MAX_DB = 12f
        const val DEFAULT_DB = 4.5f
        private const val BASS_HZ = 120.0
    }
}
