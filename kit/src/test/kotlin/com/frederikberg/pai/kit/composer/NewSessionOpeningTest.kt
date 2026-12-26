package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.Draft
import com.frederikberg.pai.contract.DraftWriteResult
import com.frederikberg.pai.kit.cache.InMemoryDiskStore
import com.frederikberg.pai.kit.drafts.DraftEntry
import com.frederikberg.pai.kit.drafts.DraftGateway
import com.frederikberg.pai.kit.drafts.DraftStore
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.fixtures.ComposeFixtures
import com.frederikberg.pai.kit.fixtures.FixtureInterceptor
import com.frederikberg.pai.kit.sessions.InMemorySessionDirectory
import com.frederikberg.pai.kit.transcript.InMemoryTranscriptFacts
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which kind, model and memory switch a new session starts on, opening after opening. */
@OptIn(ExperimentalCoroutinesApi::class)
class NewSessionOpeningTest {
    private val interceptor = FixtureInterceptor(ComposeFixtures.routes, ComposeFixtures.patterns)

    private class Screen(
        val hub: ComposerHub,
        val store: NewSessionStore,
    ) {
        val draft get() = hub.drafts.get(NEW_DRAFT_KEY)

        fun open(
            recording: Boolean = false,
            goesAlong: Boolean = false,
        ) = hub.openNewSession(store, recording, goesAlong)
    }

    private fun TestScope.screen(): Screen {
        val api = fixtureApi(interceptor)
        val hub =
            ComposerHub.create(
                backgroundScope,
                api,
                "phone",
                InMemoryDiskStore(),
                InMemoryTranscriptFacts(),
                InMemorySessionDirectory(),
            ) {}
        return Screen(hub, NewSessionStore(api))
    }

    private fun Screen.chooseUltrafast() {
        hub.drafts.selectSessionType(ULTRAFAST)
        hub.drafts.selectModel("a/b")
        store.setNoMemory(true)
    }

    private fun Screen.assertDefaults() {
        assertNull(draft.sessionType)
        assertNull(draft.model)
        assertFalse(store.noMemory.value)
    }

    @Test
    fun afterASendTheNextOneStartsOnTheDefaults() =
        runTest {
            val screen = screen()
            screen.hub.drafts.adopt(emptyList())
            screen.chooseUltrafast()
            screen.hub.drafts.setText(NEW_DRAFT_KEY, "wie spät ist es")
            screen.hub.send(screen.hub.newSessionTarget(noMemory = true))

            screen.open()

            screen.assertDefaults()
        }

    @Test
    fun aKindChosenAndLeftWithoutAWordIsForgotten() =
        runTest {
            val screen = screen()
            screen.chooseUltrafast()

            screen.open()

            screen.assertDefaults()
        }

    @Test
    fun aKindWithWordsTypedUnderItStaysWithThem() =
        runTest {
            val screen = screen()
            screen.chooseUltrafast()
            screen.hub.drafts.setText(NEW_DRAFT_KEY, "abc")

            screen.open()

            assertEquals(ULTRAFAST, screen.draft.sessionType)
            assertEquals("a/b", screen.draft.model)
            assertTrue(screen.store.noMemory.value)
        }

    @Test
    fun aRecordingOrSomethingThatGoesAlongKeepsTheChoices() =
        runTest {
            val screen = screen()
            screen.chooseUltrafast()

            screen.open(recording = true)
            screen.open(goesAlong = true)

            assertEquals(ULTRAFAST, screen.draft.sessionType)
        }

    @Test
    fun aKindALinkNamedIsGoneAtTheNextOpeningThatNamesNone() =
        runTest {
            val screen = screen()
            screen.hub.drafts.adopt(emptyList())
            screen.open()
            screen.hub.drafts.askSessionType(ULTRAFAST)
            assertEquals(ULTRAFAST, screen.draft.sessionType)

            screen.open()

            screen.assertDefaults()
        }

    @Test
    fun aLinkOverTextLeftOnAnotherDeviceKeepsTheTextAndTakesItsKind() =
        runTest {
            val written = mutableListOf<DraftEntry>()
            val gateway =
                object : DraftGateway {
                    override suspend fun list() = emptyList<Draft>()

                    override suspend fun put(
                        key: String,
                        entry: DraftEntry,
                        deviceId: String,
                    ) = DraftWriteResult(key, 9).also { written += entry }
                }
            val drafts = DraftStore(backgroundScope, gateway, "phone")
            // The link opens a cold app: the server's drafts are not read yet.
            drafts.askSessionType(ULTRAFAST)
            assertEquals(ULTRAFAST, drafts.get(NEW_DRAFT_KEY).sessionType)

            drafts.adopt(listOf(Draft(NEW_DRAFT_KEY, "abc", version = 4, sessionType = "home")))
            testScheduler.advanceTimeBy(5_000)
            testScheduler.runCurrent()

            assertEquals(listOf("abc" to ULTRAFAST), written.map { it.text to it.sessionType })
        }

    @Test
    fun anEmptyDraftFromElsewhereChangesNoChoice() =
        runTest {
            val screen = screen()
            screen.open()
            screen.hub.drafts.applyDefault { it.copy(sessionType = "home") }

            screen.hub.drafts.adopt(listOf(Draft(NEW_DRAFT_KEY, "", version = 4, sessionType = ULTRAFAST)))

            assertEquals("home", screen.draft.sessionType)
        }

    @Test
    fun aKindALinkNamedOutlastsTheEmptyRowTheServerKeepsOfIt() =
        runTest {
            val screen = screen()
            screen.hub.drafts.adopt(emptyList())
            screen.open()
            screen.hub.drafts.askSessionType(ULTRAFAST)
            testScheduler.advanceTimeBy(5_000)
            testScheduler.runCurrent()

            screen.hub.drafts.adopt(listOf(Draft(NEW_DRAFT_KEY, "", version = 99)))

            assertEquals(ULTRAFAST, screen.draft.sessionType)
        }

    @Test
    fun aFirstMessageTakenBackBringsItsKindAlong() =
        runTest {
            val screen = screen()
            screen.hub.drafts.adopt(emptyList())
            screen.chooseUltrafast()
            screen.hub.drafts.setText(NEW_DRAFT_KEY, "wie spät ist es")
            val sent = screen.hub.send(screen.hub.newSessionTarget(noMemory = true))!!
            screen.open()

            screen.hub.outbox.putBackInComposer(sent.id)

            assertEquals(ULTRAFAST, screen.draft.sessionType)
            assertEquals("a/b", screen.draft.model)
            assertTrue(screen.hub.outbox.takeNoMemory())
        }

    @Test
    fun aDraftFromElsewhereWithWordsBringsItsKind() =
        runTest {
            val screen = screen()
            screen.hub.drafts.applyDefault { it.copy(sessionType = "home") }

            screen.hub.drafts.adopt(listOf(Draft(NEW_DRAFT_KEY, "abc", version = 4, sessionType = ULTRAFAST)))

            assertEquals(ULTRAFAST, screen.draft.sessionType)
            assertEquals("abc", screen.draft.text)
        }

    private companion object {
        const val ULTRAFAST = GuestSpaces.ULTRAFAST_TYPE
    }
}
