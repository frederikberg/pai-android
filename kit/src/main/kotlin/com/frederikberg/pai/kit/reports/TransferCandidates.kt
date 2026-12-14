package com.frederikberg.pai.kit.reports

import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.contract.SessionState
import com.frederikberg.pai.kit.sessions.SessionRows

/** A session the transfer dialog offers. */
data class TransferCandidate(
    val id: String,
    val title: String,
    /** Running now; a closed one can still own a report. */
    val isLive: Boolean,
    val isScheduled: Boolean,
)

object TransferCandidates {
    /**
     * The conversations a report can move to: most recently active first, those whose title holds [query],
     * and not the session that owns the report now.
     */
    fun list(
        sessions: List<Session>,
        excluding: String?,
        query: String,
    ): List<TransferCandidate> {
        val needle = query.trim().lowercase()
        return sessions
            .filter { it.id != excluding && (it.kind == null || it.kind == SessionKind.Conversation) }
            .map { it to (SessionRows.title(it) ?: "New session") }
            .filter { (_, title) -> needle.isEmpty() || needle in title.lowercase() }
            .sortedByDescending { (session, _) -> session.lastActivityAt.orEmpty() }
            .map { (session, title) ->
                TransferCandidate(
                    id = session.id,
                    title = title,
                    isLive = session.state != SessionState.Closed,
                    isScheduled = session.taskId != null,
                )
            }
    }
}
