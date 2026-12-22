package com.frederikberg.pai.todos.calendar

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.todos.CalendarFailure

/** What went wrong, worded for the person, with the next step where the refusal code names one. */
@Composable
fun failureWords(failure: CalendarFailure): String {
    val res =
        when (failure.code) {
            "calendar_address" -> R.string.todos_cal_err_address
            "calendar_sign_in" -> R.string.todos_cal_err_sign_in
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

/** Why an event is left alone, in one sentence under its heading. */
@Composable
fun leftAloneWhy(reason: String): String? =
    when (reason) {
        "repeat" -> stringResource(R.string.todos_cal_why_repeat)
        "guests" -> stringResource(R.string.todos_cal_why_guests)
        "no_title" -> stringResource(R.string.todos_cal_why_no_title)
        "zone" -> stringResource(R.string.todos_cal_why_zone)
        "unreadable" -> stringResource(R.string.todos_cal_why_unreadable)
        "existing_at_start" -> stringResource(R.string.todos_cal_why_existing)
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
