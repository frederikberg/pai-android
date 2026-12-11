@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.openitems

import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemOwner
import com.frederikberg.pai.contract.OpenItemState
import com.frederikberg.pai.contract.OpenItemsResponse
import com.frederikberg.pai.kit.drafts.InMemoryDraftLines
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeRemote : OpenItemsRemote {
    private val known = HashMap<String, OpenItem>()
    var open: List<OpenItem> = emptyList()
        set(value) {
            field = value
            value.forEach { known[it.id] = it }
        }
    val bySession = HashMap<String, List<OpenItem>>()
    var listCalls = 0
    val sessionCalls = mutableListOf<String>()
    val picks = mutableListOf<Pair<String, String?>>()
    var failList: ApiError? = null
    var failSession: ApiError? = null
    var failPick: ApiError? = null
    var failClose: ApiError? = null
    var listGate: CompletableDeferred<Unit>? = null

    private fun find(id: String) = known[id] ?: bySession.values.flatten().first { it.id == id }

    override suspend fun list(): OpenItemsResponse {
        listCalls++
        val answer = OpenItemsResponse(open)
        listGate?.await()
        failList?.let { throw it }
        return answer
    }

    override suspend fun listOfSession(sessionId: String): OpenItemsResponse {
        sessionCalls += sessionId
        failSession?.let { throw it }
        return OpenItemsResponse(bySession[sessionId].orEmpty())
    }

    override suspend fun pick(
        id: String,
        pick: String?,
    ): OpenItem {
        picks += id to pick
        failPick?.let { throw it }
        return find(id).copy(pick = pick)
    }

    override suspend fun dismiss(id: String): OpenItem = close(id, OpenItemState.Dismissed)

    override suspend fun todo(id: String): OpenItem = close(id, OpenItemState.Todo)

    private fun close(
        id: String,
        state: OpenItemState,
    ): OpenItem {
        failClose?.let { throw it }
        return find(id).copy(state = state)
    }

    override suspend fun reopen(id: String): OpenItem = find(id).copy(state = OpenItemState.Open)
}

class OpenItemsStoreTest {
    private val remote = FakeRemote()
    private val drafts = InMemoryDraftLines()
    private var decide = true

    private fun TestScope.store(
        refreshOn: kotlinx.coroutines.flow.Flow<Unit> = kotlinx.coroutines.flow.emptyFlow(),
    ) = OpenItemsStore(remote, backgroundScope, drafts, canDecide = { decide }, refreshOn = refreshOn)

    @Test
    fun refreshReadsEveryOpenItemAndMarksTheListLoaded() =
        runTest {
            remote.open = listOf(decision(1), suggestion(1))
            val store = store()
            assertFalse(store.state.value.loaded)

            store.refresh()

            assertEquals(
                listOf("D1", "S1"),
                store.state.value.items
                    .map { it.label },
            )
            assertTrue(store.state.value.loaded)
        }

    @Test
    fun anAccountThatMayNotDecideReadsNothing() =
        runTest {
            decide = false
            val store = store()
            store.refresh()
            assertEquals(0, remote.listCalls)
            assertFalse(store.state.value.loaded)
        }

    @Test
    fun aFailedReadKeepsWhatWasShownAndSaysSo() =
        runTest {
            remote.open = listOf(decision(1))
            val store = store()
            store.refresh()
            remote.failList = ApiError.Transport("no connection")

            store.refresh()

            assertEquals(1, store.state.value.items.size)
            assertEquals("no connection", store.state.value.loadError)
        }

    @Test
    fun aPickShowsAtOnceAndTheServersItemReplacesIt() =
        runTest {
            remote.open = listOf(decision(1))
            val store = store()
            store.refresh()
            val item =
                store.state.value.items
                    .single()

            store.pick(item, "yes")
            assertEquals(
                "yes",
                store.state.value.items
                    .single()
                    .pick,
            )
            runCurrent()

            assertEquals(listOf(item.id to "yes"), remote.picks)
            assertNull(store.state.value.error)
        }

    @Test
    fun aBlankPickTakesTheStoredPickBack() =
        runTest {
            remote.open = listOf(decision(1, pick = "yes"))
            val store = store()
            store.refresh()

            store.pick(
                store.state.value.items
                    .single(),
                "   ",
            )
            runCurrent()

            assertNull(
                store.state.value.items
                    .single()
                    .pick,
            )
            assertEquals(listOf(remote.open.single().id to null), remote.picks)
        }

    @Test
    fun tappingThePickedOptionAgainTakesItBack() =
        runTest {
            remote.open = listOf(decision(1))
            val store = store()
            store.refresh()

            store.choose(
                store.state.value.items
                    .single(),
                "yes",
            )
            runCurrent()
            store.choose(
                store.state.value.items
                    .single(),
                "Yes",
            )
            runCurrent()

            assertEquals(listOf("yes", null), remote.picks.map { it.second })
            assertNull(
                store.state.value.items
                    .single()
                    .pick,
            )
        }

