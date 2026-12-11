package com.frederikberg.pai.kit.sessions

import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.contract.SessionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionActionRulesTest {
    private val open = session("open")
    private val closed = session("closed", state = SessionState.Closed, display = DisplayState.Closed)

    @Test
    fun anOpenSessionIsClosedAndACompactableOneCanBeCompactedFirst() {
        assertTrue(SessionActionRules.canClose(open))
        assertTrue(SessionActionRules.canCompactAndClose(open))
        assertFalse(SessionActionRules.canResume(open))
        assertFalse(SessionActionRules.canClose(closed))
        assertFalse(SessionActionRules.canCompactAndClose(closed))
    }

    @Test
    fun aNoMemorySessionIsEndedByCloseAndDeleteOnlyAndNeverCompacted() {
        val ephemeral = session("e", noMemory = true)

        assertTrue(SessionActionRules.closeDeletes(ephemeral))
        assertFalse(SessionActionRules.canDelete(ephemeral))
        assertFalse(SessionActionRules.canCompactAndClose(ephemeral))
        val ended = ephemeral.copy(state = SessionState.Closed)
        assertTrue("once closed it can be deleted like any other", SessionActionRules.canDelete(ended))
    }

    @Test
    fun aClosedSessionWithAConversationOfItsOwnCanBeResumedOtherwiseNot() {
        assertTrue(SessionActionRules.canResume(closed))
        assertTrue("never driven by PAI", SessionActionRules.canResume(closed.copy(state = null)))
        val ephemeral = closed.copy(noMemory = true)
        assertFalse("a no-memory session that closed on purpose is gone", SessionActionRules.canResume(ephemeral))
        val crashed = ephemeral.copy(closedUnexpectedly = true)
        assertTrue("one that crashed is still resumable", SessionActionRules.canResume(crashed))
        assertFalse(SessionActionRules.canResume(closed.copy(kind = SessionKind.Computer)))
        assertFalse(SessionActionRules.canResume(closed.copy(transferredToSessionId = "other")))
        assertEquals(false, SessionActionRules.canResume(closed.copy(kind = SessionKind.Ultrafast)))
    }
}
