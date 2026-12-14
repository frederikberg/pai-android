package com.frederikberg.pai.kit.session

import com.frederikberg.pai.kit.cache.InMemoryDiskStore
import com.frederikberg.pai.kit.composer.DiskOutboxStorage
import com.frederikberg.pai.kit.composer.OutboxEntry
import com.frederikberg.pai.kit.composer.OutboxResult
import com.frederikberg.pai.kit.composer.OutboxState
import com.frederikberg.pai.kit.composer.OutboxTarget
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class KeptWorkTest {
    private val files = InMemoryDiskStore()
    private val owner = InMemoryDiskStore()
    private var discards = 0
    private val kept = KeptWork(files, owner) { discards++ }

    private fun entry(
        id: String,
        result: OutboxResult? = null,
    ) = OutboxEntry(
        id = id,
        target = OutboxTarget.Session("s"),
        text = "hello",
        draftAttachmentIds = emptyList(),
        inline = emptyList(),
        supersededUploadIds = emptyList(),
        state = OutboxState.Queued,
        attempts = 0,
        nextAttemptAtMs = 0,
        lastError = null,
        createdAtMs = 1,
        result = result,
    )

    @Test
    fun theWorkStaysForTheAccountThatLeftIt() {
        kept.signedInAs("alice")
        discards = 0

        kept.signedInAs("alice")

        assertEquals(0, discards)
    }

    @Test
    fun anotherAccountDoesNotInheritItAndBecomesTheOwner() {
        kept.signedInAs("alice")
        discards = 0

        kept.signedInAs("bob")
        assertEquals(1, discards)

        kept.signedInAs("bob")
        assertEquals(1, discards)
    }

    @Test
    fun workWithNoOwnerOnRecordIsNotHandedToAnyone() {
        kept.signedInAs("alice")
        owner.clear()
        discards = 0

        kept.signedInAs("alice")

        assertEquals(1, discards)
    }

    @Test
    fun adoptingNeverReplacesAnOwner() {
        kept.signedInAs("alice")
        kept.adopt("bob")
        discards = 0

        kept.signedInAs("alice")

        assertEquals(0, discards)
    }

    @Test
    fun countsOnlyMessagesTheServerHasNotTaken() {
        val storage = DiskOutboxStorage(files)
        runBlocking {
            storage.put(entry("a"))
            storage.put(entry("b"))
            storage.put(entry("c", OutboxResult("s", 7, 1)))
            kept.countWaiting()
        }

        assertEquals(Waiting(messages = 2, drafts = 0), kept.waiting.value)
    }
}