    @Test
    fun aPickStillOnItsWayStaysShownThroughARead() =
        runTest {
            remote.open = listOf(decision(1))
            remote.failPick = ApiError.Transport("offline")
            val store = store()
            store.refresh()
            store.pick(
                store.state.value.items
                    .single(),
                "no",
            )
            runCurrent()
            assertEquals("Not saved yet: trying again.", store.state.value.error)

            store.refresh()

            assertEquals(
                "no",
                store.state.value.items
                    .single()
                    .pick,
            )
        }

    @Test
    fun aPickWaitingForTheConnectionIsSentWhenTheConnectionReturns() =
        runTest {
            remote.open = listOf(decision(1))
            remote.failPick = ApiError.Transport("offline")
            val store = store()
            store.refresh()
            store.pick(
                store.state.value.items
                    .single(),
                "no",
            )
            runCurrent()
            remote.failPick = null

            store.retryPicks()
            runCurrent()

            assertEquals(2, remote.picks.size)
            assertNull(store.state.value.error)
        }

    @Test
    fun aRefusedPickSaysItWasAnsweredMeanwhileAndReadsAgain() =
        runTest {
            remote.open = listOf(decision(1))
            remote.failPick = ApiError.Detail("Not open", 409)
            val store = store()
            store.refresh()

            store.pick(
                store.state.value.items
                    .single(),
                "yes",
            )
            runCurrent()

            assertEquals("This item was answered, closed or changed meanwhile.", store.state.value.error)
            assertEquals(2, remote.listCalls)
            assertNull(
                store.state.value.items
                    .single()
                    .pick,
            )
        }

    @Test
    fun dismissingKeepsTheItemForItsUndoUntilTheListIsLeft() =
        runTest {
            remote.open = listOf(decision(1), decision(2))
            val store = store()
            store.refresh()
            val first =
                store.state.value.items
                    .first()

            val closed = async { store.close(first, OpenItemsStore.Closing.Dismissed).await() }
            runCurrent()
            assertTrue(closed.await())
            assertEquals(
                OpenItemState.Dismissed,
                store.state.value.items
                    .first()
                    .state,
            )

            remote.open = listOf(decision(2))
            store.refresh()
            assertEquals(
                listOf(OpenItemState.Open, OpenItemState.Dismissed),
                store.state.value.items
                    .map { it.state },
            )

            store.reopen(first)
            runCurrent()
            assertEquals(
                OpenItemState.Open,
                store.state.value.items
                    .first { it.id == first.id }
                    .state,
            )

            store.clearClosed()
            assertEquals(2, store.state.value.items.size)
        }

    @Test
    fun clearingTheClosedDropsThemFromTheList() =
        runTest {
            remote.open = listOf(decision(1), suggestion(1))
            val store = store()
            store.refresh()
            val first =
                store.state.value.items
                    .first()
            async { store.close(first, OpenItemsStore.Closing.Todo).await() }
            runCurrent()

            store.clearClosed()

            assertEquals(
                listOf("S1"),
                store.state.value.items
                    .map { it.label },
            )
        }

    @Test
    fun aFailedCloseSaysSoAndReportsItDidNotClose() =
        runTest {
            remote.open = listOf(decision(1))
            remote.failClose = ApiError.Detail("gone", 409)
            val store = store()
            store.refresh()

            val closed =
                async {
                    store
                        .close(
                            store.state.value.items
                                .single(),
                            OpenItemsStore.Closing.Dismissed,
                        ).await()
                }
            runCurrent()

            assertFalse(closed.await())
            assertEquals(
                OpenItemState.Open,
                store.state.value.items
                    .single()
                    .state,
            )
            assertEquals("This item was answered, closed or changed meanwhile.", store.state.value.error)
            assertTrue(
                store.state.value.busy
                    .isEmpty(),
            )
        }

    @Test
    fun anOlderReadThatAnswersLastNeverOverwritesANewerOne() =
        runTest {
            val store = store()
            val gate = CompletableDeferred<Unit>()
            remote.open = listOf(decision(1))
            remote.listGate = gate
            val slow = backgroundScope.launch { store.refresh() }
            runCurrent()

            remote.listGate = null
            remote.open = listOf(decision(1), decision(2))
            store.refresh()
            assertEquals(2, store.state.value.items.size)

            gate.complete(Unit)
            slow.join()
            assertEquals(2, store.state.value.items.size)
        }

