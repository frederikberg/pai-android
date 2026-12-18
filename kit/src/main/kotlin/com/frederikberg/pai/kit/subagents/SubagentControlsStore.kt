package com.frederikberg.pai.kit.subagents

import com.frederikberg.pai.contract.SubagentControls
import com.frederikberg.pai.contract.SubagentControlsResponse
import com.frederikberg.pai.contract.SubagentInterruptResponse
import com.frederikberg.pai.contract.SubagentNudge
import com.frederikberg.pai.contract.SubagentNudgeResponse
import com.frederikberg.pai.kit.api.getSubagentControls
import com.frederikberg.pai.kit.api.interruptSubagent
import com.frederikberg.pai.kit.api.sendSubagentNudge
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

/** The server calls the subagent bar needs, as an interface so a test can answer them. */
interface SubagentRemote {
    suspend fun controls(sessionId: String): SubagentControlsResponse

    suspend fun nudge(
        sessionId: String,
        text: String,
    ): SubagentNudgeResponse

    suspend fun interrupt(
        sessionId: String,
        text: String,
    ): SubagentInterruptResponse
}

class ApiSubagentRemote(
    private val api: ApiClient,
) : SubagentRemote {
    override suspend fun controls(sessionId: String) = api.getSubagentControls(sessionId)

    override suspend fun nudge(
        sessionId: String,
        text: String,
    ) = api.sendSubagentNudge(sessionId, text)

    override suspend fun interrupt(
        sessionId: String,
        text: String,
    ) = api.interruptSubagent(sessionId, text)
}

data class SubagentControlsState(
    val response: SubagentControlsResponse? = null,
    /** Why the read failed, shown only while there is nothing to show. */
    val loadError: String? = null,
    val isSending: Boolean = false,
    val isStopping: Boolean = false,
    /** The last send or interrupt that failed, for a notice. */
    val actionError: String? = null,
    /** A foreground agent is ended only after this confirm: it cannot be continued. */
    val isConfirmingEnd: Boolean = false,
    /** What is typed for the agent, kept while the reader moves between a session's agents. */
    val text: String = "",
) {
    val controls: SubagentControls? get() = response?.controls

    /** The last few messages, oldest first. */
    val listedNudges: List<SubagentNudge>
        get() = response?.nudges.orEmpty().takeLast(LISTED_NUDGES)

    val hasPending: Boolean get() = response?.nudges?.any { it.isInFlight } == true

    /** What the typed text says once trimmed; empty means nothing to send. */
    val typedMessage: String get() = text.trim()

    /** An agent its conversation waits on: no message box, and the stop ends it for good. */
    val endsForGood: Boolean get() = controls?.let { it.canInterrupt && !it.canResumeAfterInterrupt } == true

    val isBusy: Boolean get() = isSending || isStopping

    val canSend: Boolean get() = typedMessage.isNotEmpty() && !isBusy

    companion object {
        /** How many past messages stay listed above the field. */
        const val LISTED_NUDGES = 3
    }
}

/**
 * What the bar under a subagent's transcript offers and shows. A subagent cannot be written to
 * directly, so a message goes through its conversation and shows how far it got; Stop stops this one
 * agent and nothing else, its conversation doing it, and the text typed, if any, rides along and
 * resumes it ("Stop & send"). Everything offered is what the controls route says, never worked out
 * here. Nothing arrives on the agent's own stream when those answers change, so the store is read
 * again on opening, whenever the screen reports that the agent's or its conversation's row moved
 * ([refresh]), every [POLL_MS] while a message is still on its way ([pollWhilePending]), and after a
 * send or a stop. Writes run in [scope], so leaving the screen does not abandon one.
 */
class SubagentControlsStore(
    private val sessionId: String,
    private val remote: SubagentRemote,
    private val scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow(SubagentControlsState())
    val state: StateFlow<SubagentControlsState> = mutableState.asStateFlow()
    private val latestRead = AtomicInteger()

    /** Reads the controls again. An answer that arrives after a newer read started is dropped. */
    suspend fun refresh() {
        val mine = latestRead.incrementAndGet()
        try {
            val next = remote.controls(sessionId)
            if (mine == latestRead.get()) mutableState.update { it.copy(response = next, loadError = null) }
        } catch (error: CancellationException) {
            throw error
        } catch (error: ApiError) {
            if (mine == latestRead.get()) {
                mutableState.update { it.copy(loadError = error.userMessage) }
            }
        }
    }

    /** Reads again every [POLL_MS] for as long as a message is on its way; the screen cancels it when that ends. */
    suspend fun pollWhilePending() {
        while (state.value.hasPending) {
            delay(POLL_MS)
            refresh()
        }
    }

    fun setText(text: String) = mutableState.update { it.copy(text = text) }

    fun setConfirmingEnd(confirming: Boolean) = mutableState.update { it.copy(isConfirmingEnd = confirming) }

    fun clearActionError() = mutableState.update { it.copy(actionError = null) }

    /** Sends the typed text. A failure keeps the text for another try. */
    fun send() {
        val current = state.value
        val message = current.typedMessage
        if (message.isEmpty() || current.isBusy) return
        mutableState.update { it.copy(isSending = true, actionError = null) }
        scope.launch {
            try {
                remote.nudge(sessionId, message)
                // Words typed while it was on its way were not sent and stay.
                mutableState.update { if (it.typedMessage == message) it.copy(text = "") else it }
                refresh()
            } catch (error: CancellationException) {
                throw error
            } catch (error: ApiError) {
                mutableState.update { it.copy(actionError = error.userMessage) }
            } finally {
                mutableState.update { it.copy(isSending = false) }
            }
        }
    }

    /**
     * Stops this agent; the typed text, if any, goes with it and resumes the agent. The text is
     * cleared once the stop was accepted and kept on a failure. A foreground agent takes no text (it
     * is ended, not resumed) and leaves the typed words alone. The controls are read again either way.
     */
    fun stop() {
        val current = state.value
        if (current.isBusy) return
        val takesText = current.controls?.canNudge == true
        val message = if (takesText) current.typedMessage else ""
        mutableState.update { it.copy(isStopping = true, actionError = null) }
        scope.launch {
            try {
                remote.interrupt(sessionId, message)
                mutableState.update {
                    it.copy(
                        text =
                            if (takesText &&
                                it.typedMessage == message
                            ) {
                                ""
                            } else {
                                it.text
                            },
                        isConfirmingEnd = false,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: ApiError) {
                mutableState.update { it.copy(actionError = error.userMessage) }
            } finally {
                mutableState.update { it.copy(isStopping = false) }
            }
            refresh()
        }
    }

    companion object {
        const val POLL_MS = 3_000L
    }
}
