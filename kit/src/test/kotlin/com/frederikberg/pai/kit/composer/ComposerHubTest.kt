package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.PendingSend
import com.frederikberg.pai.contract.SessionStatus
import com.frederikberg.pai.contract.SseStatusEvent
import com.frederikberg.pai.kit.cache.InMemoryDiskStore
import com.frederikberg.pai.kit.fixtures.ComposeFixtures
import com.frederikberg.pai.kit.fixtures.FixtureInterceptor
import com.frederikberg.pai.kit.live.SessionBusEvent
import com.frederikberg.pai.kit.live.SessionEvent
import com.frederikberg.pai.kit.sessions.InMemorySessionDirectory
import com.frederikberg.pai.kit.transcript.InMemoryTranscriptFacts
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ComposerHubTest {
    private val facts = InMemoryTranscriptFacts()
    private val directory = InMemorySessionDirectory()
    private val interceptor = FixtureInterceptor(ComposeFixtures.routes, ComposeFixtures.patterns)

    private fun TestScope.hub(
        events: MutableSharedFlow<SessionBusEvent> = MutableSharedFlow(),
        clientModeOf: (String) -> String? = { null },
    ): ComposerHub {
        val api = fixtureApi(interceptor)
        val hub =
            ComposerHub.create(backgroundScope, api, "phone", InMemoryDiskStore(), facts, directory, clientModeOf) {}
        hub.start(events, emptyFlow())
        return hub
    }

    @Test
    fun anEmptyComposerSendsNothing() =
        runTest {
            val hub = hub()
            assertNull(hub.send(OutboxTarget.Session("s1")))
        }

    @Test
    fun aSendEmptiesTheComposerAndShowsABubbleUntilTheTranscriptCountsIt() =
        runTest {
            facts.setNewestMessageId(SESSION, 40)
            facts.setUserEntryCount(SESSION, 7)
            val hub = hub()
            runCurrent()
            hub.drafts.setText(SESSION, "  water the beans \n")
            val entry = hub.send(OutboxTarget.Session(SESSION))!!
            assertEquals("water the beans", entry.text)
            assertEquals(40L, entry.seenMessageId)
            assertEquals("", hub.drafts.get(SESSION).text)
            assertEquals(listOf(SESSION), directory.ownSends)

            hub.awaitAccepted()
            runCurrent()
            assertEquals(listOf("water the beans"), hub.pending(SESSION).first().map { it.text })
            facts.setUserEntryCount(SESSION, 8)
            runCurrent()
            assertTrue(hub.pending(SESSION).first().isEmpty())
        }

    @Test
    fun aSendCarriesTheModeOfItsSessionAlone() =
        runTest {
            val hub = hub(clientModeOf = { if (it == SESSION) "playback" else null })
            runCurrent()
            hub.drafts.setText(SESSION, "read it to me")
            hub.drafts.setText("elsewhere", "just text")

            assertEquals("playback", hub.send(OutboxTarget.Session(SESSION))!!.clientMode)
            assertNull(hub.send(OutboxTarget.Session("elsewhere"))!!.clientMode)
        }

    @Test
    fun aMessageTheServerListsIsDrawnOnceFromTheServersRow() =
        runTest {
            val events = MutableSharedFlow<SessionBusEvent>(extraBufferCapacity = 4)
            val hub = hub(events)
            runCurrent()
            hub.drafts.setText(SESSION, "one")
            hub.send(OutboxTarget.Session(SESSION))
            hub.awaitAccepted()
            val accepted =
                hub.outbox.entries.value
                    .single()
                    .result!!
                    .messageId
            events.emit(
                SessionBusEvent(
                    SESSION,
                    SessionEvent.Status(
                        SseStatusEvent(
                            SessionStatus.Active,
                            pendingSends = listOf(PendingSend(accepted, "one")),
                            queuedTexts = listOf("held by Claude"),
                        ),
                    ),
                ),
            )
            runCurrent()
            val bubbles = hub.pending(SESSION).first()
            assertEquals(listOf("one", "held by Claude"), bubbles.map { it.text })
            assertEquals(listOf(true, false), bubbles.map { it.canPullBack })
            assertEquals(listOf(accepted, null), bubbles.map { it.outboxId })
        }

    @Test
    fun anAcceptedMessageCarriesTheServersIdBeforeTheServerListsIt() =
        runTest {
            val hub = hub()
            runCurrent()
            hub.drafts.setText(SESSION, "one")
            hub.send(OutboxTarget.Session(SESSION))
            hub.awaitAccepted()
            val accepted =
                hub.outbox.entries.value
                    .single()
                    .result!!
                    .messageId
            assertEquals(listOf(accepted), hub.pending(SESSION).first().map { it.outboxId })
        }

    @Test
    fun linesAddedFromOutsideLandInTheSessionsDraft() =
        runTest {
            val hub = hub()
            hub.rewrite("s1") { it + "Decision 2: the blue one" }
            assertEquals("Decision 2: the blue one", hub.drafts.get("s1").text)
        }

    /** The send goes through OkHttp on its own thread; waits for the server's answer to be applied. */
    private suspend fun ComposerHub.awaitAccepted() {
        outbox.entries.first { entries -> entries.any { it.result != null } }
    }

    private companion object {
        /** The session the fixture's send answers for. */
        const val SESSION = com.frederikberg.pai.kit.fixtures.Fixtures.SESSION_HOME
    }
}
