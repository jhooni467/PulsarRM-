package com.pulsarrm.nativeplayer

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Expansión adaptativa Mid/Side multibanda. Es el motor de la Expansión Estéreo ([Profile.STEREO]) y de la anchura de la Expansión
 * Speaker ([Profile.SPEAKER]).
 *
 * El **centro (M) no se toca nunca**: la voz principal, el bajo y el bombo conservan nivel, posición y claridad, y al sumar L+R
 * (altavoz mono, Bluetooth que convierte a mono) el resultado es exactamente el mismo que sin efecto. Solo se modifica el lado
 * (S = (L−R)/2): `S' = S + a · Σ gᵦ · BPFᵦ(S)`. Con gᵦ = 0 la salida es idéntica a la entrada.
 *
 * Cada una de las 6 bandas (150 Hz–16 kHz en estéreo, 200 Hz–16 kHz en Speaker) decide su propio refuerzo a partir de lo que ocurre en
 * esa banda en esa mezcla:
 *
 * 1. **Decorrelación (M/S) por banda.** Lo decorrelado del centro (dobles, armonías no copiadas, reverberación, ambiente,
 *    sintetizadores anchos) recibe todo el refuerzo; lo correlado (una fuente desplazada) recibe como mínimo [Profile.diffuseFloor]
 *    de él, de modo que los instrumentos situados a un lado también se separan más del centro (distribución espacial), y lo que
 *    está en el centro (S ≈ 0) no cambia.
 * 2. **Forma por frecuencia** ([Profile.weights]): menos en lo grave (donde ensanchar enturbia) y en el aire, más en 0,4–5 kHz.
 * 3. **Tope respecto al centro, por banda** ([Profile.capRatio]): el lado de una banda nunca supera esa proporción de la energía
 *    del centro en esa banda; si la banda ya está por encima (mezcla muy ancha) no se refuerza más.
 * 4. **Guardián de anchura global:** si los lados ya dominan, se ensancha menos.
 * 5. **Tope de energía total** ([Profile.growthBase] + [Profile.growthPerAmount]·intensidad): evita que ensanchar se convierta en
 *    subir el volumen; sin bajar el centro y sin tocar la ganancia global.
 * 6. **Ganancias suavizadas** (ataque 250 ms, relajación 120 ms) y actualizadas cada [CONTROL_PERIOD] muestras.
 *
 * Qué NO hace (a propósito): no identifica voces ni separa fuentes. Las pruebas con mezclas sintéticas mostraron que ni la cercanía
 * a la zona vocal, ni la modulación silábica, ni la co-modulación de envolventes con el centro distinguen un coro de una guitarra
 * o un sintetizador que ocupan la misma banda, y que sin separar las fuentes una ganancia por banda no puede favorecer una sobre
 * otra. Por eso no hay un detector vocal que solo añadiría bombeo sin beneficio.
 *
 * Todo en Double: los filtros de banda tienen polos cerca del círculo unidad y los promedios acumulan incrementos muy pequeños.
 * No hay retardo (latencia cero) ni inversión de fase en el camino del centro.
 *
 * Seguridad: este procesador no limita la señal; devuelve el lado ensanchado y NativeAudioProcessor suma lo añadido a L y R
 * reduciendo SOLO lo añadido cuando no cabe bajo 0,98 (o bajo el pico que ya tuviera la muestra original). Así la señal original
 * nunca se deforma y el centro y la suma mono L+R quedan intactos.
 */
