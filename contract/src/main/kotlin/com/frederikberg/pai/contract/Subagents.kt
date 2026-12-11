package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** When a message sent now reaches a subagent. */
@Serializable
@JvmInline
value class SubagentMessageLands(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        /** A running background agent reads it at its next tool round, mid-turn. */
        val NextToolRound = SubagentMessageLands("next_tool_round")

        /** A running teammate reads it only when its turn ends. */
        val EndOfTurn = SubagentMessageLands("end_of_turn")

        /** An agent that is not working: the message wakes it. */
        val Now = SubagentMessageLands("now")
        val known: Set<String> = setOf(NextToolRound, EndOfTurn, Now).map { it.raw }.toSet()
    }
}

/** What a subagent is doing, as its conversation reports it. */
@Serializable
@JvmInline
value class SubagentAgentState(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Running = SubagentAgentState("running")
        val Idle = SubagentAgentState("idle")
        val Stopped = SubagentAgentState("stopped")
        val Cancelled = SubagentAgentState("cancelled")
        val Unknown = SubagentAgentState("unknown")
        val known: Set<String> = setOf(Running, Idle, Stopped, Cancelled, Unknown).map { it.raw }.toSet()
    }
}

/** What became of one message or interrupt sent to a subagent. */
@Serializable
@JvmInline
value class SubagentNudgeState(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Queued = SubagentNudgeState("queued")
        val Stopped = SubagentNudgeState("stopped")
        val Relayed = SubagentNudgeState("relayed")
        val Delivered = SubagentNudgeState("delivered")
        val Failed = SubagentNudgeState("failed")
        val Withdrawn = SubagentNudgeState("withdrawn")
        val known: Set<String> = setOf(Queued, Stopped, Relayed, Delivered, Failed, Withdrawn).map { it.raw }.toSet()
    }
}

/** `message` is passed on as it is; `interrupt` stops the agent first, and its text, when there is one, resumes it. */
@Serializable
@JvmInline
value class SubagentNudgeKind(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Message = SubagentNudgeKind("message")
        val Interrupt = SubagentNudgeKind("interrupt")
        val known: Set<String> = setOf(Message, Interrupt).map { it.raw }.toSet()
    }
}

/** What a viewer may do with one subagent right now. Computed once by the server; shown, never derived. */
@Serializable
data class SubagentControls(
    /** A message typed for the agent can be sent (it is relayed through its conversation). */
    @SerialName("can_nudge") val canNudge: Boolean = false,
    @SerialName("can_interrupt") val canInterrupt: Boolean = false,
    /** False for an agent run in the foreground: an interrupt ends it for good. */
    @SerialName("can_resume_after_interrupt") val canResumeAfterInterrupt: Boolean = true,
    @SerialName("agent_state") val agentState: SubagentAgentState = SubagentAgentState.Unknown,
    @SerialName("message_lands") val messageLands: SubagentMessageLands? = null,
    /** Why the most relevant action is unavailable, in words for the reader. */
    val reason: String? = null,
)

/** One message or interrupt sent to a subagent through its conversation, and how far it got. */
@Serializable
data class SubagentNudge(
    val id: String,
    val kind: SubagentNudgeKind = SubagentNudgeKind.Message,
    /** Empty for an interrupt sent without a message. */
    val text: String = "",
    val state: SubagentNudgeState,
    /** `message_lands` as it was when this was sent. */
    val lands: SubagentMessageLands? = null,
    /** With `failed`: why. */
    val error: String? = null,
    /** The conversation passed on other words than the ones typed. */
    val reworded: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
) {
    /**
     * Still on its way, so the controls are worth reading again: in the outbox or relayed, or an
     * interrupt that stopped the agent and has a message left to pass on.
     */
    val isInFlight: Boolean
        get() =
            state == SubagentNudgeState.Queued ||
                state == SubagentNudgeState.Relayed ||
                (state == SubagentNudgeState.Stopped && text.isNotEmpty())
}

/** `GET /api/session/{id}/subagent-controls`: the controls, and the messages sent, oldest first. */
@Serializable
data class SubagentControlsResponse(
    val controls: SubagentControls,
    val nudges: List<SubagentNudge> = emptyList(),
)

/** `POST /api/session/{id}/subagent-nudge`: the row the message added to the list. */
@Serializable
data class SubagentNudgeResponse(
    val nudge: SubagentNudge,
)

/** `POST /api/session/{id}/subagent-interrupt`: [nudge] is null when a foreground agent was ended directly. */
@Serializable
data class SubagentInterruptResponse(
    val stopped: Boolean = false,
    val named: Boolean = false,
    val nudge: SubagentNudge? = null,
)
