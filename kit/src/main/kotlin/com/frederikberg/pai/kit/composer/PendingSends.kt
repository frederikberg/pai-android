package com.frederikberg.pai.kit.composer

import kotlinx.coroutines.flow.Flow

/** Where a message the person sent stands while the transcript does not hold it yet. */
enum class PendingState {
    /** On its way, or waiting on this phone to be sent. */
    Sending,

    /** Accepted by the server and waiting for the session to take it. */
    Queued,

    /** Not sent: several attempts did not reach the server. It is tried again by itself, or at once by [PendingSends.retry]. */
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

    /** Tries a message that did not get through again now instead of at its next turn. */
    fun retry(id: String)
}
