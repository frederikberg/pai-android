package com.frederikberg.pai.kit.nav

import com.frederikberg.pai.contract.Blocker
import com.frederikberg.pai.contract.BlockerKind
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemState
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class WaitingThingTest {
    private val now = Instant.parse("2026-12-25T09:00:00Z")
    private val question = OpenItem(id = "q", title = "Ohne Soja?", blocks = true)
    private val asks =
        Session(
            id = "s",
            sessionType = "home",
            status = SessionStatus.Active,
            title = "Fotos",
            displayState = DisplayState.Blocked,
        )

    private fun ring(
        id: String,
        minutes: Long,
    ) = WaitingThing.Ring(id, id, now.plusSeconds(minutes * 60))

    private fun late(
        id: Int,
        day: Int,
    ) = WaitingThing.Late(id, "Todo $id", LocalDate.of(2026, 12, day), others = 0)

    private fun first(
        questions: List<OpenItem> = emptyList(),
        sessions: List<Session> = emptyList(),
        rings: List<WaitingThing.Ring> = emptyList(),
        late: List<WaitingThing.Late> = emptyList(),
    ) = WaitingThing.first(questions, sessions, rings, late, now)?.key

    @Test
    fun whatHoldsPaiUpComesBeforeTheClockAndTheClockBeforeWhatIsLate() {
        val rings = listOf(ring("cake", 44))
        val late = listOf(late(3, 24))
        assertEquals("question-q", first(listOf(question), listOf(asks), rings, late))
        assertEquals("session-s", first(sessions = listOf(asks), rings = rings, late = late))
        assertEquals("alarm-cake", first(rings = rings, late = late))
        assertEquals(late(3, 24).key, first(late = late))
    }

    @Test
    fun whatCanWaitIsNotShown() {
        val open = question.copy(blocks = false)
        val answered = question.copy(state = OpenItemState.Answered)
        assertNull(first(listOf(open, answered), listOf(asks.copy(displayState = DisplayState.Done))))
        assertNull(first(sessions = listOf(asks.copy(blocker = Blocker(BlockerKind.LoginRequired, "Signed out")))))
        assertNull(
            "rang already, or rings in the evening",
            first(rings = listOf(ring("past", -1), ring("evening", 600))),
        )
    }

    @Test
    fun aHiddenSessionDoesNotWaitOnHome() {
        val hidden = asks.copy(id = "h", hiddenAt = "2026-12-01T09:00:00+00:00")
        assertNull(first(sessions = listOf(hidden)))
        assertEquals("session-s", first(sessions = listOf(hidden, asks)))
    }

    @Test
    fun theLongestLateStandsForAll() {
        val thing = WaitingThing.first(emptyList(), emptyList(), emptyList(), listOf(late(1, 24), late(2, 22)), now)
        assertEquals(late(2, 22).copy(others = 1), thing)
    }
}
