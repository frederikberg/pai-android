@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.subagents

import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.contract.SessionStatus
import com.frederikberg.pai.contract.SubagentAgentState
import com.frederikberg.pai.contract.SubagentControls
import com.frederikberg.pai.contract.SubagentControlsResponse
import com.frederikberg.pai.contract.SubagentInterruptResponse
import com.frederikberg.pai.contract.SubagentMessageLands
import com.frederikberg.pai.contract.SubagentNudge
import com.frederikberg.pai.contract.SubagentNudgeResponse
import com.frederikberg.pai.contract.SubagentNudgeState
import com.frederikberg.pai.kit.api.SessionsPage
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val PARENT = "parent-1"
private const val AGENT = "agent-1"

private class FakeSubagents : SubagentRemote {
    var controls =
        SubagentControlsResponse(
            SubagentControls(
                canNudge = true,
                canInterrupt = true,
                agentState = SubagentAgentState.Running,
                messageLands = SubagentMessageLands.NextToolRound,
            ),
        )
    var readCalls = 0
    var readGate: CompletableDeferred<Unit>? = null
    var nudgeGate: CompletableDeferred<Unit>? = null
    val nudges = mutableListOf<String>()
    val interrupts = mutableListOf<String>()
    var fail: ApiError? = null

    override suspend fun controls(sessionId: String): SubagentControlsResponse {
        readCalls++
        val answer = controls
        readGate?.await()
        return answer
    }

    override suspend fun nudge(
        sessionId: String,
        text: String,
    ): SubagentNudgeResponse {
        nudgeGate?.await()
        fail?.let { throw it }
        nudges += text
        return SubagentNudgeResponse(sampleNudge(text, SubagentNudgeState.Queued))
    }

    override suspend fun interrupt(
        sessionId: String,
        text: String,
    ): SubagentInterruptResponse {
        fail?.let { throw it }
        interrupts += text
        return SubagentInterruptResponse(stopped = true, named = true)
    }
}

private fun sampleNudge(
    text: String,
    state: SubagentNudgeState,
    id: String = "n-$text",
) = SubagentNudge(id = id, text = text, state = state)

class SubagentControlsStoreTest {
    private val remote = FakeSubagents()

    private fun controlsStore(scope: kotlinx.coroutines.CoroutineScope) = SubagentControlsStore(AGENT, remote, scope)

    @Test
    fun refreshShowsWhatTheServerSaysMayBeDone() =
        runTest {
            val store = controlsStore(backgroundScope)
            store.refresh()
            val state = store.state.value
            assertTrue(state.controls!!.canNudge)
            assertFalse(state.endsForGood)
            assertNull(state.loadError)
        }

    @Test
    fun aReadThatAnswersAfterANewerOneStartedIsDropped() =
        runTest {
            val store = controlsStore(backgroundScope)
            val gate = CompletableDeferred<Unit>()
            remote.readGate = gate
            val stale = remote.controls
            val slow = backgroundScope.launch { store.refresh() }
            runCurrent()

            remote.readGate = null
            remote.controls = SubagentControlsResponse(stale.controls.copy(reason = "newer"))
            store.refresh()
            gate.complete(Unit)
            slow.join()

            assertEquals(
                "newer",
                store.state.value.controls
                    ?.reason,
            )
        }

    @Test
    fun aFailedReadShowsItsReasonOnlyWhileThereIsNothingToShow() =
        runTest {
            val store = controlsStore(backgroundScope)
            val broken =
                object : SubagentRemote by remote {
                    override suspend fun controls(
                        sessionId: String,
                    ): SubagentControlsResponse = throw ApiError.Transport("offline")
                }
            val failing = SubagentControlsStore(AGENT, broken, backgroundScope)
            failing.refresh()
            assertEquals("offline", failing.state.value.loadError)
            assertNull(failing.state.value.controls)
            store.refresh()
            assertNull(store.state.value.loadError)
        }

    @Test
    fun sendingPassesTheTrimmedTextOnClearsTheFieldAndReadsTheControlsAgain() =
        runTest {
            val store = controlsStore(backgroundScope)
            store.refresh()
            store.setText("  use the short list \n")
            assertTrue(store.state.value.canSend)

            store.send()
            runCurrent()

            assertEquals(listOf("use the short list"), remote.nudges)
            assertEquals("", store.state.value.text)
            assertEquals(2, remote.readCalls)
            assertFalse(store.state.value.isSending)
        }

    @Test
    fun wordsTypedWhileASendIsOnItsWayStay() =
        runTest {
            val store = controlsStore(backgroundScope)
            store.setText("first")
            remote.nudgeGate = CompletableDeferred()

            store.send()
            runCurrent()
            store.setText("first and more")
            remote.nudgeGate?.complete(Unit)
            runCurrent()

            assertEquals(listOf("first"), remote.nudges)
            assertEquals("first and more", store.state.value.text)
        }

