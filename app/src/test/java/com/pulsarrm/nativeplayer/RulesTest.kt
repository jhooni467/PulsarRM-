package com.pulsarrm.nativeplayer

import kotlin.random.Random
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    @Test fun nativeIsTheDefaultAndExplicitChoicesAreKept() {
        assertTrue(initialPlayerStyle(null, false, false) == "native")
        assertTrue(initialPlayerStyle("immersive", false, false) == "native") // lo puso la 0.11.0
        assertTrue(initialPlayerStyle("immersive", true, false) == "immersive")
        assertTrue(initialPlayerStyle("immersive", false, true) == "immersive")
        assertTrue(initialPlayerStyle("original", false, false) == "original")
        assertTrue(initialPlayerStyle("otro", false, false) == "native")
    }

    @Test fun shuffleStartsAtTheCurrentSongAndUsesEveryTrackOnce() {
        repeat(200) { seed ->
            val order = shuffleStartingAt(12, 7, Random(seed))
            assertTrue(order.first() == 7 && order.sorted() == (0..11).toList())
        }
        assertTrue(shuffleStartingAt(0, 0, Random(1)).isEmpty())
        assertTrue(shuffleStartingAt(1, 5, Random(1)).toList() == listOf(0))
    }

    @Test fun christmasSeason() {
        assertTrue(isChristmasSeason(12, 1) && isChristmasSeason(12, 31) && isChristmasSeason(1, 6))
        assertTrue(!isChristmasSeason(11, 30) && !isChristmasSeason(1, 7))
    }

    @Test fun collaborationsAreSplitWithoutBreakingRealNames() {
        val solo = setOf("doja cat", "sza", "bad bunny")
        fun show(raw: String) = ArtistNames.display(raw, solo)
        assertTrue(show("Doja Cat feat. SZA") == "Doja Cat, SZA")
        assertTrue(show("Doja Cat (ft. SZA)") == "Doja Cat, SZA")
        assertTrue(show("Doja Cat & SZA") == "Doja Cat, SZA")
        assertTrue(show("Bad Bunny y Jhayco") == "Bad Bunny, Jhayco")
        assertTrue(show("A x B") == "A, B")
        assertTrue(show("AC/DC") == "AC/DC")
        assertTrue(show("Earth, Wind & Fire") == "Earth, Wind & Fire")
        assertTrue(show("Simon & Garfunkel") == "Simon & Garfunkel")
        assertTrue(show("Desconocidos & Compañía") == "Desconocidos & Compañía")
        assertTrue(show("The xx") == "The xx")
    }

    @Test fun missingArtworkIsRetriedBeforeGivingUp() {
        val memory = RetryMemory(retryAfterMs = 10, maxAttempts = 3)
        memory.add(1, 0)
        assertTrue(memory.isMissing(1, 5) && !memory.isMissing(1, 20))
        memory.add(1, 20); memory.add(1, 40)
        assertTrue(memory.isMissing(1, 10_000))
        memory.forget(1)
        assertTrue(!memory.isMissing(1, 10_000))
    }

    @Test fun ghostSecondsAreSkippedOnlyWhenThereAreSome() {
        fun frames(ghost: Int, total: Int) = (0 until total).map { i ->
            VideoSample(i * 33_333L, if (i == 0) 40_000 else if (i < ghost) 60 else 4_000, i == 0)
        }
        val skipped = VideoTiming.window(frames(90, 600), 20_000_000, 20_000_000)
        assertTrue(skipped.startUs == 90 * 33_333L && skipped.endUs == null)
        assertTrue(VideoTiming.window(frames(1, 600), 20_000_000, 20_000_000).isWholeFile)
        assertTrue(VideoTiming.window(frames(590, 600), 20_000_000, 20_000_000).isWholeFile) // quieto a propósito
        assertTrue(VideoTiming.window(frames(1, 100), 3_000_000, 9_000_000).endUs == 3_000_000L) // audio más largo
    }
}
