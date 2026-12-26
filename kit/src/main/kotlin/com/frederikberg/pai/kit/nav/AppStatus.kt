package com.frederikberg.pai.kit.nav

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.Instant

/** What an app has to say on Home, under its name; each area fills its own, Home only draws it. */
interface AppStatus {
    /** Null while there is nothing to say: Home then shows the name alone. */
    val line: StateFlow<StatusLine?>

    /** Reads what the line is made of again; Home calls it when it opens and when the person pulls it down. */
    suspend fun refresh() {}

    /** An app without a line. */
    data object None : AppStatus {
        override val line: StateFlow<StatusLine?> = MutableStateFlow(null)
    }
}

/** The line worked out from what an area's store holds: [refresh] is the store's own read. */
class DerivedStatus(
    override val line: StateFlow<StatusLine?>,
    private val read: suspend () -> Unit = {},
) : AppStatus {
    constructor(scope: CoroutineScope, lines: Flow<StatusLine?>, read: suspend () -> Unit = {}) :
        this(lines.stateIn(scope, SharingStarted.Eagerly, null), read)

    override suspend fun refresh() = read()
}

/** One line in parts, set apart by a dot between each two. */
data class StatusLine(
    val parts: List<StatusPart>,
) {
    constructor(vararg parts: StatusPart) : this(parts.toList())
}

enum class StatusTone { Plain, Accent, Warn, Late }

/** One thing a line says, as a value: the words belong to the app that draws it. */
sealed interface StatusPart {
    val tone: StatusTone get() = StatusTone.Plain

    /** Sessions that wait for the person's answer. */
    data class WaitingForAnswer(
        val count: Int,
    ) : StatusPart {
        override val tone get() = StatusTone.Warn
    }

    /** Words that are the person's or the server's own: a session's title, the weather's condition. */
    data class Words(
        val text: String,
    ) : StatusPart

    data class TodosToday(
        val count: Int,
    ) : StatusPart

    data class TodosLate(
        val count: Int,
    ) : StatusPart {
        override val tone get() = StatusTone.Late
    }

    /** Notifications not seen yet. */
    data class New(
        val count: Int,
    ) : StatusPart {
        override val tone get() = StatusTone.Accent
    }

    data class Unread(
        val count: Int,
    ) : StatusPart {
        override val tone get() = StatusTone.Accent
    }

    /** The next alarm. */
    data class At(
        val time: Instant,
    ) : StatusPart

    data class Degrees(
        val celsius: Int,
    ) : StatusPart

    /** The weather knows no position yet. */
    data object NoPlace : StatusPart

    /** How far the person's usage reaches, judged by the Usage app. */
    data class Usage(
        val level: UsageLevel,
    ) : StatusPart {
        override val tone get() =
            if (level == UsageLevel.Low || level == UsageLevel.UsedUp) StatusTone.Warn else StatusTone.Plain
    }
}

enum class UsageLevel { Plenty, OnTrack, Low, UsedUp }