    @Test
    fun aFailedSendKeepsTheTextAndSaysWhy() =
        runTest {
            val store = controlsStore(backgroundScope)
            store.setText("hello")
            remote.fail = ApiError.Detail("It is gone", 404)

            store.send()
            runCurrent()

            assertEquals("hello", store.state.value.text)
            assertEquals("It is gone", store.state.value.actionError)
            assertFalse(store.state.value.isBusy)
            store.clearActionError()
            assertNull(store.state.value.actionError)
        }

    @Test
    fun nothingTypedMeansNothingToSend() =
        runTest {
            val store = controlsStore(backgroundScope)
            store.setText("   ")
            assertFalse(store.state.value.canSend)
            store.send()
            runCurrent()
            assertTrue(remote.nudges.isEmpty())
        }

    @Test
    fun stopTakesTheTypedTextAlongAndClearsItOnceAccepted() =
        runTest {
            val store = controlsStore(backgroundScope)
            store.refresh()
            store.setText("continue with B")

            store.stop()
            runCurrent()

            assertEquals(listOf("continue with B"), remote.interrupts)
            assertEquals("", store.state.value.text)
            assertEquals(2, remote.readCalls)
        }

    @Test
    fun aFailedStopKeepsTheTextAndReadsAgainAnyway() =
        runTest {
            val store = controlsStore(backgroundScope)
            store.refresh()
            store.setText("continue")
            remote.fail = ApiError.Transport("offline")

            store.stop()
            runCurrent()

            assertEquals("continue", store.state.value.text)
            assertEquals("offline", store.state.value.actionError)
            assertEquals(2, remote.readCalls)
        }

    @Test
    fun aForegroundAgentIsEndedForGoodAfterAConfirmAndTakesNoText() =
        runTest {
            remote.controls =
                SubagentControlsResponse(
                    SubagentControls(
                        canNudge = false,
                        canInterrupt = true,
                        canResumeAfterInterrupt = false,
                        reason = "Its conversation waits on it.",
                    ),
                )
            val store = controlsStore(backgroundScope)
            store.refresh()
            assertTrue(store.state.value.endsForGood)
            store.setText("left alone")
            store.setConfirmingEnd(true)

            store.stop()
            runCurrent()

            assertEquals(listOf(""), remote.interrupts)
            assertEquals("left alone", store.state.value.text)
            assertFalse(store.state.value.isConfirmingEnd)
        }

    @Test
    fun theLastThreeMessagesAreListedOldestFirstAndPendingOnesAreReadAgainEveryThreeSeconds() =
        runTest {
            val rows =
                listOf(
                    sampleNudge("one", SubagentNudgeState.Delivered),
                    sampleNudge("two", SubagentNudgeState.Delivered),
                    sampleNudge("three", SubagentNudgeState.Delivered),
                    sampleNudge("four", SubagentNudgeState.Relayed),
                )
            remote.controls = SubagentControlsResponse(remote.controls.controls, rows)
            val store = controlsStore(backgroundScope)
            store.refresh()
            assertEquals(
                listOf("two", "three", "four"),
                store.state.value.listedNudges
                    .map { it.text },
            )
            assertTrue(store.state.value.hasPending)

            val polling = backgroundScope.launch { store.pollWhilePending() }
            runCurrent()
            advanceTimeBy(SubagentControlsStore.POLL_MS + 1)
            assertEquals(2, remote.readCalls)
            advanceTimeBy(SubagentControlsStore.POLL_MS)
            assertEquals(3, remote.readCalls)

            remote.controls =
                SubagentControlsResponse(
                    remote.controls.controls,
                    rows.dropLast(1) + sampleNudge("four", SubagentNudgeState.Delivered),
                )
            advanceTimeBy(SubagentControlsStore.POLL_MS)
            assertFalse(store.state.value.hasPending)
            advanceTimeBy(SubagentControlsStore.POLL_MS * 3)
            assertEquals(4, remote.readCalls)
            polling.join()
        }

    @Test
    fun anInterruptThatStoppedTheAgentIsInFlightOnlyWhileAMessageIsLeftToPassOn() {
        assertTrue(sampleNudge("go on", SubagentNudgeState.Stopped).isInFlight)
        assertFalse(sampleNudge("", SubagentNudgeState.Stopped).isInFlight)
        assertTrue(sampleNudge("x", SubagentNudgeState.Queued).isInFlight)
        assertFalse(sampleNudge("x", SubagentNudgeState.Failed).isInFlight)
    }
}

class SubagentBarPresenterTest {
    @Test
    fun sendSaysWhenTheMessageReachesTheAgent() {
        assertEquals(
            "It is not working: Send wakes it with your message.",
            SubagentBarPresenter.sendHint(SubagentMessageLands.Now),
        )
        assertNull(SubagentBarPresenter.sendHint(null))
        assertNull(SubagentBarPresenter.sendHint(SubagentMessageLands("later")))
    }

    @Test
    fun stopSaysWhatItDoesWithAndWithoutText() {
        assertTrue(SubagentBarPresenter.stopHint(true).startsWith("Stop & send"))
        assertTrue(SubagentBarPresenter.stopHint(false).startsWith("Stop ends"))
        assertTrue(SubagentBarPresenter.endHint(true, "Researcher").contains("End Researcher for good?"))
    }

