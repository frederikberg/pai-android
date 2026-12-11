package com.frederikberg.pai.kit.transcript

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptWindowTest {
    private fun ids(window: TranscriptWindow) = window.messages.map { it.id }

    private fun page(range: LongRange) = range.map { user(it) }

    @Test
    fun anOlderPageReadAgainstAMovedCursorAddsNothingTwice() {
        val window = TranscriptWindow.opened(page(11L..20L), pageSize = 10)
        val joined = window.withOlder(page(5L..12L), pageSize = 10)

        assertEquals((5L..20L).toList(), ids(joined))
        assertFalse(joined.hasOlder)
    }

    @Test
    fun aWindowWithoutTheLiveEdgeCountsArrivalsWithoutAppendingThem() {
        val window = TranscriptWindow.around(page(1L..10L), aroundId = 5, pageSize = 10)
        assertTrue(window.hasNewer)

        val (next, added) = window.arrived(page(50L..51L))

        assertEquals(2, added)
        assertEquals((1L..10L).toList(), ids(next))
    }

    @Test
    fun aLocatedPageNextToTheWindowIsFoldedInAndOneFarAwayReplacesIt() {
        val window = TranscriptWindow(page(40L..60L), hasOlder = true)

        val near = window.located(page(30L..45L), aroundId = 38, pageSize = 20)
        assertEquals((30L..60L).toList(), ids(near))
        assertFalse("the newest end is still the live edge", near.hasNewer)

        val far = window.located(page(1L..10L), aroundId = 5, pageSize = 10)
        assertEquals((1L..10L).toList(), ids(far))
        assertTrue(far.hasNewer)
    }

    @Test
    fun aNewerPageThatComesBackShortReachesTheLiveEdge() {
        val window = TranscriptWindow(page(1L..10L), hasNewer = true)
        val joined = window.withNewer(page(11L..14L), pageSize = 10)

        assertEquals((1L..14L).toList(), ids(joined))
        assertFalse(joined.hasNewer)
        assertEquals(1, joined.arrived(page(15L..15L)).second)
        assertEquals(15L, joined.arrived(page(15L..15L)).first.newestId)
    }
}
