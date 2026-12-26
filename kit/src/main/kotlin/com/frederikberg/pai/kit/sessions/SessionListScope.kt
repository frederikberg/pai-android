package com.frederikberg.pai.kit.sessions

import com.frederikberg.pai.contract.Session

/**
 * Which sessions the list is about. The three are exclusive views over the same sessions, not filters
 * layered on one another; "hide closed" and the search narrow further within the chosen one.
 */
enum class SessionListScope(
    val wire: String,
) {
    /** Sessions the person started: scheduled-task sessions are left out. The default. */
    Manual("manual"),

    /** Only the sessions a scheduled task started. */
    Scheduled("scheduled"),

    /** Every session, scheduled-task sessions included. */
    Both("both"),
    ;

    /** A scheduled session carries the id of the task that started it. */
    fun includes(session: Session): Boolean =
        when (this) {
            Manual -> session.taskId == null
            Scheduled -> session.taskId != null
            Both -> true
        }

    companion object {
        fun of(wire: String?): SessionListScope = entries.firstOrNull { it.wire == wire } ?: Manual
    }
}

/** What the list keeps across launches: the scope, whether closed sessions are left out, and whether hidden ones are shown. */
interface SessionListSettings {
    var scope: SessionListScope
    var hideClosed: Boolean
    var showHidden: Boolean
}

/** Settings that live as long as the object, for tests and for a fixture run. */
class InMemorySessionListSettings(
    override var scope: SessionListScope = SessionListScope.Manual,
    override var hideClosed: Boolean = false,
    override var showHidden: Boolean = false,
) : SessionListSettings
