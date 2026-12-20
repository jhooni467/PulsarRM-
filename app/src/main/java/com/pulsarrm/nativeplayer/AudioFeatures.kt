package com.pulsarrm.nativeplayer

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

enum class TempoClass { SLOW, MODERATE, FAST, UNKNOWN }
enum class EnergyLevel { VERY_LOW, LOW, MEDIUM, HIGH, VERY_HIGH }
enum class BpmReliability { RELIABLE, ESTIMATED, UNKNOWN }

data class TrackAnalysis(
    val trackId: Long,
    val durationMs: Long,
    val bpm: Float,
    val bpmStrength: Float,
    val energy: Float,
    val rmsDb: Float,
    val peakDb: Float,
    val dynamicRangeDb: Float,
    val lowRatio: Float,
    val midRatio: Float,
    val highRatio: Float,
    val centroidHz: Float,
    val onsetRate: Float,
    val version: Int
) {
    val reliability: BpmReliability
        get() = when {
            bpm <= 0f -> BpmReliability.UNKNOWN
            bpmStrength >= AudioFeatures.RELIABLE_STRENGTH -> BpmReliability.RELIABLE
            bpmStrength >= AudioFeatures.ESTIMATED_STRENGTH -> BpmReliability.ESTIMATED
            else -> BpmReliability.UNKNOWN
        }
    val tempoClass: TempoClass
        get() = when {
            reliability == BpmReliability.UNKNOWN -> TempoClass.UNKNOWN
            bpm < AudioFeatures.SLOW_MAX_BPM -> TempoClass.SLOW
            bpm <= AudioFeatures.MODERATE_MAX_BPM -> TempoClass.MODERATE
            else -> TempoClass.FAST
        }
    val energyLevel: EnergyLevel
        get() = when {
            energy < 0.2f -> EnergyLevel.VERY_LOW
            energy < 0.4f -> EnergyLevel.LOW
            energy < 0.6f -> EnergyLevel.MEDIUM
            energy < 0.8f -> EnergyLevel.HIGH
            else -> EnergyLevel.VERY_HIGH
        }
}

object AudioFeatures {
    const val VERSION = 1
    const val TARGET_RATE = 22050
    const val FFT_SIZE = 1024
    const val HOP = 512
    const val RELIABLE_STRENGTH = 0.25f
    const val ESTIMATED_STRENGTH = 0.12f
    const val SLOW_MAX_BPM = 90f
    const val MODERATE_MAX_BPM = 125f
    private const val MIN_SECONDS = 3
    private const val MIN_BPM = 55f
    private const val MAX_BPM = 210f
    private const val PRIOR_CENTER_BPM = 125f
    private const val PRIOR_OCTAVE_SIGMA = 0.6f
    private const val MIN_ATTACK_LEVEL = 0.12f

    fun decimate(samples: FloatArray, sourceRate: Int, targetRate: Int = TARGET_RATE): FloatArray {
        if (sourceRate <= targetRate) return samples
        val factor = sourceRate.toDouble() / targetRate
        val outSize = (samples.size / factor).toInt()
        val out = FloatArray(outSize)
        for (i in 0 until outSize) {
            val start = (i * factor).toInt()
            val end = min(samples.size, max(start + 1, ((i + 1) * factor).toInt()))
            var sum = 0f
            for (j in start until end) sum += samples[j]
            out[i] = sum / (end - start)
        }
        return out
    }

