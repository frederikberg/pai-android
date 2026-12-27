package com.frederikberg.pai.kit.nav

import com.frederikberg.pai.contract.BlockerKind
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemKind
import com.frederikberg.pai.contract.OpenItemState
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.kit.sessions.SessionRows
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** The one thing Home puts in front of the person, because it cannot wait for them to find it. */
sealed interface WaitingThing {
    /** What makes it the same thing while its words change. */
    val key: String

    /** PAI asked, and its work stands still until there is an answer. */
    data class Question(
        val item: OpenItem,
    ) : WaitingThing {
        override val key get() = "question-${item.id}"
    }

    /** A session that needs the person for something its conversation shows. */
    data class Conversation(
        val sessionId: String,
        val title: String?,
    ) : WaitingThing {
        override val key get() = "session-$sessionId"
    }

    data class Ring(
        val alarmId: String,
        val name: String,
        val at: Instant,
    ) : WaitingThing {
        override val key get() = "alarm-$alarmId"
    }

    data class Late(
        /** Its number; null while the server has not given it one. */
        val todo: Int?,
        val title: String,
        val since: LocalDate,
        /** How many more are late. */
        val others: Int,
    ) : WaitingThing {
        override val key get() = "late-$title-$since"
    }

    companion object {
        /** How long before it rings an alarm is worth a place on Home. */
        val SOON: Duration = Duration.ofHours(1)

        /**
         * The first of these there is: a question that holds PAI up, a session that waits, an alarm about to ring,
         * something late. A session that waits for the service to be signed in again is not the person's to wake,
         * and one the person hid from the list waits nowhere else either. [rings] and [late] are what the person has
         * of each, in any order.
         */
        fun first(
            questions: List<OpenItem>,
            sessions: List<Session>,
            rings: List<Ring>,
            late: List<Late>,
            now: Instant,
        ): WaitingThing? =
            questions
                .firstOrNull { it.kind == OpenItemKind.Decision && it.state == OpenItemState.Open && it.blocks }
                ?.let(::Question)
                ?: sessions
                    .firstOrNull {
                        !SessionRows.isHidden(it) &&
                            it.displayState == DisplayState.Blocked &&
                            it.blocker?.kind != BlockerKind.LoginRequired
                    }?.let { Conversation(it.id, it.title) }
                ?: rings.filter { it.at > now && it.at <= now + SOON }.minByOrNull { it.at }
                ?: late.minByOrNull { it.since }?.copy(others = late.size - 1)
    }
}
