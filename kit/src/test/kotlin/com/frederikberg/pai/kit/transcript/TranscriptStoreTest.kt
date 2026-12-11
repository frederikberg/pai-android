@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.DraftSseEvent
import com.frederikberg.pai.contract.MessageFindResult
import com.frederikberg.pai.contract.PendingSend
import com.frederikberg.pai.contract.SessionStatus
import com.frederikberg.pai.contract.SseBatchEvent
import com.frederikberg.pai.contract.SseStatusEvent
import com.frederikberg.pai.kit.api.MessageWindow
import com.frederikberg.pai.kit.composer.PendingBubble
import com.frederikberg.pai.kit.composer.PendingState
import com.frederikberg.pai.kit.live.SessionBusEvent
import com.frederikberg.pai.kit.live.SessionEvent
import com.frederikberg.pai.kit.live.SessionEventBus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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

class TranscriptStoreTest {
    private class Rig(
        val remote: FakeTranscriptRemote,
        val store: TranscriptStore,
        val facts: TranscriptFactsBook,
        val bus: SessionEventBus,
        val own: MutableStateFlow<List<PendingBubble>>,
    )

    private fun TestScope.rig(remote: FakeTranscriptRemote = FakeTranscriptRemote()): Rig {
        val facts = TranscriptFactsBook()
        val bus = SessionEventBus()
        val own = MutableStateFlow<List<PendingBubble>>(emptyList())
        val store = TranscriptStore(SESSION, remote, backgroundScope, ReadPositions(), facts, bus, own)
        return Rig(remote, store, facts, bus, own)
    }

    private fun batch(vararg ids: Long) =
        TranscriptSignal.Event(
            SessionEvent.Batch(
                SseBatchEvent(
                    ids.map {
                        if (it % 2 ==
                            1L
                        ) {
                            user(it)
                        } else {
                            reply(it)
                        }
                    },
                ),
                ids.last(),
            ),
        )

    private fun messageIds(state: TranscriptState) =
        state.rows
            .mapNotNull {
                TranscriptRow.messageIdOf(
                    it.key,
                )
            }.distinct()

    @Test
    fun anOpenReadsTheNewestPageAndResumesTheStreamAfterItsNewestEntry() =
        runTest {
            val rig = rig()
            rig.store.start()
            runCurrent()

            assertEquals(listOf(MessageWindow.Tail), rig.remote.pages)
            assertEquals(listOf(10L), rig.remote.streamsOpened)
            assertEquals(TranscriptPhase.Ready, rig.store.state.value.phase)
            assertEquals(
                LandingTarget.End,
                rig.store.state.value.landing
                    ?.target,
            )
            assertTrue(rig.store.state.value.following)
        }

    @Test
    fun anArrivalAwayFromTheEndIsCountedAndAnArrivalAtTheEndIsNot() =
        runTest {
            val rig = rig()
            rig.store.start()
            runCurrent()

            rig.remote.signals.send(batch(11))
            runCurrent()
            assertEquals(0, rig.store.state.value.newCount)

            rig.store.readerBeganMoving()
            rig.store.scrolled(atEnd = false)
            rig.remote.signals.send(batch(12, 13))
            runCurrent()

            assertFalse(rig.store.state.value.following)
            assertEquals(2, rig.store.state.value.newCount)
            assertEquals(13L, messageIds(rig.store.state.value).last())
        }

    @Test
    fun aSampleTheAppsOwnScrollProducedNeverHandsFollowingBack() =
        runTest {
            val rig = rig()
            rig.store.start()
            runCurrent()
            rig.store.readerBeganMoving()
            rig.store.scrolled(atEnd = false)
            rig.store.readerStoppedMoving()

            rig.store.appWillScroll()
            rig.store.scrolled(atEnd = true)

            assertFalse(rig.store.state.value.following)
        }

    @Test
    fun thePersonsEntriesAreCountedFromTheFirstPageAndOnlyGrowWithArrivals() =
        runTest {
            val rig = rig(FakeTranscriptRemote((1L..300L).map { if (it % 2 == 1L) user(it) else reply(it) }))
            rig.store.start()
            runCurrent()
            val atOpen = rig.facts.userEntryCount(SESSION).value
            assertEquals(50, atOpen)

            rig.store.loadOlder()
            runCurrent()
            assertEquals(atOpen, rig.facts.userEntryCount(SESSION).value)

            rig.remote.signals.send(
                TranscriptSignal.Event(
                    SessionEvent.Batch(
                        SseBatchEvent(listOf(user(301), user(302, subtype = "context"), reply(303))),
                        303,
                    ),
                ),
            )
            runCurrent()
            assertEquals(atOpen + 1, rig.facts.userEntryCount(SESSION).value)
            assertEquals(303L, rig.facts.newestMessageId(SESSION))
        }

