package com.frederikberg.pai.kit.sessions

import com.frederikberg.pai.contract.DisplayState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionOrderTest {
    private val order = SessionOrder()

    private fun ids(rows: List<com.frederikberg.pai.contract.Session>) = rows.sortedWith(order.comparator).map { it.id }

    @Test
    fun newestActivityFirstAndPinnedAboveInTheOrderTheyWerePinned() {
        val rows =
            listOf(
                session("old", activity = "2026-11-01T00:00:00+00:00"),
                session("new", activity = "2026-11-20T00:00:00+00:00"),
                session("pin-late", activity = "2026-10-01T00:00:00+00:00", pinnedAt = "2026-11-12T00:00:00+00:00"),
                session("pin-early", activity = "2026-09-01T00:00:00+00:00", pinnedAt = "2026-11-10T00:00:00+00:00"),
            )
        order.placeFresh(rows)

        assertEquals(listOf("pin-early", "pin-late", "new", "old"), ids(rows))
    }

    @Test
    fun whatWaitsForThePersonGoesToTheTopOnlyWithTheNextPlacement() {
        val pinned = session("pin", pinnedAt = "2026-11-10T00:00:00+00:00")
        val old = session("old", activity = "2026-11-01T00:00:00+00:00")
        order.placeFresh(listOf(pinned, old))
        val asks = old.copy(displayState = DisplayState.Blocked)

        assertEquals("held where it is", listOf("pin", "old"), ids(listOf(pinned, asks)))
        assertTrue(order.isMisplaced(asks))
        order.place(listOf(pinned, asks))
        assertEquals(listOf("old", "pin"), ids(listOf(pinned, asks)))
    }

    @Test
    fun aRowKeepsItsPlaceWhenItsContentMovesUntilThePlacementIsRenewed() {
        val a = session("a", activity = "2026-11-01T00:00:00+00:00")
        val b = session("b", activity = "2026-11-02T00:00:00+00:00")
        order.placeFresh(listOf(a, b))
        val busy = a.copy(lastActivityAt = "2026-11-25T00:00:00+00:00")

        assertEquals("content moved, place held", listOf("b", "a"), ids(listOf(busy, b)))
        assertTrue(order.isMisplaced(busy))

        order.place(listOf(busy, b))

        assertEquals(listOf("a", "b"), ids(listOf(busy, b)))
        assertFalse(order.isMisplaced(busy))
    }

    @Test
    fun aRowThatArrivedOnASyncWaitsAtTheBottom() {
        val a = session("a", activity = "2026-11-01T00:00:00+00:00")
        order.placeFresh(listOf(a))
        val arrived = session("z", activity = "2026-11-30T00:00:00+00:00")
        order.placeLast("z")

        assertEquals(listOf("a", "z"), ids(listOf(a, arrived)))
    }
}
