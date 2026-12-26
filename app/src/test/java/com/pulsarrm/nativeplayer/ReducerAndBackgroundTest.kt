package com.pulsarrm.nativeplayer

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertTrue
import org.junit.Test

class ReducerAndBackgroundTest {
    private fun floats(samples: FloatArray): ByteBuffer {
        val buffer = ByteBuffer.allocate(samples.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach { buffer.putFloat(it) }
        buffer.flip()
        return buffer
    }

    @Test fun streamingReducerMatchesTheOldDecimationForAnyChunkSize() {
        for (rate in intArrayOf(44_100, 48_000, 96_000, 32_000, 16_000)) {
            val input = FloatArray(rate * 2) { sin(it * 0.013).toFloat() * 0.5f }
            val expected = AudioFeatures.decimate(input, rate)
            val reducer = MonoReducer(rate, 30)
            var at = 0
            while (at < input.size) {
                val end = minOf(at + 1_152, input.size)
                reducer.add(floats(input.copyOfRange(at, end)), 1, true)
                at = end
            }
            val actual = reducer.result()!!.samples
            assertTrue("$rate: ${actual.size} != ${expected.size}", abs(actual.size - expected.size) <= 1)
            for (i in 0 until minOf(actual.size, expected.size)) assertTrue("$rate en $i", abs(actual[i] - expected[i]) < 1e-5f)
        }
    }

    @Test fun reducerMixesStereo16BitAndStopsWhenFull() {
        val buffer = ByteBuffer.allocate(22_050 * 3 * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(22_050 * 3) { buffer.putShort(8_192); buffer.putShort(24_576.toShort()) }
        buffer.flip()
        val reducer = MonoReducer(22_050, 2)
        reducer.add(buffer, 2, false)
        assertTrue(reducer.full)
        val out = reducer.result()!!
        assertTrue(out.samples.size == 44_100 && abs(out.samples[100] - 0.5f) < 1e-4f)
    }

    @Test fun backgroundsStayInRangeAndNeedTheirFile() {
        val wild = PlaylistBackground(BackgroundKind.GRADIENT, zoom = 99f, x = -7f, blur = Float.NaN, dim = 3f, opacity = 0f).sanitized()
        assertTrue(wild.zoom == 4f && wild.x == -1f && wild.blur == 0f && wild.dim == 0.85f && wild.opacity == 0.1f)
        assertTrue(PlaylistBackground(BackgroundKind.VIDEO).sanitized().kind == BackgroundKind.DEFAULT)
        assertTrue(PlaylistBackground(BackgroundKind.IMAGE, media = "a.img").sanitized().kind == BackgroundKind.IMAGE)
    }

    @Test fun eachPlaylistKeepsItsOwnBackground() {
        val red = UserPlaylist("a", "A", background = PlaylistBackground(BackgroundKind.COLOR, color = 0xFFFF0000))
        val other = UserPlaylist("b", "B")
        assertTrue(Playlists.add(red, listOf(1L)).background == red.background)
        assertTrue(other.background.kind == BackgroundKind.DEFAULT)
    }
}
