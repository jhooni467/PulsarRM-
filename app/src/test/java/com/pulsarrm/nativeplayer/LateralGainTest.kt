package com.pulsarrm.nativeplayer

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LateralGainTest {
    private val rate = 44_100

    /** Ganancia medida (dB) de cada canal para un lado sinusoidal de [hz]. */
    private fun gains(hz: Double, leftDb: Float, rightDb: Float): Pair<Double, Double> {
        val g = LateralGain().apply { configure(rate) }
        var input = 0.0; var left = 0.0; var right = 0.0
        for (i in 0 until rate * 2) {
            val s = 0.1 * sin(2 * PI * hz * i / rate)
            g.process(s, leftDb, rightDb)
            if (i >= rate) { input += s * s; left += g.left * g.left; right += g.right * g.right }
        }
        return 20 * log10(sqrt(left / input)) to 20 * log10(sqrt(right / input))
    }

    @Test fun displayedDecibelsAreTheRealOnes() {
        for (db in listOf(0f, 4.5f, 8f, 12f)) {
            val (l, r) = gains(3_000.0, db, db)
            assertEquals(db.toDouble(), l, 0.15)
            assertEquals(l, r, 1e-9)
        }
    }

    @Test fun channelsAreIndependentWhenUnlinked() {
        val (l, r) = gains(2_000.0, 12f, 0f)
        assertEquals(12.0, l, 0.2)
        assertEquals(0.0, r, 1e-6)
    }

    @Test fun bassStaysCentred() {
        assertTrue(gains(30.0, 12f, 12f).first < 3.0)
    }

    @Test fun headroomKeepsBothChannelsUnderTheCeilingWithoutChangingTheirRatio() {
        val g = LateralGain().apply { configure(rate) }
        val room = g.headroom(0.9f, 0.5f, 1.8f, -0.6f, 0.98f)
        assertTrue(1.8f * room <= 0.98f + 1e-6f && abs(-0.6f * room) <= 0.98f)
        assertEquals(1.0f, LateralGain().apply { configure(rate) }.headroom(0.2f, 0.2f, 0.4f, 0.1f, 0.98f), 0f)
    }
}
