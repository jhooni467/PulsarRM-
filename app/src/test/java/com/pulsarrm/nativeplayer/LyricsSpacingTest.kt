package com.pulsarrm.nativeplayer

import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresión de «Ho l a»: los fragmentos sincronizados nunca deben separar las letras de una palabra. */
class LyricsSpacingTest {
    private fun shown(lrc: String): List<String> = LyricsParser.parseDocument(lrc).lines.map { buildLineText(it).first }

    private fun check(expected: String, lrc: String) {
        val actual = shown(lrc)
        assertTrue("se esperaba «$expected» y se muestra $actual", actual.firstOrNull() == expected)
    }

    @Test fun letterTimedWordsStayTogether() =
        check("Hola mundo", "[00:01.00]<00:01.00>H<00:01.10>o<00:01.20>l<00:01.30>a <00:01.50>m<00:01.60>u<00:01.70>n<00:01.80>d<00:01.90>o")

    @Test fun syllableTimedWordsStayTogether() =
        check("Canción de amor", "[00:01.00]<00:01.00>Can<00:01.20>ción <00:01.50>de <00:01.70>a<00:01.90>mor")

    @Test fun spaceSentAsItsOwnFragmentIsKept() =
        check("Hola tú", "[00:01.00]<00:01.00>Ho<00:01.10>la<00:01.20> <00:01.30>tú")

    @Test fun wordTimedWithSpacesIsUnchanged() =
        check("¿Qué tal, señor?", "[00:01.00]<00:01.00>¿Qué <00:01.50>tal, <00:02.00>señor?")

    @Test fun wordTimedWithoutAnySpaceIsStillReadable() =
        check("Cuando llegue mañana", "[00:01.00]<00:01.00>Cuando<00:01.50>llegue<00:02.00>mañana")

    @Test fun unicodeAndApostrophesSurvive() =
        check("Don't stop — 愛してる 🎵", "[00:01.00]<00:01.00>Don't <00:01.30>stop <00:01.60>— <00:01.90>愛し<00:02.00>てる <00:02.30>🎵")

    @Test fun plainLineIsUntouched() = check("Hola, ¿cómo estás?", "[00:01.00]Hola, ¿cómo estás?")

    @Test fun rangesPointAtEachFragment() {
        val line = LyricsParser.parseDocument("[00:01.00]<00:01.00>Ho<00:01.10>la <00:01.30>sol").lines.first()
        val (text, ranges) = buildLineText(line)
        assertTrue(ranges.map { text.substring(it.first, it.last + 1) } == listOf("Ho", "la", "sol"))
    }
}
