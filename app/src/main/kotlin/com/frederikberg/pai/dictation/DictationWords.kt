package com.frederikberg.pai.dictation

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import com.frederikberg.pai.MainActivity
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.dictation.DictationPhase
import com.frederikberg.pai.kit.dictation.DictationState
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import java.util.UUID

/** What a running take is called while it runs: the notification's title and the strip's first words. */
internal fun dictationTitle(state: DictationState): Int =
    when {
        state.phase == DictationPhase.Finishing -> R.string.sessiontools_dictation_finishing
        state.phase == DictationPhase.Reconnecting -> R.string.sessiontools_dictation_reconnecting
        state.phase == DictationPhase.Connecting -> R.string.sessiontools_dictation_connecting
        state.muted -> R.string.sessiontools_dictation_notification_muted
        else -> R.string.sessiontools_dictation_notification_recording
    }

/** Whether a take's target is a session's message box (or the new-session one) rather than another field's name. */
internal fun isSessionTarget(key: String): Boolean =
    key == NEW_DRAFT_KEY || runCatching { UUID.fromString(key) }.isSuccess

/**
 * Where a take's words go, as a person says it: "Into <the session's title>", "Into a new session"; null for a field
 * that is no session's (a report, a todo), which has no place to name. [titleOf] gives a session's own name.
 */
internal fun dictationPlace(
    context: Context,
    key: String,
    titleOf: (String) -> String?,
): String? =
    when {
        key == NEW_DRAFT_KEY -> context.getString(R.string.sessiontools_dictation_into_new)
        isSessionTarget(key) ->
            titleOf(key)?.let { context.getString(R.string.sessiontools_dictation_into, it) }
                ?: context.getString(R.string.sessiontools_dictation_into_session)
        else -> null
    }

/**
 * What a tap on the ongoing notification opens: the session the take writes into, the new-session screen, or, for a
 * field that is no session's, the app where it was.
 */
internal fun dictationOpenIntent(
    context: Context,
    key: String,
): Intent =
    when {
        key == NEW_DRAFT_KEY -> Intent(Intent.ACTION_VIEW, "pai://createsession".toUri())
        isSessionTarget(key) -> Intent(Intent.ACTION_VIEW, "pai://session/$key".toUri())
        else -> Intent(Intent.ACTION_MAIN)
    }.setClass(context, MainActivity::class.java)
