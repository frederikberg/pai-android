package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.PostMessageResponse
import com.frederikberg.pai.contract.WithdrawPendingResponse
import com.frederikberg.pai.kit.cache.FileDiskStore
import com.frederikberg.pai.kit.drafts.AttachmentGateway
import com.frederikberg.pai.kit.drafts.AttachmentStore
import com.frederikberg.pai.kit.drafts.DraftGateway
import com.frederikberg.pai.kit.drafts.DraftStore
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class OutboxTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** A server whose answer the test sets; it records every send by its client id. */
    private class FakeMessages : MessageGateway {
        val posted = mutableListOf<OutboxEntry>()
        var failWith: ApiError? = null
        var nextMessageId = 100L

        override suspend fun post(entry: OutboxEntry): PostMessageResponse {
            posted += entry
            failWith?.let { throw it }
            val sessionId = (entry.target as? OutboxTarget.Session)?.sessionId ?: "created"
            return PostMessageResponse(sessionId, nextMessageId++, draftVersion = 7)
        }

        override suspend fun withdrawPending(
            sessionId: String,
            clientMessageIds: List<String>,
        ) = WithdrawPendingResponse(draftVersion = 1)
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
    }

    private fun TestScope.outbox(
        gateway: MessageGateway,
        storage: OutboxStorage,
        onFailed: (OutboxEntry) -> Unit = {},
        scope: CoroutineScope = backgroundScope,
    ): Outbox {
        val drafts = DraftStore(scope, NoDrafts, "phone")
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
    fun aRefusalStopsTheMessageAndSaysSoOnce() =
        runTest {
            val failed = mutableListOf<OutboxEntry>()
            val gateway = FakeMessages().apply { failWith = ApiError.Detail("Message too long", 413) }
            val outbox = outbox(gateway, InMemoryOutboxStorage(), onFailed = { failed += it })
            outbox.send("x".repeat(10))
            settle()
            assertEquals(
                OutboxState.Failed,
                outbox.entries.value
                    .single()
                    .state,
            )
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
}
