package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.PostMessageResponse
import com.frederikberg.pai.contract.WithdrawPendingResponse
import com.frederikberg.pai.contract.WithdrawnSend
import com.frederikberg.pai.kit.cache.FileDiskStore
import com.frederikberg.pai.kit.drafts.AttachmentGateway
import com.frederikberg.pai.kit.drafts.AttachmentStore
import com.frederikberg.pai.kit.drafts.DraftGateway
import com.frederikberg.pai.kit.drafts.DraftStore
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.drafts.PickedFile
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

@OptIn(ExperimentalCoroutinesApi::class)
class OutboxTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** A server whose answer the test sets; it records every send by its client id. */
    private class FakeMessages : MessageGateway {
        val posted = mutableListOf<OutboxEntry>()
        var failWith: ApiError? = null
        var nextMessageId = 100L
        var withdrawal: (List<String>) -> WithdrawPendingResponse = { WithdrawPendingResponse(draftVersion = 1) }

        override suspend fun post(entry: OutboxEntry): PostMessageResponse {
            posted += entry
            failWith?.let { throw it }
            val sessionId = (entry.target as? OutboxTarget.Session)?.sessionId ?: "created"
            return PostMessageResponse(sessionId, nextMessageId++, draftVersion = 7)
        }

        override suspend fun withdrawPending(
            sessionId: String,
            clientMessageIds: List<String>,
        ) = withdrawal(clientMessageIds)
    }

    private object NoDrafts : DraftGateway {
        override suspend fun list() = emptyList<com.frederikberg.pai.contract.Draft>()

        override suspend fun put(
            key: String,
            entry: com.frederikberg.pai.kit.drafts.DraftEntry,
            deviceId: String,
        ) = com.frederikberg.pai.contract
            .DraftWriteResult(key, 1)
    }

    private object NoUploads : AttachmentGateway {
        override suspend fun upload(
            key: String,
            id: String,
            file: PickedFile,
        ) = throw ApiError.Transport("offline", IOException())

        override suspend fun remove(
            key: String,
            id: String,
        ) = Unit

        override suspend fun bytes(
            key: String,
            id: String,
        ) = throw ApiError.Transport("offline", IOException())

        override suspend fun setReadAs(
            key: String,
            id: String,
            readAs: com.frederikberg.pai.contract.ReadAs,
        ) = throw ApiError.Transport("offline", IOException())

        override suspend fun text(
            key: String,
            id: String,
        ) = throw ApiError.Transport("offline", IOException())
    }

    private fun TestScope.outbox(
        gateway: MessageGateway,
        storage: OutboxStorage,
        onFailed: (OutboxEntry) -> Unit = {},
        scope: CoroutineScope = backgroundScope,
        drafts: DraftStore = DraftStore(scope, NoDrafts, "phone"),
    ): Outbox {
        val attachments = AttachmentStore(scope, NoUploads, clock = { currentTime })
        var next = 0
        return Outbox(
            scope,
            gateway,
            storage,
            drafts,
            attachments,
            clock = { currentTime },
            newId = { "client-${next++}" },
            onFailed = onFailed,
        )
    }

    private fun TestScope.disk() = DiskOutboxStorage(FileDiskStore(folder.root), StandardTestDispatcher(testScheduler))

    private fun Outbox.send(text: String) =
        enqueue(
            OutboxTarget.Session("s1"),
            text,
            emptyList(),
            emptyList(),
            emptyList(),
        )

    @Test
    fun aMessageQueuedOfflineGoesOutOnceAndOnlyOnceAfterARestart() =
        runTest {
            val storage = disk()
            val offline = FakeMessages().apply { failWith = ApiError.Transport("offline", IOException()) }
            val process = CoroutineScope(backgroundScope.coroutineContext + Job())
            val first = outbox(offline, storage, scope = process)
            first.send("water the beans")
            runCurrent()
            assertEquals(
                OutboxState.Queued,
                first.entries.value
                    .single()
                    .state,
            )
            val clientId =
                first.entries.value
                    .single()
                    .id
            process.cancel()

            // The process dies here; a new one reads the same files.
            val online = FakeMessages()
            val second = outbox(online, disk())
            second.hydrate()
            settle()
            assertEquals(listOf(clientId), online.posted.map { it.id })
            assertEquals(
                OutboxState.Sent,
                second.entries.value
                    .single()
                    .state,
            )

            // A third start finds the message already accepted and sends nothing again.
            val third = FakeMessages()
            outbox(third, disk()).hydrate()
            settle()
            assertEquals(emptyList<String>(), third.posted.map { it.id })
        }

    @Test
    fun aMessageKeepsHowItWasCapturedThroughARestartAndItsRetries() =
        runTest {
            val storage = disk()
            val offline = FakeMessages().apply { failWith = ApiError.Transport("offline", IOException()) }
            val process = CoroutineScope(backgroundScope.coroutineContext + Job())
            val first = outbox(offline, storage, scope = process)
            first.enqueue(
                OutboxTarget.Session("s1"),
                "read to me",
                emptyList(),
                emptyList(),
                emptyList(),
                clientMode = "playback",
            )
            first.send("an ordinary one")
            runCurrent()
            process.cancel()

            val online = FakeMessages()
            outbox(online, disk()).hydrate()
            settle()

            assertEquals(
                mapOf("read to me" to "playback", "an ordinary one" to null),
                online.posted.associate { it.text to it.clientMode },
            )
        }

    @Test
    fun aRetryAfterATransportFailureReusesTheClientId() =
        runTest {
            val gateway = FakeMessages().apply { failWith = ApiError.Transport("offline", IOException()) }
            val outbox = outbox(gateway, InMemoryOutboxStorage())
            outbox.send("hello")
            runCurrent()
            gateway.failWith = null
            advanceTimeBy(2_000)
            runCurrent()
            assertEquals(2, gateway.posted.size)
            assertEquals(
                1,
                gateway.posted
                    .map { it.id }
                    .distinct()
                    .size,
            )
        }

    @Test
    fun tryingAgainGoesOutAtOnceWithWhatWaitsInFrontAndUnderTheSameIds() =
        runTest {
            val gateway = FakeMessages().apply { failWith = ApiError.Transport("away") }
            val outbox = outbox(gateway, InMemoryOutboxStorage())
            outbox.send("first")
            outbox.send("second")
            advanceTimeBy(20_000)
            val sessionId =
                (
                    outbox.entries.value
                        .first()
                        .target as OutboxTarget.Session
                ).sessionId

            fun states() =
                ComposerHub.pendingBubbles(sessionId, outbox.entries.value, SessionDelivery()).map { it.state }
            assertEquals(PendingState.Failed, states().first())
            val ids = outbox.entries.value.map { it.id }

            gateway.failWith = null
            gateway.posted.clear()
            outbox.retry(ids.last())
            runCurrent()

            assertEquals(ids, gateway.posted.map { it.id })
            assertTrue("an attempt may have arrived", gateway.posted.first().mayHaveLeft)
            assertEquals(listOf(PendingState.Queued, PendingState.Queued), states())
        }

    @Test
    fun aRefusalPutsTheMessageBackInItsComposerAndSaysSoOnce() =
        runTest {
            val failed = mutableListOf<OutboxEntry>()
            val drafts = DraftStore(backgroundScope, NoDrafts, "phone")
            val gateway = FakeMessages().apply { failWith = ApiError.Detail("Message too long", 413) }
            val outbox = outbox(gateway, InMemoryOutboxStorage(), onFailed = { failed += it }, drafts = drafts)
            outbox.send("x".repeat(10))
            settle()
            assertTrue(outbox.entries.value.isEmpty())
            assertEquals("x".repeat(10), drafts.get(failed.single().draftKey).text)
            assertEquals(1, gateway.posted.size)
            assertEquals(1, failed.size)
        }

    @Test
    fun anAcceptedMessageLeavesWhenTheTranscriptCountReachesIt() =
        runTest {
            val outbox = outbox(FakeMessages(), InMemoryOutboxStorage())
            outbox.enqueue(
                OutboxTarget.Session("s1"),
                "one",
                emptyList(),
                emptyList(),
                emptyList(),
                landsAtUserCount = 4,
            )
            settle()
            outbox.observeUserCount("s1", 3)
            assertEquals(1, outbox.entries.value.size)
            outbox.observeUserCount("s1", 4)
            assertTrue(outbox.entries.value.isEmpty())
        }

    @Test
    fun aListedMessageStaysUntilTheServerStopsListingIt() =
        runTest {
            val outbox = outbox(FakeMessages(), InMemoryOutboxStorage())
            outbox.send("one")
            settle()
            val messageId =
                outbox.entries.value
                    .single()
                    .result!!
                    .messageId
            advanceTimeBy(10_000)
            outbox.observePending("s1", setOf(messageId))
            assertEquals(1, outbox.entries.value.size)
            outbox.observePending("s1", emptySet())
            assertTrue(outbox.entries.value.isEmpty())
        }

    @Test
    fun theSendCarriesTheDraftVersionAndTheSeenMessage() =
        runTest {
            val gateway = FakeMessages()
            val outbox = outbox(gateway, InMemoryOutboxStorage())
            outbox.enqueue(
                OutboxTarget.Session("s1"),
                "hi",
                emptyList(),
                emptyList(),
                emptyList(),
                draftVersion = 12,
                seenMessageId = 345,
            )
            settle()
            assertEquals(12L, gateway.posted.single().draftVersion)
            assertEquals(345L, gateway.posted.single().seenMessageId)
        }

    private fun Outbox.startSession(text: String) =
        enqueue(
            OutboxTarget.NewSession(
                sessionType = null,
                workingDir = "/work",
                model = null,
                thinking = null,
                noMemory = false,
            ),
            text,
            emptyList(),
            emptyList(),
            emptyList(),
        )

    @Test
    fun aFirstMessageTheServerRefusesGoesBackIntoTheNewSessionDraftAndBlocksNothing() =
        runTest {
            val failed = mutableListOf<OutboxEntry>()
            val drafts = DraftStore(backgroundScope, NoDrafts, "phone")
            val gateway = FakeMessages().apply { failWith = ApiError.Detail("Folder not allowed", 400) }
            val outbox = outbox(gateway, InMemoryOutboxStorage(), onFailed = { failed += it }, drafts = drafts)
            outbox.startSession("first")
            settle()
            assertTrue(outbox.entries.value.isEmpty())
            assertEquals("first", drafts.get(NEW_DRAFT_KEY).text)
            assertEquals(1, failed.size)

            gateway.failWith = null
            outbox.startSession("second")
            settle()
            assertEquals(listOf("first", "second"), gateway.posted.map { it.text })
            assertEquals(
                "created",
                outbox.entries.value
                    .single()
                    .result!!
                    .sessionId,
            )
        }

    @Test
    fun aRefusedFirstMessageLeftOnDiskByAnEarlierProcessGoesBackIntoTheDraft() =
        runTest {
            val storage = InMemoryOutboxStorage()
            val gateway = FakeMessages()
            val stranded =
                OutboxEntry(
                    id = "old",
                    target = OutboxTarget.NewSession(null, "/work", null, null, false),
                    text = "stuck",
                    draftAttachmentIds = emptyList(),
                    inline = emptyList(),
                    supersededUploadIds = emptyList(),
                    state = OutboxState.Failed,
                    attempts = 1,
                    nextAttemptAtMs = 0,
                    lastError = "refused",
                    createdAtMs = 1,
                    result = null,
                )
            storage.put(stranded)
            val drafts = DraftStore(backgroundScope, NoDrafts, "phone")
            val outbox = outbox(gateway, storage, drafts = drafts)
            outbox.hydrate()
            settle()
            assertTrue(outbox.entries.value.isEmpty())
            assertEquals("stuck", drafts.get(NEW_DRAFT_KEY).text)
            assertTrue(gateway.posted.isEmpty())
        }

    @Test
    fun aMessageTheServerAcceptedAndThenWithdrewLeavesNoBubbleBehind() =
        runTest {
            val gateway = FakeMessages()
            val drafts = DraftStore(backgroundScope, NoDrafts, "phone")
            val outbox = outbox(gateway, InMemoryOutboxStorage(), drafts = drafts)
            outbox.send("hello")
            runCurrent()
            val entry = outbox.entries.value.single()
            assertTrue(entry.result != null)
            gateway.withdrawal = {
                WithdrawPendingResponse(
                    withdrawn = listOf(WithdrawnSend(entry.result!!.messageId, "hello", clientMessageId = entry.id)),
                    withdrawnClientIds = listOf(entry.id),
                    draftVersion = 2,
                )
            }

            val summary = outbox.pullBackAll("s1")

            assertEquals(1, summary.restored)
            assertEquals("hello", drafts.get("s1").text)
            assertTrue(outbox.entries.value.isEmpty())
        }

    @Test
    fun onlyAMessageThatNeverFoundAConnectionIsKnownToBeOnThisPhoneAlone() =
        runTest {
            suspend fun afterFailing(error: ApiError): OutboxEntry {
                val storage = InMemoryOutboxStorage()
                val outbox = outbox(FakeMessages().apply { failWith = error }, storage)
                outbox.startSession("first")
                runCurrent()
                return storage.loadAll().single()
            }
            val halfway = UnknownHostException().apply { addSuppressed(IOException("connection reset")) }

            assertFalse(afterFailing(ApiError.Transport("away", UnknownHostException())).mayHaveLeft)
            assertFalse(afterFailing(ApiError.Transport("away", ConnectException())).mayHaveLeft)
            assertTrue(afterFailing(ApiError.Transport("slow", SocketTimeoutException())).mayHaveLeft)
            assertTrue(afterFailing(ApiError.Transport("retried", halfway)).mayHaveLeft)
            assertTrue(afterFailing(ApiError.Http(503, "Service Unavailable")).mayHaveLeft)
        }
}
