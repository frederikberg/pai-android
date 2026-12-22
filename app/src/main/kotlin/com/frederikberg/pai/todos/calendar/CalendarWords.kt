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

/** Why a stopped link runs no pass. */
@Composable
fun brokenWords(reason: String?): String =
    when (reason) {
        "list_gone" -> stringResource(R.string.todos_cal_broken_list)
        "tag_gone" -> stringResource(R.string.todos_cal_broken_tag)
        "role" -> stringResource(R.string.todos_cal_broken_role)
        "calendar_gone" -> stringResource(R.string.todos_cal_broken_gone)
        "calendar_too_large" -> stringResource(R.string.todos_cal_broken_large)
        "sign_in" -> stringResource(R.string.todos_cal_broken_sign_in)
        else -> stringResource(R.string.todos_cal_broken_other, reason.orEmpty().replace('_', ' '))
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