internal class StereoExpander(private val profile: Profile = Profile.STEREO) {
    /**
     * Ajustes de un perfil del expansor. Los dos efectos usan el mismo motor (Mid/Side multibanda adaptativo, centro intacto) con
     * valores distintos: [STEREO] para la Expansión Estéreo y [SPEAKER] para la Expansión Speaker.
     *
     * @param edges bordes de banda en Hz (n + 1 bordes para n bandas; por debajo del primero no se toca nada).
     * @param weights peso de cada banda (cuánto del refuerzo máximo recibe).
     * @param maxExtraWidth al 100 % de intensidad el ancho llega a 1 + maxExtraWidth (antes de los topes).
     * @param diffuseFloor parte del refuerzo que recibe incluso lo muy correlado con el centro (fuentes desplazadas): mayor = también
     *   se separan más los instrumentos ya situados a un lado, no solo el ambiente.
     * @param capRatio el lado procesado de una banda no pasa de esta proporción de la energía del centro en esa banda.
     * @param growthBase / growthPerAmount tope de crecimiento de la energía total (factor): base + por·intensidad.
     */
    class Profile(
        val edges: DoubleArray,
        val weights: DoubleArray,
        val maxExtraWidth: Double,
        val diffuseFloor: Double,
        val capRatio: Double,
        val guardStartRatio: Double,
        val guardFloor: Double,
        val growthBase: Double,
        val growthPerAmount: Double
    ) {
        val bands: Int get() = weights.size

        companion object {
            /** Expansión Estéreo: 150 Hz–16 kHz, más refuerzo de lado y también para las fuentes ya desplazadas. */
            val STEREO = Profile(
                edges = doubleArrayOf(150.0, 400.0, 1000.0, 2500.0, 5000.0, 10000.0, 16000.0),
                weights = doubleArrayOf(0.70, 1.00, 1.10, 1.00, 0.85, 0.60),
                maxExtraWidth = 3.4,
                diffuseFloor = 0.60,
                capRatio = 0.90,
                guardStartRatio = 0.45,
                guardFloor = 0.35,
                growthBase = 1.15,
                growthPerAmount = 0.65
            )

            /** Expansión Speaker: 200 Hz–16 kHz, más intensa (dos altavoces muy juntos necesitan mucho más lado para abrir la imagen). */
            val SPEAKER = Profile(
                edges = doubleArrayOf(200.0, 500.0, 1200.0, 3000.0, 6000.0, 10000.0, 16000.0),
                weights = doubleArrayOf(0.70, 1.00, 1.20, 1.20, 1.00, 0.70),
                maxExtraWidth = 2.4,
                diffuseFloor = 0.55,
                capRatio = 0.85,
                guardStartRatio = 0.40,
                guardFloor = 0.30,
                growthBase = 1.12,
                growthPerAmount = 0.45
            )
        }
    }

    private var sampleRate = 0
    private var bands = 0

    // Filtros paso banda (RBJ, ganancia de pico 0 dB). b1 = 0 y b2 = −b0, así que solo hacen falta b0, a1 y a2.
    private val fB0 = DoubleArray(MAX_BANDS)
    private val fA1 = DoubleArray(MAX_BANDS)
    private val fA2 = DoubleArray(MAX_BANDS)
    private val sZ1 = DoubleArray(MAX_BANDS); private val sZ2 = DoubleArray(MAX_BANDS) // estados del lado
    private val mZ1 = DoubleArray(MAX_BANDS); private val mZ2 = DoubleArray(MAX_BANDS) // estados del centro

    // Estadísticas por banda: E[M²], E[S²], E[M·S]
    private val eM = DoubleArray(MAX_BANDS)
    private val eS = DoubleArray(MAX_BANDS)
    private val eMS = DoubleArray(MAX_BANDS)

    private val gain = DoubleArray(MAX_BANDS)   // ganancia suavizada de cada banda
    private val target = DoubleArray(MAX_BANDS) // ganancia objetivo (se recalcula cada CONTROL_PERIOD muestras)

    // Estadísticas globales para el tope de energía
    private var eMid = 0.0
    private var eSide = 0.0
    private var eSideExtra = 0.0 // E[S·Y]
    private var eExtra = 0.0     // E[Y²]
    private var globalScale = 1.0
    private var globalScaleTarget = 1.0
    private var controlCounter = 0

    private var statCoef = 0.0
    private var attackCoef = 0.0
    private var releaseCoef = 0.0
    private var scaleCoef = 0.0

    // Lectura para los Ajustes: refuerzo real que se está aplicando a los lados dentro de las bandas procesadas.
    private var readRef = 0.0   // Σ R²   (R = suma de las señales de banda ≈ lado entre 150 Hz y 10 kHz)
    private var readCross = 0.0 // Σ R·(a·Y)
    private var readExtra = 0.0 // Σ (a·Y)²

