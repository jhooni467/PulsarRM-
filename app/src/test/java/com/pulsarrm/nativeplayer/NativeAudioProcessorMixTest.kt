package com.pulsarrm.nativeplayer

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Mezclador de la Expansión estéreo y la Expansión Speaker (NativeAudioProcessor, float estéreo).
 * Comprueba que lo añadido nunca supera el techo, que los dos efectos solo tocan el lado (la suma mono no cambia) y que la Expansión Speaker abre la imagen.
 */
@UnstableApi
class NativeAudioProcessorMixTest {
    private val rate = 44_100

    @After
    fun restoreDefaults() {
        NativeAudioProcessing.update(false, false, 0f)
        NativeAudioProcessing.updateExpansion(false, 0.5f)
        NativeAudioProcessing.updateSpeaker(false, 0.6f, SpeakerMode.AUTO)
    }

    private fun process(left: FloatArray, right: FloatArray, expansion: Boolean, speaker: Boolean): Array<FloatArray> {
        NativeAudioProcessing.update(false, false, 0f)
        NativeAudioProcessing.updateExpansion(expansion, 1f)
        NativeAudioProcessing.updateSpeaker(speaker, 1f, SpeakerMode.ALWAYS)
        val processor = NativeAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_FLOAT))
        processor.flush()
        val outL = FloatArray(left.size)
        val outR = FloatArray(right.size)
        var written = 0
        while (written < left.size) {
            val frames = minOf(4_096, left.size - written)
            val input = ByteBuffer.allocateDirect(frames * 8).order(ByteOrder.nativeOrder())
            for (i in 0 until frames) { input.putFloat(left[written + i]); input.putFloat(right[written + i]) }
            input.flip()
            processor.queueInput(input)
            val output = processor.getOutput().order(ByteOrder.nativeOrder())
            for (i in 0 until frames) { outL[written + i] = output.getFloat(); outR[written + i] = output.getFloat() }
            written += frames
        }
        return arrayOf(outL, outR)
    }

    private fun mix(seconds: Int, peak: Float): Array<FloatArray> {
        val n = seconds * rate
        val l = FloatArray(n); val r = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / rate
            val centre = 0.5 * sin(2 * PI * 220 * t) + 0.3 * sin(2 * PI * 60 * t)
            val sideA = 0.3 * sin(2 * PI * 1_300 * t + 1.0)
            val sideB = 0.3 * sin(2 * PI * 2_100 * t + 2.0)
            l[i] = (centre + sideA).toFloat(); r[i] = (centre + sideB).toFloat()
        }
        val maxAbs = max(l.maxOf { abs(it) }, r.maxOf { abs(it) })
        for (i in 0 until n) { l[i] *= peak / maxAbs; r[i] *= peak / maxAbs }
        return arrayOf(l, r)
    }

    @Test
    fun nothingExceedsTheCeilingOrTheOriginalPeak() {
        val (l, r) = mix(4, 0.999f)
        val (oL, oR) = process(l, r, expansion = true, speaker = true)
        for (i in l.indices) {
            assertTrue(abs(oL[i]) <= max(abs(l[i]), 0.98f) + 1e-5f)
            assertTrue(abs(oR[i]) <= max(abs(r[i]), 0.98f) + 1e-5f)
        }
    }

    @Test
    fun expansionAloneKeepsMonoSumIntact() {
        val (l, r) = mix(4, 0.6f)
        val (oL, oR) = process(l, r, expansion = true, speaker = false)
        for (i in l.indices) assertEquals(l[i] + r[i], oL[i] + oR[i], 1e-5f)
    }

    @Test
    fun speakerAloneKeepsMonoSumIntact() {
        // La Expansión Speaker solo toca el lado: el centro y la suma L+R son idénticos a los originales.
        val (l, r) = mix(4, 0.6f)
        val (oL, oR) = process(l, r, expansion = false, speaker = true)
        for (i in l.indices) assertEquals(l[i] + r[i], oL[i] + oR[i], 1e-5f)
    }

    @Test
    fun bothEffectsTogetherKeepMonoSumShape() {
        // Con la ganancia lateral, si no hay margen se baja L y R a la vez: la suma mono solo puede atenuarse, nunca cambiar.
        val (l, r) = mix(4, 0.9f)
        val (oL, oR) = process(l, r, expansion = true, speaker = true)
        for (i in l.indices) {
            val before = l[i] + r[i]; val after = oL[i] + oR[i]
            assertTrue("suma mono amplificada en $i", kotlin.math.abs(after) <= kotlin.math.abs(before) + 1e-5f)
            assertTrue("suma mono invertida en $i", before * after >= -1e-6f)
        }
    }

    @Test
    fun speakerActuallyWidensTheImage() {
        // Centro con contenido en las mismas bandas que los lados (como en una mezcla real), lados más flojos.
        val n = 4 * rate
        val l = FloatArray(n); val r = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / rate
            val centre = 0.3 * sin(2 * PI * 220 * t) + 0.12 * sin(2 * PI * 1_400 * t) + 0.12 * sin(2 * PI * 2_300 * t) + 0.08 * sin(2 * PI * 5_000 * t)
            val sideA = 0.05 * sin(2 * PI * 1_300 * t + 1.0) + 0.04 * sin(2 * PI * 4_800 * t)
            val sideB = 0.05 * sin(2 * PI * 2_100 * t + 2.0) + 0.04 * sin(2 * PI * 5_300 * t)
            l[i] = (centre + sideA).toFloat(); r[i] = (centre - sideB).toFloat()
        }
        val (oL, oR) = process(l, r, expansion = false, speaker = true)
        var before = 0.0; var after = 0.0
        for (i in 2 * rate until l.size) {
            val s0 = (l[i] - r[i]) / 2.0; val s1 = (oL[i] - oR[i]) / 2.0
            before += s0 * s0; after += s1 * s1
        }
        assertTrue("el lado solo crece ${after / before}×", after > 1.5 * before)
    }

    @Test
    fun nonFiniteInputDoesNotPoisonTheOutput() {
        val (l, r) = mix(2, 0.5f)
        l[5_000] = Float.NaN; r[9_000] = Float.POSITIVE_INFINITY
        val (oL, oR) = process(l, r, expansion = true, speaker = true)
        assertTrue(oL.all { it.isFinite() } && oR.all { it.isFinite() })
    }
}