    @Test
    fun statusDraftAndArcFromTheStreamReachTheRestOfTheApp() =
        runTest {
            val rig = rig()
            val seen = mutableListOf<SessionBusEvent>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { rig.bus.events.toList(seen) }
            rig.store.start()
            runCurrent()

            rig.remote.signals.send(TranscriptSignal.Event(SessionEvent.Status(SseStatusEvent(SessionStatus.Active))))
            rig.remote.signals.send(TranscriptSignal.Event(SessionEvent.Draft(DraftSseEvent("session:s1"))))
            runCurrent()

            assertEquals(listOf("Status", "Draft"), seen.map { it.event::class.simpleName })
            assertTrue(seen.all { it.sessionId == SESSION })
        }

    @Test
    fun aJumpToAMessageOutsideTheWindowReadsThePageAroundItAndStopsFollowing() =
        runTest {
            val rig = rig(FakeTranscriptRemote((1L..400L).map { if (it % 2 == 1L) user(it) else reply(it) }))
            rig.store.start(jump = Jump.ToMessage(42))
            runCurrent()

            val state = rig.store.state.value
            assertEquals(MessageWindow.Around(42), rig.remote.pages.last())
            assertEquals(LandingTarget.Target(42), state.landing?.target)
            assertEquals("m42:prose", state.landing?.rowKey)
            assertFalse(state.following)
            assertTrue(state.hasNewer)

            // The stream still resumes at the live edge, and what arrives is only counted.
            assertEquals(listOf(400L), rig.remote.streamsOpened)
            rig.remote.signals.send(batch(401))
            runCurrent()
            assertEquals(1, rig.store.state.value.newCount)
            assertFalse(401L in messageIds(rig.store.state.value))
        }

    @Test
    fun aNotificationLandsOnTheMessageItPointsAt() =
        runTest {
            val remote = FakeTranscriptRemote().apply { notificationAnchor = 4 }
            val rig = rig(remote)
            rig.store.start(jump = Jump.ToNotification("n1"))
            runCurrent()

            assertEquals(
                LandingTarget.Target(4),
                rig.store.state.value.landing
                    ?.target,
            )
            assertEquals(4L, rig.store.state.value.marked)
        }

    @Test
    fun aJumpToAMessageThisSessionDoesNotHaveLandsAtTheEndAndSaysSo() =
        runTest {
            val rig = rig()
            rig.store.start(jump = Jump.ToMessage(999))
            runCurrent()

            assertEquals(
                LandingTarget.End,
                rig.store.state.value.landing
                    ?.target,
            )
            assertTrue(rig.store.state.value.notice != null)
        }

    @Test
    fun theReadPositionTheServerHoldsIsWhereAnOpenLands() =
        runTest {
            val rig = rig()
            rig.store.start(persisted = PersistedReadPosition(6, -40, atBottom = false, savedAt = null))
            runCurrent()

            assertEquals(
                LandingTarget.Message(6, -40),
                rig.store.state.value.landing
                    ?.target,
            )
            assertFalse(rig.store.state.value.following)
        }

    @Test
    fun aPositionIsSavedOnlyAfterTheLandingAndOnlyOnceTheListRests() =
        runTest {
            val rig = rig()
            rig.store.start()
            runCurrent()

            rig.store.reportPosition(RowPosition(1, 0), lastSeen = null)
            advanceTimeBy(10_000)
            assertTrue("a scroll before the landing is not the reader's", rig.remote.saves.isEmpty())

            rig.store.landed()
            rig.store.reportPosition(RowPosition(3, -10), lastSeen = null)
            rig.store.reportPosition(RowPosition(4, -12), lastSeen = null)
            advanceTimeBy(TranscriptStore.SAVE_DELAY_MS + 1)
            assertEquals(listOf(Triple(4L, -12, false)), rig.remote.saves)

            rig.store.reportPosition(RowPosition(6, 0), lastSeen = RowPosition(10, 300))
            rig.store.stop()
            runCurrent()
            assertEquals(Triple(10L, 300, true), rig.remote.saves.last())
        }

