package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.PendingSend
import com.frederikberg.pai.contract.SseStatusEvent
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.drafts.PickedFile

/** Where a queued message is going; carried on the entry, so leaving the screen while it is queued costs nothing. */
sealed interface OutboxTarget {
    /** What entries of one target share: they go out strictly in order, and two targets never wait on each other. */
    val key: String

    /** The draft the message came from, so "put back in the composer" knows where to put it. */
    val draftKey: String

    data class Session(
        val sessionId: String,
    ) : OutboxTarget {
        override val key get() = "session:$sessionId"
        override val draftKey get() = sessionId
    }

    /** A session the message itself creates, with the launch choices of the new-session screen. */
    data class NewSession(
        val sessionType: String?,
        val workingDir: String?,
        val model: String?,
        val thinking: String?,
        val noMemory: Boolean,
        /** The namespace a guest's ultra-fast chat is filed in; null where the server decides. */
        val namespace: String? = null,
    ) : OutboxTarget {
        override val key get() = "new"
        override val draftKey get() = NEW_DRAFT_KEY
    }
}

enum class OutboxState { Queued, Sending, Sent, Failed }

/** What the server answered once it took the message over. */
data class OutboxResult(
    val sessionId: String,
    val messageId: Long,
    val atMs: Long,
)

/**
 * One message on its way to the server. [id] is the `client_message_id` the server honours: minted once,
 * when Send is pressed, and never again, because a retry under a fresh id is a duplicate message.
 */
data class OutboxEntry(
    val id: String,
    val target: OutboxTarget,
    val text: String,
    /** Files already uploaded onto the draft: the send claims exactly these. */
    val draftAttachmentIds: List<String>,
    /** Files whose bytes never reached the server, travelling with the send. */
    val inline: List<PickedFile>,
    /** The draft uploads [inline] stands in for; each may still land, so the send names them for the server to drop. */
    val supersededUploadIds: List<String>,
    val state: OutboxState,
    val attempts: Int,
    /** The worker never picks an entry up before this (epoch ms). */
    val nextAttemptAtMs: Long,
    val lastError: String?,
    val createdAtMs: Long,
    val result: OutboxResult?,
    /** The draft version the composer had reconciled with at Send; the server empties the draft only of what this send consumed. */
    val draftVersion: Long? = null,
    /** The newest transcript entry the person was shown at Send. */
    val seenMessageId: Long? = null,
    /**
     * How many of the session's own `user` entries the transcript must hold before this message is
     * one of them: the count at Send plus the messages queued ahead of it. Text is never compared,
     * because Claude rewrites what it stores.
     */
    val landsAtUserCount: Int = 0,
    /** How the message was captured, fixed at Send and kept through every retry; null for an ordinary message. */
    val clientMode: String? = null,
) {
    val draftKey: String get() = target.draftKey

    /** Every draft row this entry accounts for, whichever way its file travels. */
    val namedRows: List<String> get() = draftAttachmentIds + supersededUploadIds

    /**
     * Whether a request carrying this entry may have reached the server: one is in the air, or an earlier
     * one failed without an answer. The only entries that cannot are those no request was ever issued for.
     */
    val mayHaveLeft: Boolean get() = state == OutboxState.Sending || attempts > 0

    /**
     * Whether a message the server refused goes straight back into its composer. A first message has no
     * bubble to retry or discard from, and a stopped one would hold every later new session behind it.
     */
    val returnsToComposerWhenRefused: Boolean get() = target is OutboxTarget.NewSession
}

/** Where the outbox keeps entries across a process death. */
interface OutboxStorage {
    suspend fun loadAll(): List<OutboxEntry>

    suspend fun put(entry: OutboxEntry)

    suspend fun remove(id: String)

    /** Sign-out: a message belongs to the account it was written under. */
    suspend fun clear()
}

class InMemoryOutboxStorage : OutboxStorage {
    private val entries = LinkedHashMap<String, OutboxEntry>()

    override suspend fun loadAll() = synchronized(entries) { entries.values.toList() }

    override suspend fun put(entry: OutboxEntry) {
        synchronized(entries) { entries[entry.id] = entry }
    }

    override suspend fun remove(id: String) {
        synchronized(entries) { entries.remove(id) }
    }

    override suspend fun clear() = synchronized(entries) { entries.clear() }
}

/** Which sends of a session the server lists as accepted and not yet delivered, from its `status` event. */
data class SessionDelivery(
    val queuedTexts: List<String> = emptyList(),
    val pendingSends: List<PendingSend> = emptyList(),
    val lastError: String? = null,
) {
    val hasQueued: Boolean get() = queuedTexts.isNotEmpty() || pendingSends.isNotEmpty()

    companion object {
        fun of(status: SseStatusEvent) =
            SessionDelivery(status.queuedTexts, status.pendingSends, status.lastError)
    }
}
