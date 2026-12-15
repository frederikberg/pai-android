package com.frederikberg.pai.kit.sessions

import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionState
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/** What a closed session records about its close: [reason] as the server wrote it and [at], either may be missing. */
data class CloseNote(
    val reason: String?,
    val at: Instant?,
) {
    companion object {
        /** The note of a closed [session], or null for an open one (its row may still carry the last close) and for a close nobody recorded. */
        fun of(session: Session): CloseNote? {
            if (session.state != SessionState.Closed) return null
            val at =
                try {
                    session.closedAt?.let { OffsetDateTime.parse(it).toInstant() }
                } catch (_: DateTimeParseException) {
                    null
                }
            val reason = session.closeReason?.takeIf { it.isNotBlank() }
            return if (reason == null && at == null) null else CloseNote(reason, at)
        }
    }
}