    /** Prepara los filtros para una frecuencia de muestreo; no hace nada si no ha cambiado. */
    fun configure(rate: Int) {
        if (rate == sampleRate) return
        sampleRate = rate
        val sr = rate.toDouble()
        bands = 0
        for (b in 0 until profile.bands) {
            val lo = profile.edges[b]
            val hi = profile.edges[b + 1]
            if (hi >= sr * 0.45) break
            val centre = sqrt(lo * hi)
            val q = centre / (hi - lo)
            val w0 = 2.0 * PI * centre / sr
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha
            fB0[b] = alpha / a0
            fA1[b] = -2.0 * cos(w0) / a0
            fA2[b] = (1.0 - alpha) / a0
            bands = b + 1
        }
        statCoef = 1.0 - exp(-1.0 / (STAT_TAU_SECONDS * sr))
        attackCoef = 1.0 - exp(-1.0 / (GAIN_ATTACK_SECONDS * sr))
        releaseCoef = 1.0 - exp(-1.0 / (GAIN_RELEASE_SECONDS * sr))
        scaleCoef = 1.0 - exp(-1.0 / (SCALE_TAU_SECONDS * sr))
        reset()
    }

    /** Olvida que había una frecuencia configurada (tras un flush); la siguiente llamada a [configure] reconstruye todo. */
    fun invalidate() {
        sampleRate = 0
    }

    /** Estado limpio: al activar el efecto o tras un salto de posición no se arrastra nada. */
    fun reset() {
        sZ1.fill(0.0); sZ2.fill(0.0); mZ1.fill(0.0); mZ2.fill(0.0)
        eM.fill(0.0); eS.fill(0.0); eMS.fill(0.0)
        gain.fill(0.0); target.fill(0.0)
        eMid = 0.0; eSide = 0.0; eSideExtra = 0.0; eExtra = 0.0
        globalScale = 1.0; globalScaleTarget = 1.0
        controlCounter = 0
        readRef = 0.0; readCross = 0.0; readExtra = 0.0
    }

    /**
     * Procesa una muestra estéreo ya separada en centro [mid] y lado [side]. [width] es el ancho actual (1 = sin
     * cambios; 1 + intensidad · [MAX_EXTRA_WIDTH] al máximo). Devuelve el lado procesado; el centro no cambia.
     */
    fun processSide(mid: Double, side: Double, width: Double): Double {
        var extra = 0.0   // Y = Σ gᵦ · S_b
        var reference = 0.0 // R = Σ S_b (solo para la lectura)
        for (b in 0 until bands) {
            val b0 = fB0[b]
            val a1 = fA1[b]
            val a2 = fA2[b]
            // Paso banda del lado
            val sy = b0 * side + sZ1[b]
            sZ1[b] = -a1 * sy + sZ2[b]
            sZ2[b] = -b0 * side - a2 * sy
            // Paso banda del centro (solo para estadísticas; no llega a la salida)
            val my = b0 * mid + mZ1[b]
            mZ1[b] = -a1 * my + mZ2[b]
            mZ2[b] = -b0 * mid - a2 * my
            eM[b] += statCoef * (my * my - eM[b])
            eS[b] += statCoef * (sy * sy - eS[b])
            eMS[b] += statCoef * (my * sy - eMS[b])
            extra += gain[b] * sy
            reference += sy
        }
        eMid += statCoef * (mid * mid - eMid)
        eSide += statCoef * (side * side - eSide)
        eSideExtra += statCoef * (side * extra - eSideExtra)
        eExtra += statCoef * (extra * extra - eExtra)

        if (++controlCounter >= CONTROL_PERIOD) {
            controlCounter = 0
            updateTargets(width)
        }
        for (b in 0 until bands) {
            val coef = if (target[b] > gain[b]) attackCoef else releaseCoef
            gain[b] += coef * (target[b] - gain[b])
        }
        globalScale += scaleCoef * (globalScaleTarget - globalScale)

        val applied = globalScale * extra
        // Lectura: solo donde hay lados que reforzar (en una pista casi mono no hay nada que ensanchar).
        if (eSide > SIDE_PRESENT_RATIO * (eMid + eSide + 1e-12)) {
            readRef += reference * reference
            readCross += reference * applied
            readExtra += applied * applied
        }
        return side + applied
    }