    @Test
    fun aSearchLandsOnTheNewestHitAndStepsToOlderOnes() =
        runTest {
            val remote =
                FakeTranscriptRemote((1L..400L).map { if (it % 2 == 1L) user(it) else reply(it) })
                    .apply { findResult = MessageFindResult(listOf(380, 12, 200), total = 3) }
            val rig = rig(remote)
            rig.store.start()
            runCurrent()

            rig.store.openSearch()
            rig.store.searchText("garden")
            advanceTimeBy(TranscriptStore.SEARCH_DELAY_MS + 1)
            runCurrent()
            assertEquals(listOf<Pair<String?, String?>>("garden" to null), remote.finds)
            assertEquals(
                LandingTarget.Target(380),
                rig.store.state.value.landing
                    ?.target,
            )
            assertEquals("3 of 3", rig.store.state.value.search.summary)

            rig.store.searchOlder()
            runCurrent()
            assertEquals(
                LandingTarget.Target(200),
                rig.store.state.value.landing
                    ?.target,
            )
            assertEquals(MessageWindow.Around(200), remote.pages.last())
        }

    @Test
    fun leavingTheSessionClosesTheFindBar() =
        runTest {
            val rig = rig()
            rig.store.start()
            runCurrent()
            rig.store.openSearch()
            rig.store.searchText("garden")

            rig.store.stop()
            runCurrent()

            assertEquals(TranscriptSearch(), rig.store.state.value.search)
        }

    @Test
    fun aFailedSearchSaysSoInsteadOfNoResults() =
        runTest {
            val remote =
                object : TranscriptRemote by FakeTranscriptRemote() {
                    override suspend fun find(
                        sessionId: String,
                        text: String?,
                        kind: String?,
                    ): MessageFindResult = throw com.frederikberg.pai.kit.net.ApiError.Http(
                        500,
                        "Internal Server Error",
                    )
                }
            val store = TranscriptStore(SESSION, remote, backgroundScope)
            store.start()
            runCurrent()

            store.searchKind("user")
            runCurrent()

            assertTrue(store.state.value.search.error != null)
            assertNull(
                store.state.value.search.summary
                    ?.takeIf { it == "No results" },
            )
        }

    private fun pendingKeys(rig: Rig) =
        rig.store.state.value.rows
            .filterIsInstance<TranscriptRow.Pending>()
            .map { it.key }

    @Test
    fun theServersPendingSendsShowBesideThisPhonesOwnWithoutDoubling() =
        runTest {
            val rig = rig()
            rig.store.start()
            runCurrent()
            rig.remote.signals.send(
                TranscriptSignal.Event(
                    SessionEvent.Status(
                        SseStatusEvent(
                            SessionStatus.Active,
                            pendingSends =
                                listOf(PendingSend(77, "from the laptop"), PendingSend(78, "from this phone")),
                        ),
                    ),
                ),
            )
            runCurrent()
            assertEquals(listOf("p77", "p78"), pendingKeys(rig))

            // The phone's own bubble has no server id yet: the server's row of the other device stays beside it.
            rig.own.value = listOf(PendingBubble("c1", "from this phone", PendingState.Sending, canPullBack = true))
            runCurrent()
            assertEquals(listOf("oc1", "p77", "p78"), pendingKeys(rig))

            // Once the phone's bubble carries the id the server lists, that row is the same send.
            rig.own.value =
                listOf(PendingBubble("c1", "from this phone", PendingState.Queued, canPullBack = true, outboxId = 78))
            runCurrent()
            assertEquals(listOf("oc1", "p77"), pendingKeys(rig))
        }

    @Test
    fun aSendTheTranscriptAlreadyHoldsIsNotDrawnAsPendingAgain() =
        runTest {
            val rig = rig()
            rig.own.value =
                listOf(PendingBubble("c1", "hello", PendingState.Queued, canPullBack = true, outboxId = 5))
            rig.store.start()
            runCurrent()
            assertEquals(listOf("oc1"), pendingKeys(rig))

            rig.remote.signals.send(
                TranscriptSignal.Event(SessionEvent.Batch(SseBatchEvent(listOf(user(11).copy(outboxId = 5))), 11)),
            )
            runCurrent()
            assertEquals(emptyList<String>(), pendingKeys(rig))
        }
}
