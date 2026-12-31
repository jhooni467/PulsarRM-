package com.pulsarrm.nativeplayer

import org.junit.Assert.assertTrue
import org.junit.Test

class LyricRulesTest {
    @Test fun eachStyleKeepsItsOwnLyricLook() {
        val prefs = HashMap<String, Any>()
        fun switch(from: String, to: String) { prefs.putAll(swapLyricProfile(prefs, from, to)) }
        switch("native", "original")                 // Original empieza como Native
        prefs["lyric_size"] = "large"                // se cambia en Original
        switch("original", "native")
        assertTrue(prefs["lyric_size"] == "medium")  // Native no se ha tocado
        prefs["lyrics_view"] = "letters"
        switch("native", "original")
        assertTrue(prefs["lyric_size"] == "large" && prefs["lyrics_view"] == "sync")
    }

    @Test fun lettersRiseInOrderInsideTheLine() {
        val line = letterStarts(10, 1_000, 5_000, emptyList(), emptyList())
        assertTrue(line.first() == 1_000L && line.last() < 5_000L && (1 until 10).all { line[it] > line[it - 1] })
        val words = letterStarts(9, 0, 4_000, listOf(0..3, 5..8), listOf(0L to 400L, 2_000L to 2_800L))
        assertTrue(words[0] == 0L && words[3] == 300L && words[5] == 2_000L && words[8] == 2_600L)
        assertTrue((1 until 9).all { words[it] >= words[it - 1] })
    }
}