    fun analyze(trackId: Long, durationMs: Long, samples: FloatArray, sampleRate: Int): TrackAnalysis? {
        val n = samples.size
        if (sampleRate <= 0 || n < sampleRate * MIN_SECONDS || n < FFT_SIZE * 4) return null
        var sumSq = 0.0
        var peak = 0f
        for (x in samples) {
            sumSq += (x * x).toDouble()
            peak = max(peak, abs(x))
        }
        val rms = sqrt(sumSq / n).toFloat()
        val rmsDb = toDb(rms)
        val peakDb = toDb(peak)
        val blockSize = max(1, (sampleRate * 0.4f).toInt())
        val blockDb = ArrayList<Float>()
        var b = 0
        while (b + blockSize <= n) {
            var s = 0.0
            for (i in b until b + blockSize) s += (samples[i] * samples[i]).toDouble()
            val db = toDb(sqrt(s / blockSize).toFloat())
            if (db > -70f) blockDb.add(db)
            b += blockSize
        }
        val dynamicRange = if (blockDb.size >= 5) {
            blockDb.sort()
            percentile(blockDb, 0.95f) - percentile(blockDb, 0.10f)
        } else 8f

        val fft = Fft(FFT_SIZE)
        val window = FloatArray(FFT_SIZE) { (0.5 - 0.5 * cos(2.0 * PI * it / (FFT_SIZE - 1))).toFloat() }
        val re = FloatArray(FFT_SIZE)
        val im = FloatArray(FFT_SIZE)
        val bins = FFT_SIZE / 2
        val binHz = sampleRate.toFloat() / FFT_SIZE
        val lowStart = max(1, kotlin.math.ceil(40f / binHz).toInt())
        val midStart = kotlin.math.ceil(250f / binHz).toInt()
        val highStart = kotlin.math.ceil(2000f / binHz).toInt()
        val fluxEnd = min(bins, (5000f / binHz).toInt())
        val frames = (n - FFT_SIZE) / HOP + 1
        val prev = FloatArray(fluxEnd)
        val flux = FloatArray(frames)
        var low = 0.0
        var mid = 0.0
        var high = 0.0
        var weighted = 0.0
        val norm = FFT_SIZE / 4f

        for (t in 0 until frames) {
            val offset = t * HOP
            for (i in 0 until FFT_SIZE) {
                re[i] = samples[offset + i] * window[i]
                im[i] = 0f
            }
            fft.transform(re, im)
            var f = 0f
            for (k in lowStart until bins) {
                val power = (re[k] * re[k] + im[k] * im[k]).toDouble()
                if (k < midStart) low += power else if (k < highStart) mid += power else high += power
                weighted += power * (k * binHz)
                if (k < fluxEnd) {
                    val mag = sqrt(power).toFloat() / norm
                    val level = ln(1f + 100f * mag)
                    if (t > 0) {
                        val d = level - prev[k]
                        if (d > 0f) f += d
                    }
                    prev[k] = level
                }
            }
            flux[t] = f
        }
        val total = low + mid + high
        val lowRatio = if (total > 0) (low / total).toFloat() else 0f
        val midRatio = if (total > 0) (mid / total).toFloat() else 0f
        val highRatio = if (total > 0) (high / total).toFloat() else 0f
        val centroid = if (total > 0) (weighted / total).toFloat() else 0f
        val fps = sampleRate.toFloat() / HOP
        val envelope = onsetEnvelope(flux)
        val seconds = n.toFloat() / sampleRate
        var attackSum = 0f
        for (v in envelope) attackSum += v
        val hasAttacks = envelope.isNotEmpty() && attackSum / envelope.size >= MIN_ATTACK_LEVEL
        val onsetRate = if (hasAttacks) countOnsets(envelope) / seconds else 0f
        val tempo = if (hasAttacks) estimateTempo(envelope, fps) else Pair(0f, 0f)
        val loudness = clamp01((rmsDb + 30f) / 21f)
        val compression = clamp01(1f - (dynamicRange - 4f) / 14f)
        val brightness = clamp01((centroid - 600f) / 2400f)
        val percussive = clamp01(onsetRate / 5f)
        val energy = 0.40f * loudness + 0.15f * compression + 0.20f * brightness + 0.25f * percussive

        return TrackAnalysis(
            trackId = trackId, durationMs = durationMs, bpm = tempo.first, bpmStrength = tempo.second,
            energy = clamp01(energy), rmsDb = rmsDb, peakDb = peakDb, dynamicRangeDb = dynamicRange,
            lowRatio = lowRatio, midRatio = midRatio, highRatio = highRatio, centroidHz = centroid,
            onsetRate = onsetRate, version = VERSION
        )
    }

    internal fun onsetEnvelope(flux: FloatArray): FloatArray {
        val n = flux.size
        val out = FloatArray(n)
        val half = 10
        for (t in 0 until n) {
            val from = max(0, t - half)
            val to = min(n - 1, t + half)
            var sum = 0f
            for (i in from..to) sum += flux[i]
            val mean = sum / (to - from + 1)
            out[t] = max(0f, flux[t] - mean)
        }
        return out
    }

