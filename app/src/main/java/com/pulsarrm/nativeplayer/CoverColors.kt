package com.pulsarrm.nativeplayer

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Color protagonista de una portada, en HSL (todos los valores entre 0 y 1).
 * Es lo único que se guarda por canción: de él salen todas las paletas de la app.
 */
data class CoverSeed(val h: Float, val s: Float, val l: Float)

/**
 * Intensidad del color de portada. Solo cambia la fuerza del color, no el reparto.
 */
enum class CoverIntensity(val key: String, val sat: Float, val tint: Float) {
    LOW("low", 0.55f, 0.5f),
    MEDIUM("medium", 0.85f, 1f),
    HIGH("high", 1.15f, 1.8f);

    companion object {
        fun fromKey(key: String?): CoverIntensity = values().firstOrNull { it.key == key } ?: MEDIUM
    }
}

/**
 * Matemática del color protagonista, sin dependencias de Android ni de Compose.
 */
object CoverColors {
    const val SAMPLE_SIZE = 40
    private const val BINS = 24

    fun pick(pixels: IntArray): CoverSeed? {
        val binW = FloatArray(BINS)
        val binN = IntArray(BINS)
        val binR = FloatArray(BINS)
        val binG = FloatArray(BINS)
        val binB = FloatArray(BINS)
        var total = 0
        var nr = 0f
        var ng = 0f
        var nb = 0f
        var nn = 0

        for (p in pixels) {
            if ((p ushr 24) < 128) continue
            val r = ((p shr 16) and 0xFF).toFloat()
            val g = ((p shr 8) and 0xFF).toFloat()
            val b = (p and 0xFF).toFloat()
            val hsl = rgbToHsl(r, g, b)
            val s = hsl[1]
            val l = hsl[2]
            total++
            if (l < 0.1f || l > 0.93f) continue
            if (s < 0.14f) {
                nr += r
                ng += g
                nb += b
                nn++
                continue
            }
            val w = (0.05f + s * s) * (1f - abs(l - 0.5f) * 0.9f)
            val bin = min(BINS - 1, floor(hsl[0] * BINS).toInt())
            binW[bin] += w
            binN[bin] += 1
            binR[bin] += r * w
            binG[bin] += g * w
            binB[bin] += b * w
        }

        var best = 0
        for (i in 1 until BINS) {
            // Los tonos vecinos suman: un color repartido entre dos franjas no pierde contra otro menor.
            fun score(k: Int) = binW[k] + 0.5f * (binW[(k + 1) % BINS] + binW[(k + BINS - 1) % BINS])
            if (binN[i] > 0 && (binN[best] == 0 || score(i) > score(best))) best = i
        }
        if (binN[best] > 0 && binN[best] >= total * 0.04f) {
            val hsl = rgbToHsl(binR[best] / binW[best], binG[best] / binW[best], binB[best] / binW[best])
            return CoverSeed(hsl[0], hsl[1].coerceIn(0.55f, 0.85f), hsl[2].coerceIn(0.35f, 0.70f))
        }
        if (nn > 0) {
            val hsl = rgbToHsl(nr / nn, ng / nn, nb / nn)
            return CoverSeed(hsl[0], 0.06f, hsl[2])
        }
        return null
    }

    fun rgbToHsl(r255: Float, g255: Float, b255: Float): FloatArray {
        val r = r255 / 255f
        val g = g255 / 255f
        val b = b255 / 255f
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val d = mx - mn
        val l = (mx + mn) / 2f
        if (d == 0f) return floatArrayOf(0f, 0f, l)
        val s = (d / (1f - abs(2f * l - 1f))).coerceIn(0f, 1f)
        val h = if (mx == r) {
            ((g - b) / d) % 6f
        } else if (mx == g) {
            (b - r) / d + 2f
        } else {
            (r - g) / d + 4f
        }
        return floatArrayOf(((h / 6f) + 1f) % 1f, s, l)
    }

    fun hslToRgb(h: Float, s: Float, l: Float): FloatArray {
        val a = s * min(l, 1f - l)
        return floatArrayOf(channel(0f, h, a, l), channel(8f, h, a, l), channel(4f, h, a, l))
    }

    private fun channel(n: Float, h: Float, a: Float, l: Float): Float {
        val k = (n + h * 12f) % 12f
        return l - a * max(-1f, min(k - 3f, min(9f - k, 1f)))
    }

    fun isGrey(seed: CoverSeed): Boolean = seed.s < 0.15f

    fun saturationFor(seed: CoverSeed, intensity: CoverIntensity): Float =
        if (isGrey(seed)) seed.s else (seed.s * intensity.sat).coerceIn(0.2f, 1f)

    fun lightVariant(seed: CoverSeed, intensity: CoverIntensity): FloatArray =
        hslToRgb(seed.h, saturationFor(seed, intensity), if (isGrey(seed)) 0.78f else 0.68f)

    fun darkVariant(seed: CoverSeed, intensity: CoverIntensity): FloatArray =
        hslToRgb(seed.h, saturationFor(seed, intensity), if (isGrey(seed)) 0.34f else 0.4f)

    fun accentArgb(seed: CoverSeed): Int = toArgb(lightVariant(seed, CoverIntensity.MEDIUM))

    private fun toArgb(rgb: FloatArray): Int {
        val r = (rgb[0] * 255f + 0.5f).toInt().coerceIn(0, 255)
        val g = (rgb[1] * 255f + 0.5f).toInt().coerceIn(0, 255)
        val b = (rgb[2] * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
