package com.frederikberg.pai.kit.composer

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** Where a message the person sent stands while the transcript does not hold it yet. */
enum class PendingState {
    /** On its way, or waiting on this phone to be sent. */
    Sending,

    /** Accepted by the server and waiting for the session to take it. */
    Queued,

    /** Not sent; it stays until the person sends it again or pulls it back. */
    Failed,
}

/** One such message, as the transcript draws it below the last entry. */
data class PendingBubble(
    /** What [PendingSends.pullBack] takes. */
    val id: String,
    val text: String,
    val state: PendingState,
    /** Whether pulling it back can still keep it from being delivered. */
    val canPullBack: Boolean,
    val attachmentCount: Int = 0,
    /** The server's id for this send once it accepted it; the key the server's own pending list and the delivered message share. */
    val outboxId: Long? = null,
)

/**
 * What the person sent into a session that the transcript does not show yet: messages waiting on
 * this phone or accepted by the server and not delivered. The transcript draws them as bubbles; it
 * never decides itself when one has landed.
 */
interface PendingSends {
    fun pending(sessionId: String): Flow<List<PendingBubble>>

    /** Takes the message back into the composer, if it has not been delivered. */
    fun pullBack(id: String)
}

/** Pending messages set by hand, for tests and for screens built before the composer. */
class InMemoryPendingSends : PendingSends {
    private val bySession = MutableStateFlow<Map<String, List<PendingBubble>>>(emptyMap())
    private val _pulledBack = mutableListOf<String>()

    /** Every id [pullBack] was called with, oldest first. */
    val pulledBack: List<String> get() = synchronized(_pulledBack) { _pulledBack.toList() }

    fun set(
        sessionId: String,
        bubbles: List<PendingBubble>,
    ) {
        bySession.value = bySession.value + (sessionId to bubbles)
    }

    override fun pending(sessionId: String): Flow<List<PendingBubble>> = bySession.map { it[sessionId].orEmpty() }

    override fun pullBack(id: String) {
        synchronized(_pulledBack) { _pulledBack += id }
        bySession.value = bySession.value.mapValues { (_, bubbles) -> bubbles.filter { it.id != id } }
    }
}