    internal fun countOnsets(envelope: FloatArray): Int {
        val n = envelope.size
        if (n < 3) return 0
        var mean = 0f
        for (v in envelope) mean += v
        mean /= n
        var variance = 0f
        for (v in envelope) variance += (v - mean) * (v - mean)
        val std = sqrt(variance / n)
        val threshold = mean + 0.5f * std
        var count = 0
        var lastPeak = -100
        for (t in 1 until n - 1) {
            if (envelope[t] > threshold && envelope[t] >= envelope[t - 1] && envelope[t] > envelope[t + 1] && t - lastPeak >= 4) {
                count++
                lastPeak = t
            }
        }
        return count
    }

    internal fun estimateTempo(envelope: FloatArray, fps: Float): Pair<Float, Float> {
        val n = envelope.size
        val lagMin = max(2, (fps * 60f / MAX_BPM).toInt())
        val lagMax = kotlin.math.ceil(fps * 60f / MIN_BPM).toInt()
        if (n < lagMax * 4) return Pair(0f, 0f)
        var mean = 0f
        for (v in envelope) mean += v
        mean /= n
        val centered = FloatArray(n) { envelope[it] - mean }
        val maxLag = min(n / 2, lagMax * 2 + 2)
        val acf = FloatArray(maxLag + 1)
        for (lag in 0..maxLag) {
            var s = 0f
            for (t in 0 until n - lag) s += centered[t] * centered[t + lag]
            acf[lag] = s / (n - lag)
        }
        if (acf[0] <= 1e-9f) return Pair(0f, 0f)
        var bestLag = -1
        var bestScore = -1f
        for (lag in lagMin..lagMax) {
            val bpm = fps * 60f / lag
            val prior = exp(-0.5f * (log2(bpm / PRIOR_CENTER_BPM) / PRIOR_OCTAVE_SIGMA).let { it * it })
            val harmonic = acf[lag] + if (lag * 2 <= maxLag) 0.5f * acf[lag * 2] else 0f
            val score = harmonic * prior
            if (score > bestScore) { bestScore = score; bestLag = lag }
        }
        if (bestLag < 0) return Pair(0f, 0f)
        val strength = clamp01(acf[bestLag] / acf[0])
        var refined = bestLag.toFloat()
        if (bestLag > lagMin && bestLag < lagMax) {
            val a = acf[bestLag - 1]
            val c = acf[bestLag]
            val d = acf[bestLag + 1]
            val denom = a - 2f * c + d
            if (abs(denom) > 1e-9f) refined += (0.5f * (a - d) / denom).coerceIn(-0.5f, 0.5f)
        }
        return Pair(fps * 60f / refined, strength)
    }

    private fun percentile(sorted: List<Float>, p: Float): Float {
        val index = (sorted.size - 1) * p
        val lo = index.toInt()
        val hi = min(sorted.size - 1, lo + 1)
        val frac = index - lo
        return sorted[lo] * (1f - frac) + sorted[hi] * frac
    }
    private fun toDb(linear: Float): Float = 20f * log10(max(linear, 1e-6f))
    private fun clamp01(v: Float): Float = if (v < 0f) 0f else if (v > 1f) 1f else v

    internal class Fft(private val n: Int) {
        private val cosT = FloatArray(n / 2)
        private val sinT = FloatArray(n / 2)
        private val rev = IntArray(n)
        init {
            for (i in 0 until n / 2) {
                val angle = -2.0 * PI * i / n
                cosT[i] = cos(angle).toFloat()
                sinT[i] = sin(angle).toFloat()
            }
            var bits = 0
            while ((1 shl bits) < n) bits++
            for (i in 0 until n) {
                var x = i
                var r = 0
                for (bit in 0 until bits) { r = (r shl 1) or (x and 1); x = x shr 1 }
                rev[i] = r
            }
        }
        fun transform(re: FloatArray, im: FloatArray) {
            for (i in 0 until n) {
                val j = rev[i]
                if (j > i) {
                    val tr = re[i]; re[i] = re[j]; re[j] = tr
                    val ti = im[i]; im[i] = im[j]; im[j] = ti
                }
            }
            var len = 2
            while (len <= n) {
                val half = len / 2
                val step = n / len
                var i = 0
                while (i < n) {
                    var k = 0
                    for (j in i until i + half) {
                        val wr = cosT[k]
                        val wi = sinT[k]
                        val xr = re[j + half] * wr - im[j + half] * wi
                        val xi = re[j + half] * wi + im[j + half] * wr
                        re[j + half] = re[j] - xr
                        im[j + half] = im[j] - xi
                        re[j] += xr
                        im[j] += xi
                        k += step
                    }
                    i += len
                }
                len = len shl 1
            }
        }
    }
}
