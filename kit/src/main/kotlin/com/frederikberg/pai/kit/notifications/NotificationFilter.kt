package com.frederikberg.pai.kit.notifications

import com.frederikberg.pai.kit.api.ScheduledChoice

/** Which rows of the Sessions kind a list shows: every one, only scheduled runs, or only the rest. */
enum class SourceChoice(
    val wire: String,
    val scheduled: ScheduledChoice?,
) {
    Any("any", null),
    Scheduled("only", ScheduledChoice.Only),
    NotScheduled("exclude", ScheduledChoice.Exclude),
    ;

    companion object {
        fun of(wire: String?): SourceChoice = entries.firstOrNull { it.wire == wire } ?: Any
    }
}

/** What the list shows: one kind (or all), a source choice under Sessions, and whether only unread rows count. */
data class NotificationFilter(
    val kindId: String = ALL,
    val source: SourceChoice = SourceChoice.Any,
    val unreadOnly: Boolean = false,
) {
    companion object {
        /** The chip that shows every kind. */
        const val ALL = "all"
        const val SESSIONS = "sessions"
    }
}

/**
 * Where the last filter is kept, on this phone only: a filter hides rows, and one chosen on another
 * device would hide new rows here where nobody chose it. The kind is stored as the person chose it, so a
 * kind this person is not served now (a guest on a phone where the owner chose Alerts) reads as All
 * without being forgotten.
 */
interface FilterMemory {
    var kindId: String
    var source: SourceChoice
    var unreadOnly: Boolean
}

class InMemoryFilterMemory(
    override var kindId: String = NotificationFilter.ALL,
    override var source: SourceChoice = SourceChoice.Any,
    override var unreadOnly: Boolean = false,
) : FilterMemory
