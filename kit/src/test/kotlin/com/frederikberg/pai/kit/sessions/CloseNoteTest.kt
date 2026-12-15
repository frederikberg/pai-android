package com.frederikberg.pai.kit.sessions

import com.frederikberg.pai.contract.SessionState
import com.frederikberg.pai.contract.SessionStatus
import com.frederikberg.pai.contract.SseStatusEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class CloseNoteTest {
    private val at = "2026-12-15T14:12:00+00:00"
    private val closed = session("c", state = SessionState.Closed)

    @Test
    fun anOpenSessionSaysNothingEvenWhileItsRowStillCarriesTheLastClose() {
        assertNull(CloseNote.of(session("o").copy(closedAt = at, closeReason = "idle")))
    }

    @Test
    fun aCloseNobodyRecordedSaysNothing() {
        assertNull(CloseNote.of(closed))
    }

    @Test
    fun aReasonAndATimeAreKeptAndAnUnknownReasonStaysAString() {
        val note = CloseNote.of(closed.copy(closedAt = at, closeReason = "from_a_newer_server"))

        assertEquals(CloseNote("from_a_newer_server", Instant.parse("2026-12-15T14:12:00Z")), note)
        assertEquals(CloseNote("idle", null), CloseNote.of(closed.copy(closeReason = "idle")))
        assertNull(CloseNote.of(closed.copy(closedAt = at))?.reason)
        assertNull("an unreadable time is no time", CloseNote.of(closed.copy(closedAt = "yesterday"))?.at)
    }

    @Test
    fun aStatusEventCarriesTheCloseAndAnEventWithoutItKeepsWhatTheRowHas() {
        val held = closed.copy(closedAt = at, closeReason = "idle")
        val moved =
            SessionRows.withStatus(
                held,
                SseStatusEvent(
                    status = SessionStatus.Active,
                    closedAt = "2026-12-16T08:00:00+00:00",
                    closeReason = "user",
                ),
            )
        assertEquals("user", moved.closeReason)
        assertEquals("2026-12-16T08:00:00+00:00", moved.closedAt)

        val same = SessionRows.withStatus(held, SseStatusEvent(status = SessionStatus.Active))
        assertEquals("idle", same.closeReason)
    }
}
