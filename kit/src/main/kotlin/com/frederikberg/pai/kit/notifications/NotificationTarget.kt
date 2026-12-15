package com.frederikberg.pai.kit.notifications

import com.frederikberg.pai.contract.NotificationKind
import com.frederikberg.pai.contract.PaiNotification
import com.frederikberg.pai.kit.nav.DeepLink

/** A target a row names that is gone, so its body is read in place with a line saying so. */
enum class GoneTarget { Todo, Report }

/** What opening a row does. A pressable row always does something. */
sealed interface NotificationTarget {
    /** The session the row was raised in, at the message it came from; [messageId] null lets the transcript resolve it from the row. */
    data class Session(
        val sessionId: String,
        val notificationId: String,
        val messageId: Long?,
    ) : NotificationTarget

    /** Somewhere else in the app: a todo or a report. */
    data class Link(
        val link: DeepLink,
    ) : NotificationTarget

    /** The body opens under the row; [gone] says why when the row's own target no longer exists. */
    data class InPlace(
        val gone: GoneTarget? = null,
    ) : NotificationTarget

    companion object {
        fun of(row: PaiNotification): NotificationTarget =
            when (row.kind) {
                NotificationKind.Todo -> linkOrGone(row, GoneTarget.Todo)
                NotificationKind.Report -> linkOrGone(row, GoneTarget.Report)
                NotificationKind.Alert -> InPlace()
                else ->
                    row.sessionId?.let { Session(it, row.id, row.anchor?.messageId) } ?: InPlace()
            }

        /** A null `url` is how the server says the todo or report was deleted. */
        private fun linkOrGone(
            row: PaiNotification,
            gone: GoneTarget,
        ): NotificationTarget {
            val url = row.url ?: return InPlace(gone)
            return DeepLink.parse(url)?.let(::Link) ?: InPlace()
        }
    }
}
