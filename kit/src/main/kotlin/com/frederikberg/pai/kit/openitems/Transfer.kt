package com.frederikberg.pai.kit.openitems

import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemOwner
import com.frederikberg.pai.contract.OpenItemOwnerKind
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.contract.SessionState
import com.frederikberg.pai.kit.sessions.SessionRows

/** Where a free open item moves: a session, or the slot the next new session takes over. */
sealed interface TransferTarget {
    data class ToSession(
        val sessionId: String,
    ) : TransferTarget

    data object NewSession : TransferTarget

    data object Nobody : TransferTarget

    companion object {
        /** The target that puts an item back with [owner], for an Undo. Null when no move can reach [owner]. */
        fun returningTo(owner: OpenItemOwner): TransferTarget? =
            when (owner.kind) {
                OpenItemOwnerKind.Session -> owner.sessionId?.let(::ToSession)
                OpenItemOwnerKind.New -> NewSession
                else -> null
            }
    }
}

/** A session the transfer sheet offers. */
data class TransferCandidate(
    val id: String,
    val title: String,
    /** Running now; a closed one can still own items. */
    val isLive: Boolean,
    val isScheduled: Boolean,
)

object TransferCandidates {
    /** Only a report's items move with the report. */
    fun canMove(item: OpenItem): Boolean = item.isOpen && item.report == null

    /**
     * The conversations the sheet lists: the one that owns the item left out, as are those closed off from the
     * person's other work, which could not act on it; those whose title holds [query] kept, the most recently
     * active first.
     */
    fun list(
        sessions: List<Session>,
        excluding: String?,
        query: String,
    ): List<TransferCandidate> {
        val needle = query.trim().lowercase()
        return sessions
            .filter {
                it.id != excluding && !it.closedWorld && (it.kind == null || it.kind == SessionKind.Conversation)
            }.map { it to (SessionRows.title(it) ?: "New session") }
            .filter { (_, title) -> needle.isEmpty() || needle in title.lowercase() }
            .sortedByDescending { (session, _) -> SessionRows.activityAt(session).orEmpty() }
            .map { (session, title) ->
                TransferCandidate(session.id, title, session.state != SessionState.Closed, session.taskId != null)
            }
    }
}
