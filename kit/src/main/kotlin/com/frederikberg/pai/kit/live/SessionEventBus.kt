package com.frederikberg.pai.kit.live

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** One event of an open session's stream, with the session it belongs to. */
data class SessionBusEvent(
    val sessionId: String,
    val event: SessionEvent,
)

/**
 * Hands what an open session's stream says to the parts of the app that do not show the transcript:
 * the session list reads `status` (the live dot), the draft store reads `draft`. The store that shows
 * a session is the only one that opens its stream and publishes here; nobody else opens a session
 * stream. Nothing is replayed: a reader that starts later reads the session over REST first.
 */
class SessionEventBus {
    private val _events =
        MutableSharedFlow<SessionBusEvent>(extraBufferCapacity = BUFFER, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    val events: SharedFlow<SessionBusEvent> = _events.asSharedFlow()

    fun publish(
        sessionId: String,
        event: SessionEvent,
    ) {
        _events.tryEmit(SessionBusEvent(sessionId, event))
    }

    private companion object {
        const val BUFFER = 64
    }
}
