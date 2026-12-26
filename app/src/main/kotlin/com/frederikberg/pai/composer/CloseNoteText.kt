package com.frederikberg.pai.composer

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.kit.sessions.CloseNote
import com.frederikberg.pai.ui.kit.PaiTime

/** The wording per close reason the server records; a reason not listed still shows its time. */
@StringRes
private fun reasonText(reason: String?): Int? =
    when (reason) {
        "idle" -> R.string.compose_closed_idle
        "user" -> R.string.compose_closed_user
        "compact" -> R.string.compose_closed_compact
        "reset" -> R.string.compose_closed_reset
        "scheduled" -> R.string.compose_closed_scheduled
        "budget" -> R.string.compose_closed_budget
        "supervisor" -> R.string.compose_closed_supervisor
        "room" -> R.string.compose_closed_room
        "died" -> R.string.compose_closed_died
        "lost" -> R.string.compose_closed_lost
        "launch_failed" -> R.string.compose_closed_launch_failed
        else -> null
    }

/** Why and when [session] closed, as the line above Resume says it; null when it records neither. */
@Composable
fun closeNoteText(session: Session): String? {
    val note = CloseNote.of(session) ?: return null
    val reason = reasonText(note.reason)?.let { stringResource(it) }
    val context = LocalContext.current
    val time =
        note.at?.let {
            if (reason ==
                null
            ) {
                PaiTime.inSentence(context, it)
            } else {
                PaiTime.dayAndClock(context, it)
            }
        }
    return when {
        reason != null && time != null -> stringResource(R.string.compose_closed_with_time, reason, time)
        reason != null -> reason
        time != null -> stringResource(R.string.compose_closed_at, time)
        else -> null
    }
}