    @Test
    fun aRowTellsHowFarItGot() {
        val relayed =
            SubagentNudge(
                "1",
                text = "hurry",
                state = SubagentNudgeState.Relayed,
                lands = SubagentMessageLands.EndOfTurn,
            )
        assertEquals("hurry — reaches it when it finishes what it is doing", SubagentBarPresenter.detail(relayed))
        val failed =
            SubagentNudge("2", text = "", state = SubagentNudgeState.Failed, error = "It was gone", reworded = true)
        assertEquals("no message — It was gone (the conversation reworded it)", SubagentBarPresenter.detail(failed))
        assertEquals("Passed on", SubagentBarPresenter.stateLabel(SubagentNudgeState.Relayed))
        assertTrue(SubagentBarPresenter.isDone(sampleNudge("", SubagentNudgeState.Stopped)))
        assertFalse(SubagentBarPresenter.isDone(relayed))
    }

    @Test
    fun anAgentIsLabelledByItsNameThenDescriptionThenType() {
        val base = Session(id = "a", sessionType = "home", status = SessionStatus.Active)
        assertEquals(
            "Scout",
            base
                .copy(
                    subagentName = "Scout",
                    subagentDescription = "Looks around",
                    subagentType = "general",
                ).subagentLabel,
        )
        assertEquals(
            "Looks around",
            base.copy(subagentDescription = "Looks around", subagentType = "general").subagentLabel,
        )
        assertEquals("general", base.copy(subagentType = "general").subagentLabel)
        assertNull(base.subagentLabel)
    }
}

class SubagentListStoreTest {
    private fun agent(
        id: String,
        parent: String = PARENT,
        kind: SessionKind = SessionKind.Subagent,
        name: String? = null,
    ) = Session(
        id = id,
        sessionType = "home",
        status = SessionStatus.Active,
        kind = kind,
        parentSessionId = parent,
        subagentName = name,
    )

    private class Pages(
        var first: List<Session>,
        var second: List<Session> = emptyList(),
    ) : SubagentPages {
        val asked = mutableListOf<String?>()

        override suspend fun page(
            parentSessionId: String,
            cursor: String?,
        ): SessionsPage {
            asked += cursor
            return if (cursor ==
                null
            ) {
                SessionsPage(first, if (second.isNotEmpty()) "c1" else null)
            } else {
                SessionsPage(second, null)
            }
        }
    }

    @Test
    fun theFirstPageListsOnlyThisParentsOwnSubagents() =
        runTest {
            val pages =
                Pages(listOf(agent("a"), agent("b", parent = "other"), agent("c", kind = SessionKind.Conversation)))
            val store = SubagentListStore(PARENT, pages)

            store.loadInitial()

            assertEquals(
                listOf("a"),
                store.state.value.subagents
                    .map { it.id },
            )
            assertTrue(store.state.value.loaded)
            assertFalse(store.state.value.hasMore)
            assertFalse(store.state.value.isLoading)
        }

    @Test
    fun anEmptyListIsLoadedNotLoading() =
        runTest {
            val store = SubagentListStore(PARENT, Pages(emptyList()))
            assertFalse(store.state.value.loaded)
            store.loadInitial()
            assertTrue(store.state.value.loaded)
            assertTrue(
                store.state.value.subagents
                    .isEmpty(),
            )
        }

    @Test
    fun anOlderPageIsAppendedWhenTheCursorIsFollowed() =
        runTest {
            val pages = Pages(listOf(agent("a")), listOf(agent("b")))
            val store = SubagentListStore(PARENT, pages)
            store.loadInitial()
            assertTrue(store.state.value.hasMore)

            store.loadMore()
            store.loadMore()

            assertEquals(
                listOf("a", "b"),
                store.state.value.subagents
                    .map { it.id },
            )
            assertEquals(listOf(null, "c1"), pages.asked)
        }

    @Test
    fun theParentsAgentCountFirstSeenIsABaselineAndAChangeFoldsTheNewestPageIn() =
        runTest {
            val pages = Pages(listOf(agent("a", name = "old")))
            val store = SubagentListStore(PARENT, pages)
            store.loadInitial()

            store.noteParentAgentsCount(1)
            assertEquals(1, pages.asked.size)

            pages.first = listOf(agent("n"), agent("a", name = "renamed"))
            store.noteParentAgentsCount(2)

            assertEquals(
                listOf("n", "a"),
                store.state.value.subagents
                    .map { it.id },
            )
            assertEquals(
                "renamed",
                store.state.value.subagents
                    .last()
                    .subagentName,
            )
            store.noteParentAgentsCount(2)
            assertEquals(2, pages.asked.size)
        }

    @Test
    fun aFailedPageSaysWhyAndStillEndsLoading() =
        runTest {
            val failing = SubagentPages { _, _ -> throw ApiError.Transport("offline") }
            val store = SubagentListStore(PARENT, failing)
            store.loadInitial()
            assertEquals("offline", store.state.value.error)
            assertTrue(store.state.value.loaded)
            assertFalse(store.state.value.isLoading)
        }
}
