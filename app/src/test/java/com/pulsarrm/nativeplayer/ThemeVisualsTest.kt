package com.pulsarrm.nativeplayer

import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeVisualsTest {
    private fun luminance(argb: Long): Double {
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    private fun contrast(a: Long, b: Long): Double {
        val (x, y) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (x + 0.05) / (y + 0.05)
    }

    @Test fun everySelectableThemeHasItsOwnLook() {
        assertTrue(themeVisuals.map { it.id } == listOf("pulsar", "ocean", "sunset", "forest", "rose", "crimson", "gold", "gray", "mono", "chroma"))
        assertTrue(themeVisuals.map { it.dark }.distinct().size == themeVisuals.size)
    }

    @Test fun textStaysReadableOnEveryGradientStop() {
        for (theme in themeVisuals) {
            for (stop in theme.dark) assertTrue("${theme.id} oscuro", contrast(stop, 0xFF9D9DA8) >= 4.5)
            for (stop in theme.light) assertTrue("${theme.id} claro", contrast(stop, 0xFF66666F) >= 4.5)
        }
    }
}
