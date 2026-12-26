package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `decision` (`D7`, the agent needs an answer) or `act` (a suggestion, `S7`, nobody waits). */
@Serializable
@JvmInline
value class OpenItemKind(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Decision = OpenItemKind("decision")
        val Act = OpenItemKind("act")
        val known: Set<String> = setOf(Decision, Act).map { it.raw }.toSet()
    }
}

/**
 * Where an open item stands. Every state but `open` is final except `dismissed` and `todo`, which the
 * reader can reopen; `expired` is a suggestion nobody picked, 30 days after its report was filed.
 */
@Serializable
@JvmInline
value class OpenItemState(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Open = OpenItemState("open")
        val Answered = OpenItemState("answered")
        val Withdrawn = OpenItemState("withdrawn")
        val Moved = OpenItemState("moved")
        val Dismissed = OpenItemState("dismissed")
        val Todo = OpenItemState("todo")
        val Expired = OpenItemState("expired")
        val known: Set<String> =
            setOf(
                Open,
                Answered,
                Withdrawn,
                Moved,
                Dismissed,
                Todo,
                Expired,
            ).map { it.raw }.toSet()
    }
}

/** Which kind of owner holds an item: a session, the slot (`new`, the next session started) or nobody (`none`). */
@Serializable
@JvmInline
value class OpenItemOwnerKind(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Session = OpenItemOwnerKind("session")
        val New = OpenItemOwnerKind("new")
        val None = OpenItemOwnerKind("none")
        val known: Set<String> = setOf(Session, New, None).map { it.raw }.toSet()
    }
}

/** Who owns an open item or a report. The session fields are all null for the slot and for nobody. */
@Serializable
data class OpenItemOwner(
    val kind: OpenItemOwnerKind = OpenItemOwnerKind.None,
    @SerialName("session_id") val sessionId: String? = null,
    @SerialName("session_title") val sessionTitle: String? = null,
    /** `starting`, `ready`, `blocked`, `attention` or `closed`. */
    @SerialName("session_state") val sessionState: String? = null,
    /** The scheduled task the session runs for. */
    @SerialName("task_name") val taskName: String? = null,
    @SerialName("last_activity_at") val lastActivityAt: String? = null,
) {
    /** A session that is not running: there is no composer to write an answer into. */
    val isClosed: Boolean get() = sessionState == SessionState.Closed.raw
}

/** The report an open item belongs to. */
@Serializable
data class OpenItemReport(
    val id: String,
    val title: String,
    @SerialName("created_at") val createdAt: String = "",
)

/** Where a moved item lives on: its owner session and number there, both null while the slot or nobody holds it. */
@Serializable
data class DecisionMovedTo(
    @SerialName("session_id") val sessionId: String? = null,
    @SerialName("session_title") val sessionTitle: String? = null,
    val number: Int? = null,
)

/**
 * One decision or suggestion (`GET /api/open-items`): the same object for both kinds, owned by a
 * session, the slot or nobody. A pick is the answer the reader chose and has not sent; it lives on the
 * server, and Add to message writes it as a line into the owner's draft.
 */
@Serializable
data class OpenItem(
    val id: String,
    val kind: OpenItemKind = OpenItemKind.Decision,
    /** `D7` or `S7`; null while nobody owns it. */
    val label: String? = null,
    val number: Int? = null,
    val title: String,
    /** Short markdown: what it is and what each answer changes. */
    val context: String = "",
    val recommendation: String = "",
    /** The answers offered as buttons; a free-text answer is always possible. A suggestion's is `Do it`. */
    val options: List<String> = emptyList(),
    /** The agent's work waits for the answer. */
    val blocks: Boolean = false,
    val state: OpenItemState = OpenItemState.Open,
    /** The reader's words once answered, dismissed with a note or made a todo. */
    val answer: String? = null,
    val pick: String? = null,
    @SerialName("picked_at") val pickedAt: String? = null,
    @SerialName("todo_id") val todoId: String? = null,
    val owner: OpenItemOwner = OpenItemOwner(),
    /** The namespace's slug; null is the owner's own. */
    val namespace: String? = null,
    /** For a question waiting for the next new session: the session it came from. */
    @SerialName("came_from") val cameFrom: OpenItemCameFrom? = null,
    val report: OpenItemReport? = null,
    /** Its element's `id` in the report's page. */
    @SerialName("report_key") val reportKey: String? = null,
    @SerialName("moved_to") val movedTo: DecisionMovedTo? = null,
    /** The assistant message whose decision block this is, and which of its blocks (0 the first). */
    @SerialName("message_id") val messageId: Long? = null,
    @SerialName("message_position") val messagePosition: Int? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("resolved_at") val resolvedAt: String? = null,
)

/** The session a question left for the next new session. */
@Serializable
data class OpenItemCameFrom(
    @SerialName("session_id") val sessionId: String,
    @SerialName("session_title") val sessionTitle: String? = null,
)

/** How many items of each kind are open across the caller's namespaces. */
@Serializable
data class OpenItemCounts(
    val decisions: Int = 0,
    val acts: Int = 0,
)

/** `GET /api/open-items`. */
@Serializable
data class OpenItemsResponse(
    val items: List<OpenItem> = emptyList(),
    val counts: OpenItemCounts = OpenItemCounts(),
)

/** What a write on one item answers: `{item}`. */
@Serializable
data class OpenItemResponse(
    val item: OpenItem,
)