    @Test
    fun addToMessageWritesTheLineOfEveryPickedItemOnceUnderItsOwnersDraft() =
        runTest {
            remote.open =
                listOf(
                    decision(1, pick = "yes"),
                    suggestion(2, pick = "Do it"),
                    decision(3),
                    decision(1, sessionOwner(SESSION_B), pick = "no"),
                )
            val store = store()
            store.refresh()
            val mine = store.state.value.itemsOfSession(SESSION_A)

            store.addToMessage(mine)
            store.addToMessage(mine)

            assertEquals(listOf("D1: yes", "S2: Do it"), drafts.linesOf(SESSION_A))
            assertEquals(emptyList<String>(), drafts.linesOf(SESSION_B))
            val state = store.state.value
            assertEquals(AddToMessage.InMessage, AddToMessage.of(mine, state::lineOf, canWrite = true))
        }

    @Test
    fun anItemWithNoDraftToWriteIntoIsNotRecordedAsAdded() =
        runTest {
            val orphan = decision(1, OpenItemOwner(), pick = "yes")
            remote.open = listOf(orphan)
            val store = store()
            store.refresh()

            store.addToMessage(store.state.value.items)

            assertTrue(
                store.state.value.written
                    .isEmpty(),
            )
        }

    @Test
    fun aPickChangedAfterItsLineWasWrittenIsShownAsChangedAndNotWrittenAgain() =
        runTest {
            remote.open = listOf(decision(1, pick = "yes"))
            val store = store()
            store.refresh()
            store.addToMessage(store.state.value.items)

            store.pick(
                store.state.value.items
                    .single(),
                "no",
            )
            runCurrent()
            val state = store.state.value

            assertEquals(OpenItemDraftState.Changed("yes"), OpenItemDraftState.of(state.items.single(), state::lineOf))
            store.addToMessage(state.items)
            assertEquals(listOf("D1: yes"), drafts.linesOf(SESSION_A))
        }

    @Test
    fun theSlotsLinesGoToTheNewSessionDraft() =
        runTest {
            val slot =
                com.frederikberg.pai.contract
                    .OpenItemOwner(com.frederikberg.pai.contract.OpenItemOwnerKind.New)
            remote.open = listOf(decision(1, slot, pick = "yes"))
            val store = store()
            store.refresh()

            store.addToMessage(store.state.value.slotItems)

            assertEquals(listOf("D1: yes"), drafts.linesOf("new"))
        }

    @Test
    fun pickAllRecommendedPicksOnlyOpenDecisionsWithoutAPick() =
        runTest {
            remote.open = listOf(decision(1), decision(2, pick = "no"), decision(3, recommendation = ""), suggestion(1))
            val store = store()
            store.refresh()

            store.pickAllRecommended(store.state.value.items)
            runCurrent()

            assertEquals(listOf(decision(1).id to "yes"), remote.picks)
        }

    @Test
    fun aWatchedSessionIsReadOnceForTheFirstWatcherAndAgainOnEveryRefresh() =
        runTest {
            remote.bySession[SESSION_A] = listOf(decision(1), decision(2, state = OpenItemState.Answered))
            val store = store()
            val first = backgroundScope.launch { store.watch(SESSION_A) }
            val second = backgroundScope.launch { store.watch(SESSION_A) }
            runCurrent()

            assertEquals(listOf(SESSION_A), remote.sessionCalls)
            assertEquals(
                2,
                store.state.value
                    .listedOfSession(SESSION_A)
                    ?.size,
            )
            assertNull(store.state.value.listedOfSession(SESSION_B))

            store.refresh()
            assertEquals(2, remote.sessionCalls.size)

            first.cancel()
            second.cancel()
            runCurrent()
            store.refresh()
            assertEquals(2, remote.sessionCalls.size)
        }

    @Test
    fun aWatchedSessionWhoseFirstReadFailedIsReadAgainWithoutAReconnect() =
        runTest {
            remote.bySession[SESSION_A] = listOf(decision(1))
            remote.failSession = ApiError.Transport("offline", java.io.IOException())
            val store = store()
            val watching = backgroundScope.launch { store.watch(SESSION_A) }
            runCurrent()
            assertNull(store.state.value.listedOfSession(SESSION_A))

            remote.failSession = null
            advanceTimeBy(60_000)
            runCurrent()

            assertEquals(
                1,
                store.state.value
                    .listedOfSession(SESSION_A)
                    ?.size,
            )
            val reads = remote.sessionCalls.size
            advanceTimeBy(120_000)
            runCurrent()
            assertEquals(reads, remote.sessionCalls.size)
            watching.cancel()
        }

    @Test
    fun theStreamsDecisionsSignalAndAReconnectReadTheListAgain() =
        runTest {
            val signals = MutableSharedFlow<Unit>()
            remote.open = listOf(decision(1))
            val store = store(refreshOn = signals)
            runCurrent()

            signals.emit(Unit)
            runCurrent()

            assertEquals(1, remote.listCalls)
            assertEquals(1, store.state.value.items.size)
        }
}
