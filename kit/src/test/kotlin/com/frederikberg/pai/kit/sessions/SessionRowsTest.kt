package com.frederikberg.pai.kit.sessions

import com.frederikberg.pai.contract.ActivityCounts
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.contract.SessionState
import com.frederikberg.pai.contract.SessionStatus
import com.frederikberg.pai.contract.SseStatusEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionRowsTest {
    @Test
    fun theDotFollowsTheServersDisplayStateAndAnythingElseReadsClosed() {
        assertEquals(Dot.Working, SessionRows.dot(session("a", display = DisplayState.Working)))
        assertEquals(Dot.Blocked, SessionRows.dot(session("a", display = DisplayState.Blocked)))
        assertEquals(Dot.Closed, SessionRows.dot(session("a", display = null)))
        val predating = session("a", display = DisplayState("asleep"))
        assertEquals("a value this build predates", Dot.Closed, SessionRows.dot(predating))
        assertTrue(SessionRows.hasGreyDot(session("a", display = null)))
        assertFalse(SessionRows.hasGreyDot(session("a", display = DisplayState.Done)))
    }

    @Test
    fun theTitleIsTheNameThenTheFirstMessageThenTheFolderBehindTheProject() {
        assertEquals("Own name", SessionRows.title(session("a", title = "Own name")))
        assertEquals("Hello", SessionRows.title(session("a", title = null).copy(initialMessage = "Hello")))
        assertEquals("pai", SessionRows.title(session("a", title = null).copy(workingDir = "/home/x/pai/")))
        assertEquals("proj : Own name", SessionRows.title(session("a", title = "Own name").copy(projectName = "proj")))
        assertNull(SessionRows.title(session("a", title = null)))
        assertEquals("proj", SessionRows.title(session("a", title = null).copy(projectName = "proj")))
    }

    @Test
    fun aLongFirstMessageIsCutAtFortyCharactersAndSaysSo() {
        val long = "x".repeat(60)

        assertEquals("x".repeat(40) + "...", SessionRows.title(session("a", title = null).copy(initialMessage = long)))
    }

    @Test
    fun aDictationMarkerIsNotPartOfTheTitleOrThePreview() {
        val dictated = session("a", title = null).copy(initialMessage = "stt-rec: hello world")
        assertEquals("hello world", SessionRows.ownTitle(dictated))
        // The preview matches the title, so the row does not show it twice.
        assertNull(SessionRows.preview(dictated))
        val titled = session("a", title = "Greetings").copy(initialMessage = "stt-rec: hello world")
        assertEquals("hello world", SessionRows.preview(titled))
        val midSentence = session("a", title = "Greetings").copy(initialMessage = "foo stt-rec: bar")
        assertEquals("foo bar", SessionRows.preview(midSentence))
    }

    @Test
    fun aFirstMessageOfOnlyAMarkerLeavesTheFolderToNameTheSession() {
        val onlyMarker = session("a", title = null).copy(initialMessage = "stt-rec: ")
        assertEquals("pai", SessionRows.ownTitle(onlyMarker.copy(workingDir = "/home/x/pai/")))
        assertNull(SessionRows.ownTitle(onlyMarker))
    }

    @Test
    fun aTitleFromAFirstMessageIsTrimmed() {
        val spaceBeforeMarker = session("a", title = null).copy(initialMessage = " stt-rec: hello")
        assertEquals("hello", SessionRows.ownTitle(spaceBeforeMarker))
        val spaceAfterMarker = session("a", title = null).copy(initialMessage = "stt-rec:  hello")
        assertEquals("hello", SessionRows.ownTitle(spaceAfterMarker))
    }

    @Test
    fun tokensReadAsThousandsAndMillions() {
        assertNull(SessionRows.tokens(0))
        assertEquals("999", SessionRows.tokens(999))
        assertEquals("18k", SessionRows.tokens(18_400))
        assertEquals("1.4m", SessionRows.tokens(1_400_000))
    }

    @Test
    fun aSubagentAndASupervisorAreNeverRows() {
        assertTrue(SessionRows.isListed(session("a")))
        assertTrue(SessionRows.isListed(session("a", kind = SessionKind.Computer)))
        assertTrue(SessionRows.isListed(session("a", kind = SessionKind("somethingnew"))))
        assertFalse(SessionRows.isListed(session("a", kind = SessionKind.Subagent)))
        assertFalse(SessionRows.isListed(session("a", kind = SessionKind.Supervisor)))
    }

    @Test
    fun aHiddenSessionWaitsNowhere() {
        val blocked = session("a", display = DisplayState.Blocked)
        val hidden = blocked.copy(id = "b", hiddenAt = "2026-12-01T09:00:00+00:00")
        assertTrue(SessionRows.isHidden(hidden))
        assertFalse(SessionRows.isHidden(blocked))
        assertEquals(1, SessionRows.waitingCount(listOf(blocked, hidden)))
        assertEquals(0, SessionRows.waitingCount(listOf(hidden)))
    }

    @Test
    fun aStatusEventMovesTheDotAndCountsAndNothingElse() {
        val held = session("a", title = "keep", display = DisplayState.Working).copy(sessionTokens = 5)
        val event =
            SseStatusEvent(
                status = SessionStatus.Active,
                state = SessionState.Blocked,
                displayState = DisplayState.Blocked,
                activityCounts = ActivityCounts(agents = 2, tasks = 0),
            )

        val updated = SessionRows.withStatus(held, event)

        assertEquals(DisplayState.Blocked, updated.displayState)
        assertEquals(SessionState.Blocked, updated.state)
        assertEquals(2, updated.activityCounts?.agents)
        assertEquals("keep", updated.title)
        assertEquals(5L, updated.sessionTokens)
        assertEquals(held.lastActivityAt, updated.lastActivityAt)
    }

    @Test
    fun aSingleSessionAnswerKeepsTheProjectAndPhaseNamesTheListRead() {
        val held = session("a").copy(projectName = "proj", phaseName = "phase")
        val answer = session("a", title = "renamed")

        val merged = SessionRows.answeredOver(held, answer)

        assertEquals("renamed", merged.title)
        assertEquals("proj", merged.projectName)
        assertEquals("phase", merged.phaseName)
    }

    @Test
    fun aConfirmedCloseLeavesTheRowClosedAndUnblocked() {
        val closed = SessionRows.closed(session("a", display = DisplayState.Working))

        assertEquals(SessionState.Closed, closed.state)
        assertEquals(DisplayState.Closed, closed.displayState)
        assertNull(closed.blocker)
    }
}
