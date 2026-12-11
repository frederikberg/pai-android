package com.frederikberg.pai.kit.terminal

import com.frederikberg.pai.kit.api.TerminalScroll
import com.frederikberg.pai.kit.live.ConnectionState
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The two writes the terminal makes; the real one is `ApiClient`'s `sendTerminalInput` and `sendTerminalScroll`. */
interface TerminalRemote {
    suspend fun input(
        data: String,
        literal: Boolean,
    )

    suspend fun scroll(direction: TerminalScroll)
}

/** What the screen draws. */
data class TerminalState(
    val pane: TerminalPaneState = TerminalPaneState.Initial,
    /** Connected right now, for the dot. [visiblyConnected] is what the label says (a brief reconnect stays unmentioned). */
    val connected: Boolean = false,
    val visiblyConnected: Boolean = true,
    val activity: TerminalActivity = TerminalActivity(),
)

/**
 * One open terminal: folds the stream's frames into the pane, tracks how long the stream has been quiet,
 * and sends keys and scroll requests. It lives while its screen does; [close] ends the stream, because
 * the agent only captures the pane while somebody watches.
 */
class TerminalStore(
    private val scope: CoroutineScope,
    private val stream: TerminalStream,
    private val remote: TerminalRemote,
    private val clockMs: () -> Long = System::currentTimeMillis,
    /** How the stream is ended: the connection's own `closeTerminal`, which also forgets it. */
    private val closeStream: (TerminalStream) -> Unit = TerminalStream::close,
) {
    private val _state = MutableStateFlow(TerminalState())
    val state: StateFlow<TerminalState> = _state.asStateFlow()

    private val _failures =
        MutableSharedFlow<String>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** A key or scroll the server did not take, in words for the person. */
    val failures: SharedFlow<String> = _failures.asSharedFlow()

    private val jobs = mutableListOf<Job>()

    /** Collects first, connects after: the stream replays nothing. */
    fun start() {
        jobs +=
            scope.launch {
                stream.events.collect { chunk ->
                    _state.update { it.copy(pane = it.pane.applying(chunk), activity = it.activity.event(clockMs())) }
                }
            }
        jobs +=
            scope.launch {
                stream.activity.collect {
                    _state.update {
                        it.copy(
                            activity = it.activity.event(clockMs()),
                        )
                    }
                }
            }
        jobs +=
            scope.launch {
                stream.connectionState.collect { connection ->
                    val connected = connection == ConnectionState.Connected
                    _state.update {
                        it.copy(
                            connected = connected,
                            activity = if (connected) it.activity.connected(clockMs()) else it.activity.disconnected(),
                        )
                    }
                }
            }
        jobs +=
            scope.launch {
                stream.visibleConnectionState.collect { visible ->
                    _state.update { it.copy(visiblyConnected = visible == ConnectionState.Connected) }
                }
            }
        stream.connect()
    }

    /** Ends the stream and the collection around it. */
    fun close() {
        closeStream(stream)
        jobs.forEach { it.cancel() }
        jobs.clear()
    }

    /**
     * Types [data] into the pane. True once the server took it; false, with the reason on [failures],
     * when it did not, so a caller keeps the text it was about to clear.
     */
    suspend fun sendInput(
        data: String,
        literal: Boolean = false,
    ): Boolean = attempt { remote.input(data, literal) }

    /** Pages through the capture's scrollback or returns to the tail; the new frame arrives on the stream. */
    suspend fun scroll(direction: TerminalScroll): Boolean = attempt { remote.scroll(direction) }

    private suspend fun attempt(call: suspend () -> Unit): Boolean =
        try {
            call()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _failures.tryEmit(e.userMessage)
            false
        }
}
