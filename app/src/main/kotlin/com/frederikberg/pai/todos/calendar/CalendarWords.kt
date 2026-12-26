package com.frederikberg.pai.todos.calendar

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.CalendarPreview
import com.frederikberg.pai.kit.settings.parseIsoInstant
import com.frederikberg.pai.kit.todos.CalendarFailure
import com.frederikberg.pai.kit.todos.CalendarRows
import com.frederikberg.pai.ui.kit.PaiTime
import java.time.ZoneId

/**
 * What went wrong, worded for the person, with the next step where the refusal code names one. [passwordOnly] is a
 * form that has a password and nothing else to check.
 */
@Composable
fun failureWords(
    failure: CalendarFailure,
    passwordOnly: Boolean = false,
): String {
    val res =
        when (failure.code) {
            "calendar_address" -> R.string.todos_cal_err_address
            "calendar_sign_in" -> if (passwordOnly) R.string.todos_cal_err_password else R.string.todos_cal_err_sign_in
            "calendar_unreachable" -> R.string.todos_cal_err_unreachable
            "calendar_not_caldav" -> R.string.todos_cal_err_not_caldav
            "calendar_taken" -> R.string.todos_cal_err_taken
            "calendar_too_large", "too_large" -> R.string.todos_cal_err_too_large
            "preview_stale" -> R.string.todos_cal_err_stale
            "busy" -> R.string.todos_cal_err_busy
            "role", "locked" -> R.string.todos_cal_err_role
            "undo_conflict" -> R.string.todos_cal_err_undo_conflict
            "not_found" -> R.string.todos_cal_err_not_found
            "not_built" -> R.string.todos_cal_err_not_built
            else -> null
        }
    return when {
        res != null -> stringResource(res)
        failure.unreachable -> stringResource(R.string.todos_cal_err_offline)
        failure.message.isNotBlank() -> failure.message
        else -> stringResource(R.string.todos_cal_err_generic)
    }
}

/** Why an event is left alone, as a heading. */
@Composable
fun leftAloneWords(reason: String): String =
    when (reason) {
        "repeat" -> stringResource(R.string.todos_cal_left_repeat)
        "guests" -> stringResource(R.string.todos_cal_left_guests)
        "no_title" -> stringResource(R.string.todos_cal_left_no_title)
        "zone" -> stringResource(R.string.todos_cal_left_zone)
        "unreadable" -> stringResource(R.string.todos_cal_left_unreadable)
        "existing_at_start" -> stringResource(R.string.todos_cal_left_existing)
        "capture_undone" -> stringResource(R.string.todos_cal_left_capture_undone)
        "other_connection" -> stringResource(R.string.todos_cal_left_other)
        "todo_not_open" -> stringResource(R.string.todos_cal_left_not_open)
        "todo_invisible" -> stringResource(R.string.todos_cal_left_invisible)
        "import_off" -> stringResource(R.string.todos_cal_left_import_off)
        else -> reason.replace('_', ' ')
    }

/** Why an event is left alone, in one sentence under its heading; [beforeStart] is a preview, where nothing has run. */
@Composable
fun leftAloneWhy(
    reason: String,
    beforeStart: Boolean = false,
): String? =
    when (reason) {
        "existing_at_start" ->
            stringResource(
                if (beforeStart) R.string.todos_cal_why_existing_preview else R.string.todos_cal_why_existing,
            )
        "repeat" -> stringResource(R.string.todos_cal_why_repeat)
        "guests" -> stringResource(R.string.todos_cal_why_guests)
        "no_title" -> stringResource(R.string.todos_cal_why_no_title)
        "zone" -> stringResource(R.string.todos_cal_why_zone)
        "unreadable" -> stringResource(R.string.todos_cal_why_unreadable)
        "capture_undone" -> stringResource(R.string.todos_cal_why_capture_undone)
        "other_connection" -> stringResource(R.string.todos_cal_why_other)
        "todo_not_open" -> stringResource(R.string.todos_cal_why_not_open)
        "todo_invisible" -> stringResource(R.string.todos_cal_why_invisible)
        "import_off" -> stringResource(R.string.todos_cal_why_import_off)
        else -> null
    }

