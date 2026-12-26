@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.sessions

import com.frederikberg.pai.contract.ActivityCounts
import com.frederikberg.pai.contract.CloseResponse
import com.frederikberg.pai.contract.CloseStatus
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.ResumeResponse
import com.frederikberg.pai.contract.ResumeStatus
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.contract.SessionState
import com.frederikberg.pai.contract.SessionStatus
import com.frederikberg.pai.contract.SseStatusEvent
import com.frederikberg.pai.kit.api.SessionsPage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionListStoreTest {
    private val remote = FakeSessionsRemote()

    private fun TestScope.store(
        settings: SessionListSettings = InMemorySessionListSettings(),
        cache: SessionListCache? = null,
    ) = SessionListStore(remote, backgroundScope, settings, cache, clock = { START + testScheduler.currentTime })
        .also { it.start() }

    private fun SessionListStore.ids() = state.value.rows.map { it.id }

    private val a = session("a", activity = "2026-11-03T00:00:00+00:00")
    private val b = session("b", activity = "2026-11-02T00:00:00+00:00")
    private val c = session("c", activity = "2026-11-01T00:00:00+00:00")

    private companion object {
        const val START = 1_796_083_200_000L
        const val LATER = "2026-11-09T00:00:00+00:00"
    }

    @Test
    fun theFirstPageIsTheListAndAShownCopyComesFirstWhenOneIsKept() =
        runTest {
            remote.first = { _, _ -> SessionsPage(listOf(a, b), "next") }
            var written: List<Session>? = null
            val cache =
                object : SessionListCache {
                    override suspend fun read() = listOf(c)

                    override suspend fun write(rows: List<Session>) {
                        written = rows
                    }
                }
            val store = store(cache = cache)

            runCurrent()
            assertEquals("the page replaced the kept copy", listOf("a", "b"), store.ids())
            assertTrue(store.state.value.hasMore)
            assertEquals(SessionListPhase.Ready, store.state.value.phase)

            advanceTimeBy(2_000)
            assertEquals("the first page was kept for the next cold start", listOf("a", "b"), written?.map { it.id })
        }

    @Test
    fun aKeptCopyShowsWhileTheNetworkIsDownAndTheFailureIsSaid() =
        runTest {
            remote.first = { _, _ -> throw refused(503, "down") }
            val cache =
                object : SessionListCache {
                    override suspend fun read() = listOf(a)

                    override suspend fun write(rows: List<Session>) = Unit
                }
            val store = store(cache = cache)

            runCurrent()

            assertEquals(listOf("a"), store.ids())
            assertEquals(SessionListPhase.Ready, store.state.value.phase)
            assertEquals("down", store.state.value.refreshError)
        }

    @Test
    fun aFailedFirstLoadWithNothingKeptIsAFailureTheScreenCanRetry() =
        runTest {
            remote.first = { _, _ -> throw refused(503, "down") }
            val store = store()
            runCurrent()
            assertEquals(SessionListPhase.Failed("down"), store.state.value.phase)

            remote.first = { _, _ -> SessionsPage(listOf(a), null) }
            store.refresh()
            runCurrent()

            assertEquals(SessionListPhase.Ready, store.state.value.phase)
            assertEquals(listOf("a"), store.ids())
        }

    @Test
    fun morePagesAreAppendedBelowAndNeverTwice() =
        runTest {
            remote.first = { _, _ -> SessionsPage(listOf(a, b), "p2") }
            remote.next = { cursor, _, _ -> if (cursor == "p2") SessionsPage(listOf(b, c), null) else error(cursor) }
            val store = store()
            runCurrent()

            store.loadMore()
            runCurrent()

            assertEquals(listOf("a", "b", "c"), store.ids())
            assertEquals(false, store.state.value.hasMore)
        }

    @Test
    fun aChangeContentMovesAtOnceButItsPlaceWaitsForTheListToSettle() =
        runTest {
            remote.first = { _, _ -> SessionsPage(listOf(a, b, c), null) }
            val store = store()
            runCurrent()
            val busy = c.copy(lastActivityAt = LATER, updatedAt = LATER, title = "now busy")
            remote.changed = { _, _ -> listOf(busy) }

            remote.sync.tryEmit(Unit)
            runCurrent()

            assertEquals(
                "content follows the server",
                "now busy",
                store.state.value.rows
                    .first { it.id == "c" }
                    .title,
            )
            assertEquals("position held", listOf("a", "b", "c"), store.ids())

            advanceTimeBy(3_000)
            assertEquals("position renewed once the list was quiet", listOf("c", "a", "b"), store.ids())
        }

    @Test
    fun theOrderIsHeldWhileAFingerIsOnTheListOrItIsScrolledAwayFromTheTopAndRenewedOnRelease() =
        runTest {
            remote.first = { _, _ -> SessionsPage(listOf(a, b, c), null) }
            val store = store()
            runCurrent()
            remote.changed = { _, _ -> listOf(c.copy(lastActivityAt = LATER, updatedAt = LATER)) }
            store.setTouching(true)
            store.setAwayFromTop(true)

            remote.sync.tryEmit(Unit)
            runCurrent()
            advanceTimeBy(30_000)
            assertEquals("held for as long as it is in use", listOf("a", "b", "c"), store.ids())

            store.setTouching(false)
            advanceTimeBy(5_000)
            assertEquals("still scrolled away", listOf("a", "b", "c"), store.ids())

            store.setAwayFromTop(false)
            advanceTimeBy(5_000)
            assertEquals(listOf("c", "a", "b"), store.ids())
        }

    @Test
    fun aRowNewToTheListWaitsAtTheBottomUntilTheSettleAndADeletedOrSubagentRowIsDropped() =
        runTest {
            remote.first = { _, _ -> SessionsPage(listOf(a, b), null) }
            val store = store()
            runCurrent()
            val fresh = session("new", activity = "2026-11-10T00:00:00+00:00")
            val sub = session("sub", kind = SessionKind.Subagent, updated = "2026-11-10T00:00:01+00:00")
            val gone = b.copy(status = SessionStatus.Deleted, updatedAt = "2026-11-10T00:00:02+00:00")
            remote.changed = { _, _ -> listOf(fresh, sub, gone) }

            remote.sync.tryEmit(Unit)
            runCurrent()

            assertEquals(listOf("a", "new"), store.ids())
            advanceTimeBy(3_000)
            assertEquals(listOf("new", "a"), store.ids())
        }

    @Test
    fun anAnswerThatWasInFlightWhenSomethingNewerLandedDoesNotRollTheRowBack() =
        runTest {
            remote.first = { _, _ -> SessionsPage(listOf(a.copy(updatedAt = "2026-11-05T00:00:00+00:00")), null) }
            val store = store()
            runCurrent()
            remote.changed = { _, _ -> listOf(a.copy(title = "stale", updatedAt = "2026-11-04T00:00:00+00:00")) }

            remote.sync.tryEmit(Unit)
            runCurrent()

            assertEquals(
                "a",
                store.state.value.rows
                    .single()
                    .title,
            )
        }

    @Test
    fun theSyncStartsBeforeItsCursorSoARowThatCommittedLateIsStillSeen() =
        runTest {
            remote.first = { _, _ -> SessionsPage(listOf(a.copy(updatedAt = "2026-11-05T00:00:10+00:00")), null) }
            store()
            runCurrent()

            remote.sync.tryEmit(Unit)
            runCurrent()

            assertEquals("since:2026-11-05T00:00:07Z", remote.calls.last())
        }

    @Test
    fun theOpenSessionsStatusMovesItsRowsDotAndCountsWithoutMovingIt() =
        runTest {
            remote.first = { _, _ -> SessionsPage(listOf(a, b), null) }
            val store = store()
            runCurrent()

            remote.status.tryEmit(
                SessionStatusUpdate(
                    "b",
                    SseStatusEvent(
                        SessionStatus.Active,
                        state = SessionState.Blocked,
                        displayState = DisplayState.Blocked,
                        activityCounts = ActivityCounts(agents = 3),
                    ),
                ),
            )
            runCurrent()

            val row =
                store.state.value.rows
                    .first { it.id == "b" }
            assertEquals(DisplayState.Blocked, row.displayState)
            assertEquals(3, row.activityCounts?.agents)
            assertEquals(listOf("a", "b"), store.ids())
        }

    @Test
    fun anyScreenReadsASessionThroughTheDirectoryAndSeesItChange() =
        runTest {
            remote.first = { _, _ -> SessionsPage(listOf(a), null) }
            val store = store()
            runCurrent()
            val flow = store.session("a")
            assertEquals("a", flow.value?.title)

            val working = SseStatusEvent(SessionStatus.Active, displayState = DisplayState.Working)
            remote.status.tryEmit(SessionStatusUpdate("a", working))
            runCurrent()
            assertEquals(DisplayState.Working, flow.value?.displayState)

            store.delete("a")
            assertNull(flow.value)
        }

    @Test
    fun aSessionOutsideEveryLoadedPageIsFoundByIdAndRemembered() =
        runTest {
            remote.first = { _, _ -> SessionsPage(listOf(a), null) }
            remote.byId = { id -> if (id == "old") session("old") else null }
            val store = store()
            runCurrent()

            store.refresh("old")

            assertEquals("old", store.session("old").value?.id)
            assertEquals("it is not a row", listOf("a"), store.ids())
            store.refresh("nobody")
            assertNull(store.session("nobody").value)
        }

    @Test
    fun aMessageIJustSentLiftsItsRowAtOnce() =
        runTest {
            remote.first = { _, _ -> SessionsPage(listOf(a, b, c), null) }
            val store = store()
            runCurrent()

            store.noteOwnSend("c")

            assertEquals(listOf("c", "a", "b"), store.ids())
        }

    // --- actions ---

    @Test
    fun pinningReordersAtOnceAndAFailureRestoresTheRowAndSaysSo() =
        runTest {
            remote.first = { _, _ -> SessionsPage(listOf(a, b), null) }
            val store = store()
            runCurrent()
            val events = mutableListOf<SessionListEvent>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { store.events.toList(events) }

            val pinned = store.togglePinned("b")
            assertEquals("before the server answers", listOf("b", "a"), store.ids())
            runCurrent()
            assertEquals(listOf("b", "a"), store.ids())
            assertTrue("the server took the pin", pinned.await())

            remote.onPin = { _, _ -> throw refused(500, "no") }
            val unpinned = store.togglePinned("b")
            runCurrent()
            assertFalse("the server refused the unpin", unpinned.await())

            assertEquals("the failed unpin was put back", listOf("b", "a"), store.ids())
            assertEquals(SessionListEvent.Failed(SessionAction.Pin, "b", "no"), events.single())
        }

    @Test
    fun hidingMarksAndUnpinsTheRowAtOnceAndARefusalPutsItBackAndSaysSo() =
        runTest {
            val pinnedB = b.copy(pinnedAt = "2026-11-01T00:00:00+00:00")
            remote.first = { _, _ -> SessionsPage(listOf(a, pinnedB), null) }
            val store = store()
            runCurrent()
            val events = mutableListOf<SessionListEvent>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { store.events.toList(events) }

            fun row() =
                store.state.value.rows
                    .single { it.id == "b" }

            val hidden = store.setHidden("b", true)
            assertTrue("marked before the server answers", row().hiddenAt != null)
            assertNull("hiding unpins, as the server does", row().pinnedAt)
            runCurrent()
            assertTrue("the server took it", hidden.await())
            assertTrue(row().hiddenAt != null)

            remote.setHiddenAnswer = { _, _ -> throw refused(500, "no") }
            val shown = store.setHidden("b", false)
            runCurrent()
            assertFalse("the server refused", shown.await())
            assertTrue("the refused unhide was put back", row().hiddenAt != null)
            assertEquals(SessionListEvent.Failed(SessionAction.Hide, "b", "no"), events.single())
        }

    @Test
    fun showHiddenIsKeptInTheDevicesSettings() =
        runTest {
            remote.first = { _, _ -> SessionsPage(listOf(a), null) }
            val settings = InMemorySessionListSettings()
            val store = store(settings)
            runCurrent()

            store.setShowHidden(true)

            assertTrue(store.state.value.showHidden)
            assertTrue(settings.showHidden)
        }

    @Test
    fun theDefaultForPicturesAsTextReachesTheRowAndARefusalSaysSo() =
        runTest {
            remote.first = { _, _ -> SessionsPage(listOf(a), null) }
            val store = store()
            runCurrent()
            val events = mutableListOf<SessionListEvent>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { store.events.toList(events) }

            store.setImagesAsText("a", true)
            runCurrent()
            assertTrue(
                store.state.value.rows
                    .single()
                    .imagesAsText,
            )
            assertTrue("imagesAsText:a:true" in remote.calls)

            remote.onImagesAsText = { _, _ -> throw refused(500, "no") }
            store.setImagesAsText("a", false)
            runCurrent()
            assertTrue(
                "the refused change left the row as it was",
                store.state.value.rows
                    .single()
                    .imagesAsText,
            )
            assertEquals(SessionListEvent.Failed(SessionAction.ImagesAsText, "a", "no"), events.single())
        }

    @Test
    fun aRowReadsClosedOnlyOnceTheServerConfirmsTheClose() =
        runTest {
            remote.first = { _, _ -> SessionsPage(listOf(a.copy(displayState = DisplayState.Working)), null) }
            val store = store()
            runCurrent()
            val events = mutableListOf<SessionListEvent>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { store.events.toList(events) }

            remote.closed = { CloseResponse(CloseStatus.CloseError, "agent offline") }
            store.close("a")
            runCurrent()
            val stillWorking =
                store.state.value.rows
                    .single()
                    .displayState
            assertEquals("the close did not happen", DisplayState.Working, stillWorking)
            assertEquals(SessionListEvent.Failed(SessionAction.Close, "a", "agent offline"), events.single())

            remote.closed = { CloseResponse(CloseStatus.Closed) }
            store.close("a")
            runCurrent()
            assertEquals(
                DisplayState.Closed,
                store.state.value.rows
                    .single()
                    .displayState,
            )
            assertEquals(
                SessionState.Closed,
                store.state.value.rows
                    .single()
                    .state,
            )
        }

    @Test
    fun aDeleteRemovesTheRowAtOnceAndPutsItBackWhenTheServerNeverGotIt() =
        runTest {
            remote.first = { _, _ -> SessionsPage(listOf(a, b), null) }
            val store = store()
            runCurrent()
            val events = mutableListOf<SessionListEvent>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { store.events.toList(events) }

            store.delete("a")
            assertEquals(listOf("b"), store.ids())
            runCurrent()
            assertEquals(listOf("delete:a"), remote.calls.filter { it.startsWith("delete") })

            remote.deleted = {
                throw com.frederikberg.pai.kit.net.ApiError
                    .Transport("offline")
            }
            store.delete("b")
            runCurrent()

            assertEquals(listOf("b"), store.ids())
            assertEquals(SessionAction.Delete, (events.single() as SessionListEvent.Failed).action)
        }

    @Test
    fun compactAndCloseSaysWhetherItStartedOrAlreadyRan() =
        runTest {
            remote.first = { _, _ -> SessionsPage(listOf(a), null) }
            val store = store()
            runCurrent()
            val events = mutableListOf<SessionListEvent>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { store.events.toList(events) }

            store.compactAndClose("a")
            runCurrent()
            remote.compacted = { "already_running" }
            store.compactAndClose("a")
            runCurrent()

            assertEquals(
                listOf(SessionListEvent.CompactStarted("a", false), SessionListEvent.CompactStarted("a", true)),
                events,
            )
        }

    @Test
    fun aRefusedResumeIsReportedAndAnAcceptedOneAdoptsTheRowTheServerAnswered() =
        runTest {
            val ended = a.copy(state = SessionState.Closed, displayState = DisplayState.Closed)
            remote.first = { _, _ -> SessionsPage(listOf(ended), null) }
            val store = store()
            runCurrent()
            val events = mutableListOf<SessionListEvent>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { store.events.toList(events) }

            remote.resumed = { ResumeResponse(ResumeStatus.Refused, "no conversation") }
            store.resume("a")
            runCurrent()
            assertEquals(SessionListEvent.Failed(SessionAction.Resume, "a", "no conversation"), events.single())

            val running = session("a", display = DisplayState.Starting)
            remote.resumed = { ResumeResponse(ResumeStatus.Resumed, session = running) }
            store.resume("a")
            runCurrent()
            assertEquals(
                DisplayState.Starting,
                store.state.value.rows
                    .single()
                    .displayState,
            )
        }

    @Test
    fun savingAnameLocksItAndFollowingTheServerTakesThePhaseNameAndUnlocks() =
        runTest {
            val named = a.copy(phaseName = "Phase one", projectName = "proj", title = "old", titleLocked = true)
            remote.first = { _, _ -> SessionsPage(listOf(named), null) }
            val store = store()
            runCurrent()
            remote.renamed = { id, title -> session(id, title = title).copy(titleLocked = true) }

            assertNull(store.saveRename("a", "  Mine ", followPhase = false))
            assertEquals(
                "proj : Mine",
                SessionRows.title(
                    store.state.value.rows
                        .single(),
                ),
            )

            remote.onLock = { id, locked -> session(id, title = "Phase one").copy(titleLocked = locked) }
            assertNull(store.saveRename("a", "ignored", followPhase = true))

            val writes = remote.calls.filter { it.startsWith("rename") || it.startsWith("lock") }
            assertEquals(listOf("rename:a:Mine", "rename:a:Phase one", "lock:a:false"), writes)
            val title =
                SessionRows.title(
                    store.state.value.rows
                        .single(),
                )
            assertEquals("the project survives a single-session answer", "proj : Phase one", title)
        }

    @Test
    fun aRefusedRenameReturnsTheServersWordsAndChangesNothing() =
        runTest {
            remote.first = { _, _ -> SessionsPage(listOf(a), null) }
            val store = store()
            runCurrent()
            remote.renamed = { _, _ -> throw refused(400, "Title too long") }

            assertEquals("Title too long", store.saveRename("a", "x", followPhase = false))
            assertEquals(
                "a",
                store.state.value.rows
                    .single()
                    .title,
            )
        }

    @Test
    fun scopeAndHideClosedAreKeptInTheSettingsTheyCameFrom() =
        runTest {
            val settings = InMemorySessionListSettings(SessionListScope.Both, true)
            remote.first = { _, _ -> SessionsPage(emptyList(), null) }
            val store = store(settings)

            assertEquals(SessionListScope.Both, store.state.value.scope)
            assertEquals(true, store.state.value.hideClosed)
            store.setScope(SessionListScope.Scheduled)
            store.setHideClosed(false)

            assertEquals(SessionListScope.Scheduled, settings.scope)
            assertEquals(false, settings.hideClosed)
        }
}
