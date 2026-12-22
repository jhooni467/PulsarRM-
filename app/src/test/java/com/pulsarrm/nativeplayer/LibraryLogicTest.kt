package com.pulsarrm.nativeplayer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryLogicTest {
    private fun stamp(size: Long, modified: Long) = LibraryLogic.FileStamp(size, modified)

    @Test fun onlyKnownDurationsUnderOneMinuteAreShort() {
        assertTrue(LibraryLogic.isShortTrack(1))
        assertTrue(LibraryLogic.isShortTrack(59_999))
        assertFalse(LibraryLogic.isShortTrack(60_000))
        assertFalse(LibraryLogic.isShortTrack(0)) // desconocida: no se oculta
        assertFalse(LibraryLogic.isShortTrack(-1))
    }

    @Test fun unchangedFolderReadsNothingAgain() {
        val files = mapOf("a" to stamp(1, 10), "b" to stamp(2, 20))
        val plan = LibraryLogic.plan(files, files)
        assertTrue(plan.read.isEmpty() && plan.removed.isEmpty() && plan.reuse == setOf("a", "b"))
    }

    @Test fun onlyNewAndModifiedFilesAreRead() {
        val plan = LibraryLogic.plan(
            mapOf("a" to stamp(1, 10), "b" to stamp(2, 20), "gone" to stamp(3, 30)),
            mapOf("a" to stamp(1, 10), "b" to stamp(2, 99), "new" to stamp(4, 40))
        )
        assertTrue(plan.reuse == setOf("a"))
        assertTrue(plan.read == setOf("b", "new"))
        assertTrue(plan.removed == setOf("gone"))
    }
}
