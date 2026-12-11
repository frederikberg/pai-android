package com.frederikberg.pai.kit.transcript

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class ReadPositionsTest {
    private val earlier = Instant.parse("2026-11-20T09:00:00Z")
    private val later = Instant.parse("2026-11-20T10:00:00Z")

    @Test
    fun aPositionSavedElsewhereAfterThisPhonesOwnSaveWins() {
        val positions = ReadPositions()
        positions.beginVisit(SESSION)
        positions.finishLanding(SESSION)
        positions.record(SESSION, ReadAnchor(RowPosition(5, 0)))
        positions.saved(SESSION, earlier)

        assertEquals(5L, positions.seed(SESSION, PersistedReadPosition(9, 0, false, earlier))?.top?.messageId)
        assertEquals(9L, positions.seed(SESSION, PersistedReadPosition(9, 0, false, later))?.top?.messageId)
    }

    @Test
    fun aVisitThatOnlyLookedSavesNothing() {
        val positions = ReadPositions()
        positions.seed(SESSION, PersistedReadPosition(9, 0, false, later))
        positions.beginVisit(SESSION)
        positions.record(SESSION, ReadAnchor(RowPosition(1, 0)))
        positions.finishLanding(SESSION)

        assertNull(positions.takePendingSave(SESSION))
        assertEquals(9L, positions.anchor(SESSION)?.top?.messageId)
    }

    @Test
    fun theEndOfAWindowThatDoesNotReachTheLiveEdgeIsNotSavedAsTheEnd() {
        val anchor = ReadAnchor(RowPosition(5, -20), lastSeen = RowPosition(8, 400))
        assertEquals(ReadPositionPayload(8, 400, atBottom = true), anchor.payload(hasNewer = false))
        assertEquals(ReadPositionPayload(5, -20, atBottom = false), anchor.payload(hasNewer = true))
    }

    @Test
    fun aPositionLeftAtTheEndLandsOnTheLastMessageSeenOnlyWhenSomethingArrivedSince() {
        val anchor = ReadAnchor(RowPosition(5, 0), lastSeen = RowPosition(8, 0))
        assertEquals(LandingTarget.LastSeen(8), LandingTarget.of(anchor, listOf(5L, 8L, 9L)))
        assertEquals(LandingTarget.End, LandingTarget.of(anchor, listOf(5L, 8L)))
        assertEquals(LandingTarget.End, LandingTarget.of(ReadAnchor(RowPosition(3, 0)), listOf(5L, 8L)))
    }
}
