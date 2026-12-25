package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.ApiSessionCatalog
import com.frederikberg.pai.contract.ModelSwitchApplied
import com.frederikberg.pai.contract.SessionEngine
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.contract.SessionModelInfo
import com.frederikberg.pai.contract.SessionModelsResponse
import com.frederikberg.pai.contract.SetSessionModelResponse
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val CATALOG =
    SessionModelsResponse(
        models =
            listOf(
                SessionModelInfo("opus", emptyList(), "Opus", SessionEngine.Claude),
                SessionModelInfo("hermes:kimi", emptyList(), "Hermes · Kimi", SessionEngine.Hermes),
            ),
        fastDefaultModel = "sonnet",
        fastDefaultThinking = "low",
        ultrafast = ApiSessionCatalog("a/b", "low"),
    )

private class FakeModelRemote(
    var answer: () -> SetSessionModelResponse = { SetSessionModelResponse("opus", ModelSwitchApplied.Now) },
) : SessionModelRemote {
    val sent = mutableListOf<Triple<String, String, String?>>()

    override suspend fun models() = CATALOG

    override suspend fun switch(
        sessionId: String,
        model: String,
        thinking: String?,
    ): SetSessionModelResponse {
        sent += Triple(sessionId, model, thinking)
        return answer()
    }
}

class SessionModelSwitchTest {
    @Test
    fun onlySessionsWithAModelToSwitchOfferTheChip() {
        assertTrue(SessionModelSwitch.canSwitch(session()))
        assertTrue(SessionModelSwitch.canSwitch(session { copy(kind = SessionKind.Ultrafast) }))
        assertFalse(SessionModelSwitch.canSwitch(session { copy(kind = SessionKind.Subagent) }))
        assertFalse(SessionModelSwitch.canSwitch(session { copy(kind = SessionKind.Computer) }))
        assertFalse(SessionModelSwitch.canSwitch(null))
    }

    @Test
    fun aHermesRouteIsOfferedOnlyWhereTheSessionTypeAllowsIt() {
        assertEquals(listOf("opus", "hermes:kimi"), SessionModelSwitch.options(CATALOG, session()).map { it.id })
        val guest = session { copy(sessionType = "garden") }
        assertEquals(listOf("opus"), SessionModelSwitch.options(CATALOG, guest).map { it.id })
    }

    @Test
    fun aClosedSessionSaysWhenTheModelApplies() =
        runTest {
            val remote = FakeModelRemote { SetSessionModelResponse("opus", ModelSwitchApplied.NextLaunch) }
            val store = SessionModelSwitchStore("s1", remote)
            val outcome = store.choose("opus", current = "sonnet", label = "Opus")
            assertEquals(ModelSwitchOutcome.NextLaunch("Opus from the session's next start"), outcome)
            assertEquals(listOf(Triple("s1", "opus", null)), remote.sent)
        }

    @Test
    fun choosingTheCurrentModelSendsNothing() =
        runTest {
            val remote = FakeModelRemote()
            val outcome = SessionModelSwitchStore("s1", remote).choose("opus", current = "opus", label = "Opus")
            assertEquals(ModelSwitchOutcome.Unchanged, outcome)
            assertTrue(remote.sent.isEmpty())
        }

    @Test
    fun aRefusalShowsTheServersWordsAndFreesThePicker() =
        runTest {
            val remote = FakeModelRemote { throw ApiError.Detail("Not for this session", 400) }
            val store = SessionModelSwitchStore("s1", remote)
            assertEquals(ModelSwitchOutcome.Failed, store.choose("hermes:kimi", current = "opus", label = "Kimi"))
            assertEquals("Couldn't switch the model: Not for this session", store.state.value.error)
            assertFalse(store.state.value.busy)
        }

    @Test
    fun anApiSessionSendsModelAndThinkingTogether() =
        runTest {
            val remote = FakeModelRemote()
            assertTrue(SessionModelSwitchStore("s1", remote).chooseApi("a/b", "high"))
            assertEquals(listOf(Triple("s1", "a/b", "high")), remote.sent)
        }

    private val movedCatalog =
        CATALOG.copy(
            models =
                listOf(
                    SessionModelInfo("opus", emptyList(), "Opus", SessionEngine.Claude, "claude-opus-5-6", "Opus 5.6"),
                ),
            defaultModel = "opus",
        )

    @Test
    fun theSessionsOwnNameOffersACatchUpWhileItsLiveModelIsAnotherId() {
        val running = session { copy(model = "opus", liveModel = "claude-opus-5-5") }
        assertEquals("opus", SessionModelSwitch.staleness(movedCatalog, running, null)?.first)
        // A session naming no model follows the catalogue's default.
        val unnamed = session { copy(liveModel = "claude-opus-5-5") }
        assertEquals("opus", SessionModelSwitch.staleness(movedCatalog, unnamed, null)?.first)
        // A switch in flight has nothing to catch up to.
        assertNull(SessionModelSwitch.staleness(movedCatalog, running.copy(pendingModel = "sonnet"), null))
        assertNull(
            SessionModelSwitch.staleness(
                movedCatalog,
                session {
                    copy(model = "opus", liveModel = "claude-opus-5-6")
                },
                null,
            ),
        )
    }

    @Test
    fun theCatchUpSendsTheUnchangedSwitchWithTheName() =
        runTest {
            val remote = FakeModelRemote()
            val store = SessionModelSwitchStore("s1", remote)
            assertEquals(
                ModelSwitchOutcome.Switched,
                store.choose("opus", current = "opus", label = "Opus", catchUp = true),
            )
            assertEquals(listOf(Triple("s1", "opus", null)), remote.sent)
        }
}
