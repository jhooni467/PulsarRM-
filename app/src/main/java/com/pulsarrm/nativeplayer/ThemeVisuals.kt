package com.pulsarrm.nativeplayer

/** Identidad visual de cada tema de color: degradado (oscuro y claro) y colores de sus luces. ARGB, sin dependencias. */
data class ThemeVisual(val id: String, val dark: List<Long>, val light: List<Long>, val glow: Long, val glow2: Long)

val themeVisuals: List<ThemeVisual> = listOf(
    ThemeVisual("pulsar", listOf(0xFF1C1340, 0xFF0D0E22, 0xFF080B16), listOf(0xFFEAE3FF, 0xFFF6F4FF, 0xFFFFFFFF), 0xFFA18AFF, 0xFF6AD0FF),
    ThemeVisual("ocean", listOf(0xFF0B2E44, 0xFF0A1D2B, 0xFF071218), listOf(0xFFD8F1FB, 0xFFEFF9FD, 0xFFFFFFFF), 0xFF3DC8FF, 0xFF1FE0C0),
    ThemeVisual("sunset", listOf(0xFF421822, 0xFF2A130F, 0xFF180C09), listOf(0xFFFFE2CF, 0xFFFFF2E8, 0xFFFFFFFF), 0xFFFF8A4C, 0xFFFFC857),
    ThemeVisual("forest", listOf(0xFF103320, 0xFF0B2216, 0xFF08160F), listOf(0xFFDCF4E2, 0xFFF0FAF2, 0xFFFFFFFF), 0xFF4ADE80, 0xFFC9E26B),
    ThemeVisual("rose", listOf(0xFF3A1229, 0xFF240C1A, 0xFF180911), listOf(0xFFFFE0EE, 0xFFFFF1F7, 0xFFFFFFFF), 0xFFFF6FB5, 0xFFFFC1DC),
    ThemeVisual("crimson", listOf(0xFF400A12, 0xFF24090D, 0xFF150708), listOf(0xFFFFDFE2, 0xFFFFF1F2, 0xFFFFFFFF), 0xFFFF4D5E, 0xFFFF8A5C),
    ThemeVisual("gold", listOf(0xFF332608, 0xFF231B08, 0xFF171308), listOf(0xFFFFEFC2, 0xFFFFF9E6, 0xFFFFFFFF), 0xFFF5C542, 0xFFFFE9A3)
)

fun themeVisual(id: String): ThemeVisual = themeVisuals.firstOrNull { it.id == id } ?: themeVisuals.first()