/** Why a held pair is not synced: known reasons in words, anything else (a server's status) as it came. */
@Composable
fun heldReasonWords(reason: String): String =
    when (reason) {
        "repeat" -> stringResource(R.string.todos_cal_held_repeat)
        "guests" -> stringResource(R.string.todos_cal_held_guests)
        "other_calendar" -> stringResource(R.string.todos_cal_held_other_calendar)
        "gone_undecided" -> stringResource(R.string.todos_cal_held_gone_undecided)
        "flips" -> stringResource(R.string.todos_cal_held_flips)
        else -> reason
    }

/** What a hold needs from the person, by why the link stopped. */
@Composable
fun holdNextWords(reason: String): String? =
    when (reason) {
        "guard" -> stringResource(R.string.todos_cal_hold_guard)
        "calendar_taken" -> stringResource(R.string.todos_cal_hold_taken)
        "list_locked" -> stringResource(R.string.todos_cal_hold_locked)
        "principal_changed" -> stringResource(R.string.todos_cal_hold_principal)
        else -> null
    }

/** Why a stopped link runs no pass, and what to do about it. */
@Composable
fun brokenWords(reason: String?): String {
    val (what, next) =
        when (reason) {
            "list_gone" -> R.string.todos_cal_broken_list to R.string.todos_cal_broken_list_next
            "tag_gone" -> R.string.todos_cal_broken_tag to R.string.todos_cal_broken_tag_next
            "role" -> R.string.todos_cal_broken_role to R.string.todos_cal_broken_role_next
            "calendar_gone" -> R.string.todos_cal_broken_gone to R.string.todos_cal_broken_gone_next
            "calendar_too_large" -> R.string.todos_cal_broken_large to R.string.todos_cal_broken_large_next
            else -> return stringResource(R.string.todos_cal_broken_other, reason.orEmpty().replace('_', ' '))
        }
    return stringResource(R.string.todos_cal_broken_tail, stringResource(what), stringResource(next))
}

/** What a preview effect does to a todo, as the kind of change it is. */
@Composable
fun effectKindWords(kind: String): String =
    when (kind) {
        "import" -> stringResource(R.string.todos_cal_effect_import)
        "move" -> stringResource(R.string.todos_cal_effect_move)
        "rename" -> stringResource(R.string.todos_cal_effect_rename)
        "unschedule" -> stringResource(R.string.todos_cal_effect_unschedule)
        "skip" -> stringResource(R.string.todos_cal_effect_skip)
        "delete" -> stringResource(R.string.todos_cal_effect_delete)
        "day_back" -> stringResource(R.string.todos_cal_effect_day_back)
        else -> kind.replace('_', ' ')
    }

/** What applying a stopped plan does, by kind ("6 lose their day, 1 skips a day"); null when the plan lists too few effects to count. */
@Composable
fun appliedKindsWords(plan: CalendarPreview?): String? {
    val parts =
        CalendarRows.kindCounts(plan).mapNotNull { (kind, n) ->
            val res =
                when (kind) {
                    "import" -> R.plurals.todos_cal_kind_import
                    "move" -> R.plurals.todos_cal_kind_move
                    "rename" -> R.plurals.todos_cal_kind_rename
                    "unschedule" -> R.plurals.todos_cal_kind_unschedule
                    "skip" -> R.plurals.todos_cal_kind_skip
                    "delete" -> R.plurals.todos_cal_kind_delete
                    "day_back" -> R.plurals.todos_cal_kind_day_back
                    else -> null
                }
            res?.let { pluralStringResource(it, n, n) }
        }
    return if (parts.size > 1) stringResource(R.string.todos_cal_apply_kinds, parts.joinToString(", ")) else null
}

/** When an activity line happened; null where the server's time cannot be read. */
@Composable
internal fun activityTime(
    at: String?,
    zone: ZoneId,
): String? {
    val instant = parseIsoInstant(at) ?: return null
    return PaiTime.dayAndClock(LocalContext.current, instant, zone = zone)
}