    /** Refuerzo medio (dB) de los lados dentro de las bandas procesadas desde la última lectura; null si no hubo lados. */
    fun takeReadoutDb(): Float? {
        val result = if (readRef > 1e-12) {
            (10.0 * log10(1.0 + (2.0 * readCross + readExtra) / readRef)).toFloat()
        } else null
        readRef = 0.0; readCross = 0.0; readExtra = 0.0
        return result
    }

    private fun updateTargets(width: Double) {
        val extraWidth = width - 1.0
        val amount = (extraWidth / profile.maxExtraWidth).coerceIn(0.0, 1.0)
        var sumSide = 0.0
        var sumMid = 0.0
        for (b in 0 until bands) { sumSide += eS[b]; sumMid += eM[b] }
        // Guardián de anchura: si los lados ya dominan, se ensancha menos.
        val guard = (1.0 - (sumSide / (sumMid + 1e-9) - profile.guardStartRatio)).coerceIn(profile.guardFloor, 1.0)
        for (b in 0 until bands) {
            val rho2 = ((eMS[b] * eMS[b]) / (eM[b] * eS[b] + 1e-18)).coerceIn(0.0, 1.0)
            val diffuse = profile.diffuseFloor + (1.0 - profile.diffuseFloor) * (1.0 - rho2)
            val wanted = extraWidth * profile.weights[b] * diffuse * guard
            // Tope respecto al centro de la banda: el lado procesado no pasa de CAP_RATIO de la energía central.
            val cap = (sqrt(profile.capRatio * eM[b] / (eS[b] + 1e-18)) - 1.0).coerceAtLeast(0.0)
            target[b] = if (wanted < cap) wanted else cap
        }
        // Tope de energía total: S' = S + a·Y no puede subir la energía total más de lo permitido.
        val allowedGrowth = profile.growthBase + profile.growthPerAmount * amount - 1.0
        globalScaleTarget = 1.0
        if (eExtra > 1e-12) {
            val total = eMid + eSide
            val maxScale = (-eSideExtra + sqrt(eSideExtra * eSideExtra + eExtra * allowedGrowth * total)) / eExtra
            globalScaleTarget = maxScale.coerceIn(0.0, 1.0)
        }
        flushTinyValues()
    }

    /** Evita números subnormales (muy lentos en algunos procesadores ARM) en los silencios digitales. */
    private fun flushTinyValues() {
        for (b in 0 until bands) {
            if (eM[b] < TINY) eM[b] = 0.0
            if (eS[b] < TINY) eS[b] = 0.0
            if (kotlin.math.abs(eMS[b]) < TINY) eMS[b] = 0.0
            if (kotlin.math.abs(sZ1[b]) < TINY) sZ1[b] = 0.0
            if (kotlin.math.abs(sZ2[b]) < TINY) sZ2[b] = 0.0
            if (kotlin.math.abs(mZ1[b]) < TINY) mZ1[b] = 0.0
            if (kotlin.math.abs(mZ2[b]) < TINY) mZ2[b] = 0.0
            if (gain[b] < TINY) gain[b] = 0.0
        }
        if (eMid < TINY) eMid = 0.0
        if (eSide < TINY) eSide = 0.0
        if (kotlin.math.abs(eSideExtra) < TINY) eSideExtra = 0.0
        if (eExtra < TINY) eExtra = 0.0
    }

    companion object {
        /** Ancho extra de la Expansión Estéreo al 100 % (= [Profile.STEREO].maxExtraWidth); lo usa el procesador para el suavizado del ancho. */
        const val MAX_EXTRA_WIDTH = 3.4

        private const val MAX_BANDS = 8

        private const val CONTROL_PERIOD = 32
        private const val STAT_TAU_SECONDS = 0.30
        private const val GAIN_ATTACK_SECONDS = 0.25
        private const val GAIN_RELEASE_SECONDS = 0.12
        private const val SCALE_TAU_SECONDS = 0.03
        private const val SIDE_PRESENT_RATIO = 0.01       // lados ≥ −20 dB respecto al total para contar en la lectura
        private const val TINY = 1e-24
    }
}
