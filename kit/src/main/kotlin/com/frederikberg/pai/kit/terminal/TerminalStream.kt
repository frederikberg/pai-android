package com.frederikberg.pai.kit.terminal

import com.frederikberg.pai.kit.live.SseCallbacks
import com.frederikberg.pai.kit.live.SseClient
import com.frederikberg.pai.kit.live.TypedStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * One session's terminal: `GET /api/session/{id}/terminal`. No cursor and no replay: every frame is the
 * whole pane, so a reconnect needs nothing but a new connection, and the first frame after it repaints
 * everything.
 */
class TerminalStream private constructor(
    scope: CoroutineScope,
    private val pulses: MutableSharedFlow<Unit>,
    clientFactory: (SseCallbacks) -> SseClient,
) : TypedStream<TerminalFrameChunk>(
        scope,
        { record -> TerminalFrameChunk.from(record) },
        { callbacks ->
            clientFactory(
                object : SseCallbacks by callbacks {
                    override fun onActivity() {
                        pulses.tryEmit(Unit)
                    }
                },
            )
        },
    ) {
    constructor(scope: CoroutineScope, clientFactory: (SseCallbacks) -> SseClient) :
        this(
            scope,
            MutableSharedFlow(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST),
            clientFactory,
        )

    /** Emits whenever bytes arrive, the server's idle ping included: a quiet pane is told apart from a dead connection by this. */
    val activity: SharedFlow<Unit> = pulses.asSharedFlow()

    companion object {
        fun pathOf(sessionId: String) = "/session/$sessionId/terminal"
    }
}
