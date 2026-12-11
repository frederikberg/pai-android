package com.frederikberg.pai.kit.subagents

import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SubagentMessageLands
import com.frederikberg.pai.contract.SubagentNudge
import com.frederikberg.pai.contract.SubagentNudgeState

/**
 * The words the subagent bar speaks, one rule per fact: when a message reaches the agent, what Stop
 * does, and how far a listed row got. Everything is chosen from what the controls said; the bar
 * derives nothing else.
 */
object SubagentBarPresenter {
    /** What Send does, by when a message sent now lands. Null when the server names no moment. */
    fun sendHint(lands: SubagentMessageLands?): String? =
        when (lands) {
            SubagentMessageLands.NextToolRound -> "Send reaches it after its current step, while it keeps working."
            SubagentMessageLands.EndOfTurn -> "Send reaches it only when it finishes what it is doing now."
            SubagentMessageLands.Now -> "It is not working: Send wakes it with your message."
            else -> null
        }

    /** What Stop does; with text typed it is Stop & send. */
    fun stopHint(hasText: Boolean): String =
        if (hasText) {
            "Stop & send ends what it is doing now; it keeps everything and continues with your message."
        } else {
            "Stop ends what it is doing now; it keeps everything, and a message later resumes it."
        }

    /** The line beside End agent, which stops a foreground agent for good. */
    fun endHint(
        confirming: Boolean,
        label: String,
    ): String =
        if (confirming) {
            "End $label for good? Its conversation goes on without it."
        } else {
            "End agent stops it for good; its conversation then goes on without it."
        }

    fun stateLabel(state: SubagentNudgeState): String =
        when (state) {
            SubagentNudgeState.Queued -> "Queued"
            SubagentNudgeState.Stopped -> "Stopped"
            SubagentNudgeState.Relayed -> "Passed on"
            SubagentNudgeState.Delivered -> "Delivered"
            SubagentNudgeState.Failed -> "Failed"
            SubagentNudgeState.Withdrawn -> "Withdrawn"
            else -> state.raw.replaceFirstChar { it.uppercase() }
        }

    /** Whether the row reads as finished successfully: a delivered message, or a stop with no message left to pass on. */
    fun isDone(nudge: SubagentNudge): Boolean =
        nudge.state == SubagentNudgeState.Delivered ||
            (nudge.state == SubagentNudgeState.Stopped && nudge.text.isEmpty())

    /** When a passed-on message reaches the agent, said after it while it waits. */
    fun waitingNote(nudge: SubagentNudge): String? {
        if (nudge.state != SubagentNudgeState.Relayed) return null
        return when (nudge.lands) {
            SubagentMessageLands.NextToolRound -> "reaches it after its current step"
            SubagentMessageLands.EndOfTurn -> "reaches it when it finishes what it is doing"
            SubagentMessageLands.Now -> "reaches it as it wakes"
            else -> null
        }
    }

    /**
     * The text of a row with what happened to it: the words (an interrupt without any reads "no
     * message"), then the wait, the failure's reason and the conversation's rewording.
     */
    fun detail(nudge: SubagentNudge): String {
        val parts = mutableListOf(nudge.text.ifEmpty { "no message" })
        waitingNote(nudge)?.let { parts += it }
        if (nudge.state == SubagentNudgeState.Failed && !nudge.error.isNullOrEmpty()) parts += nudge.error.orEmpty()
        val line = parts.joinToString(" — ")
        return if (nudge.reworded) "$line (the conversation reworded it)" else line
    }
}

/** A subagent's label: its name, else its description, else its type; null when it has none. */
val Session.subagentLabel: String?
    get() = listOf(subagentName, subagentDescription, subagentType).firstOrNull { it != null }
