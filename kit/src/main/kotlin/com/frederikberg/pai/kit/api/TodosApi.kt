package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.CalendarAccount
import com.frederikberg.pai.contract.CalendarAccountCreate
import com.frederikberg.pai.contract.CalendarAccountUpdate
import com.frederikberg.pai.contract.CalendarActivityAnswer
import com.frederikberg.pai.contract.CalendarCreate
import com.frederikberg.pai.contract.CalendarDisconnectAnswer
import com.frederikberg.pai.contract.CalendarInfo
import com.frederikberg.pai.contract.CalendarLink
import com.frederikberg.pai.contract.CalendarLinkCreate
import com.frederikberg.pai.contract.CalendarLinkUpdate
import com.frederikberg.pai.contract.CalendarOverview
import com.frederikberg.pai.contract.CalendarPreview
import com.frederikberg.pai.contract.CalendarPreviewRequest
import com.frederikberg.pai.contract.CalendarResolveRequest
import com.frederikberg.pai.contract.CalendarStartRequest
import com.frederikberg.pai.contract.CalendarSyncAnswer
import com.frederikberg.pai.contract.CalendarUndoAnswer
import com.frederikberg.pai.contract.CalendarUndoRequest
import com.frederikberg.pai.contract.CalendarsAnswer
import com.frederikberg.pai.contract.TodayAnswer
import com.frederikberg.pai.contract.TodoApplyResult
import com.frederikberg.pai.contract.TodoBlob
import com.frederikberg.pai.contract.TodoChangeRequest
import com.frederikberg.pai.contract.TodoComposeAnswer
import com.frederikberg.pai.contract.TodoComposeRequest
import com.frederikberg.pai.contract.TodoDetail
import com.frederikberg.pai.contract.TodoEventsAnswer
import com.frederikberg.pai.contract.TodoParseAnswer
import com.frederikberg.pai.contract.TodoParseRequest
import com.frederikberg.pai.contract.TodoQueryAnswer
import com.frederikberg.pai.contract.TodoQueryRequest
import com.frederikberg.pai.contract.TodoUndoRequest
import com.frederikberg.pai.contract.TodosMe
import com.frederikberg.pai.kit.net.ApiClient
import java.net.URLEncoder
import java.security.MessageDigest

/** The caller's lists, views and settings. */
suspend fun ApiClient.getTodosMe(): TodosMe = send(TodosMe.serializer(), "/todos/me")

/** Runs a query; [TodoQueryRequest.q] is the server's query language. */
suspend fun ApiClient.queryTodos(request: TodoQueryRequest): TodoQueryAnswer =
    send(
        TodoQueryAnswer.serializer(),
        "/todos/query",
        method = "POST",
        body = encode(TodoQueryRequest.serializer(), request),
    )

/** Runs a saved view as the person defined it. */
suspend fun ApiClient.runTodoView(
    id: String,
    cursor: String? = null,
): TodoQueryAnswer =
    send(
        TodoQueryAnswer.serializer(),
        "/todos/views/${encodePath(id)}/run",
        query = listOfNotNull(cursor?.let { "cursor" to it }),
    )

/** One todo by uuid or number (`12`), with its subtasks, open and closed. */
suspend fun ApiClient.getTodo(ref: String): TodoDetail =
    send(
        TodoDetail.serializer(),
        "/todos/todos/${encodePath(ref)}",
        query = listOf("children" to "1", "closed" to "1"),
    )

/** Sends one change. A change id the server already holds answers the first answer again. */
suspend fun ApiClient.applyTodoChange(change: TodoChangeRequest): TodoApplyResult =
    send(
        TodoApplyResult.serializer(),
        "/todos/apply",
        method = "POST",
        body = encode(TodoChangeRequest.serializer(), change),
    )

/** Takes back the change [changeId] as the new change [undoId]; refused (409) when anything it touched changed since. */
suspend fun ApiClient.undoTodoChange(
    changeId: String,
    undoId: String,
): TodoApplyResult =
    send(
        TodoApplyResult.serializer(),
        "/todos/changes/${encodePath(changeId)}/undo",
        method = "POST",
        body = encode(TodoUndoRequest.serializer(), TodoUndoRequest(undoId)),
    )

/** The person's desk in its order. */
suspend fun ApiClient.getTodosToday(): TodayAnswer = send(TodayAnswer.serializer(), "/todos/today")

/** The todos a model reads out of plain words. Nothing is written; a model takes its time. */
suspend fun ApiClient.composeTodos(request: TodoComposeRequest): TodoComposeAnswer =
    send(
        TodoComposeAnswer.serializer(),
        "/todos/compose",
        method = "POST",
        body = encode(TodoComposeRequest.serializer(), request),
        timeoutMs = MODEL_TIMEOUT_MS,
    )

/** Stores [bytes] under their hash, for an `attachment.add` that names it; storing them again changes nothing. */
suspend fun ApiClient.putTodoBlob(
    bytes: ByteArray,
    contentType: String,
): TodoBlob {
    val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    return send(
        TodoBlob.serializer(),
        "/todos/blobs/$hash",
        method = "PUT",
        body = bytes,
        contentType = contentType,
        timeoutMs = MODEL_TIMEOUT_MS,
    )
}

/** Reads a typed line the way the server will create it. */
suspend fun ApiClient.parseTodo(request: TodoParseRequest): TodoParseAnswer =
    send(
        TodoParseAnswer.serializer(),
        "/todos/parse",
        method = "POST",
        body = encode(TodoParseRequest.serializer(), request),
    )

/** The feed after [after]; with [wait] seconds the server holds the answer until something is written. */
suspend fun ApiClient.getTodoEvents(
    after: Long,
    wait: Int,
): TodoEventsAnswer =
    send(
        TodoEventsAnswer.serializer(),
        "/todos/events",
        query = listOf("after" to "$after", "wait" to "$wait"),
        timeoutMs = (wait + 10) * 1000L,
    )

// ---- the calendar sync: every route under /todos/calendar

/** The person's calendar accounts and links, with counts, held pairs and holds. */
suspend fun ApiClient.getTodoCalendar(): CalendarOverview = send(CalendarOverview.serializer(), "/todos/calendar")

/** Signs in at a CalDAV server and discovers its calendars. The password only leaves in this body. */
suspend fun ApiClient.connectCalendarAccount(request: CalendarAccountCreate): CalendarAccount =
    send(
        CalendarAccount.serializer(),
        "/todos/calendar/accounts",
        method = "POST",
        body = encode(CalendarAccountCreate.serializer(), request),
        timeoutMs = CALENDAR_SERVER_TIMEOUT_MS,
    )

/** A new password for an account; the server checks that principal and owners are the stored ones. */
suspend fun ApiClient.updateCalendarAccount(
    id: String,
    request: CalendarAccountUpdate,
): CalendarAccount =
    send(
        CalendarAccount.serializer(),
        "/todos/calendar/accounts/${encodePath(id)}",
        method = "PATCH",
        body = encode(CalendarAccountUpdate.serializer(), request),
        timeoutMs = CALENDAR_SERVER_TIMEOUT_MS,
    )

/** Removes an account that has no links. */
suspend fun ApiClient.deleteCalendarAccount(id: String): CalendarAccount =
    send(CalendarAccount.serializer(), "/todos/calendar/accounts/${encodePath(id)}", method = "DELETE")

/** The calendars of an account that can hold todos. */
suspend fun ApiClient.getCalendarCalendars(accountId: String): CalendarsAnswer =
    send(
        CalendarsAnswer.serializer(),
        "/todos/calendar/accounts/${encodePath(accountId)}/calendars",
        timeoutMs = CALENDAR_SERVER_TIMEOUT_MS,
    )

/** A new, empty event calendar, never busy. */
suspend fun ApiClient.createCalendarCalendar(
    accountId: String,
    request: CalendarCreate,
): CalendarInfo =
    send(
        CalendarInfo.serializer(),
        "/todos/calendar/accounts/${encodePath(accountId)}/calendars",
        method = "POST",
        body = encode(CalendarCreate.serializer(), request),
        timeoutMs = CALENDAR_SERVER_TIMEOUT_MS,
    )

/** A link in `preview`: nothing is written to either side until it starts. */
suspend fun ApiClient.createCalendarLink(request: CalendarLinkCreate): CalendarLink =
    send(
        CalendarLink.serializer(),
        "/todos/calendar/links",
        method = "POST",
        body = encode(CalendarLinkCreate.serializer(), request),
    )

suspend fun ApiClient.updateCalendarLink(
    id: String,
    request: CalendarLinkUpdate,
): CalendarLink =
    send(
        CalendarLink.serializer(),
        "/todos/calendar/links/${encodePath(id)}",
        method = "PATCH",
        body = encode(CalendarLinkUpdate.serializer(), request),
    )

/** Disconnects a link; [removeEvents] deletes the events it made, [dryRun] only counts them. */
suspend fun ApiClient.disconnectCalendarLink(
    id: String,
    removeEvents: Boolean,
    dryRun: Boolean,
): CalendarDisconnectAnswer =
    send(
        CalendarDisconnectAnswer.serializer(),
        "/todos/calendar/links/${encodePath(id)}",
        method = "DELETE",
        query = listOf("events" to if (removeEvents) "remove" else "keep", "dry_run" to "$dryRun"),
    )

/**
 * What a pass would do now, nothing written: as a start with [existing] (`leave` or `from_today`) would run it, or
 * as a resolve naming [pairs] would, so the id it carries is the one that call accepts.
 */
suspend fun ApiClient.previewCalendarLink(
    id: String,
    existing: String? = null,
    pairs: List<String>? = null,
): CalendarPreview =
    send(
        CalendarPreview.serializer(),
        "/todos/calendar/links/${encodePath(id)}/preview",
        method = "POST",
        query = listOfNotNull(existing?.let { "existing" to it }),
        body = pairs?.let { encode(CalendarPreviewRequest.serializer(), CalendarPreviewRequest(it)) },
        timeoutMs = CALENDAR_SERVER_TIMEOUT_MS,
    )

suspend fun ApiClient.startCalendarLink(
    id: String,
    request: CalendarStartRequest,
): CalendarSyncAnswer =
    send(
        CalendarSyncAnswer.serializer(),
        "/todos/calendar/links/${encodePath(id)}/start",
        method = "POST",
        body = encode(CalendarStartRequest.serializer(), request),
        timeoutMs = CALENDAR_SERVER_TIMEOUT_MS,
    )

suspend fun ApiClient.resolveCalendarLink(
    id: String,
    request: CalendarResolveRequest,
): CalendarSyncAnswer =
    send(
        CalendarSyncAnswer.serializer(),
        "/todos/calendar/links/${encodePath(id)}/resolve",
        method = "POST",
        body = encode(CalendarResolveRequest.serializer(), request),
        timeoutMs = CALENDAR_SERVER_TIMEOUT_MS,
    )

/** Runs a pass now; the answer says `busy` when one was already running. */
suspend fun ApiClient.syncCalendarLink(id: String): CalendarSyncAnswer =
    send(
        CalendarSyncAnswer.serializer(),
        "/todos/calendar/links/${encodePath(id)}/sync",
        method = "POST",
        timeoutMs = CALENDAR_SERVER_TIMEOUT_MS,
    )

suspend fun ApiClient.getCalendarActivity(id: String): CalendarActivityAnswer =
    send(CalendarActivityAnswer.serializer(), "/todos/calendar/links/${encodePath(id)}/activity")

/** Takes back the link's changes after a point; a dry run only counts them. */
suspend fun ApiClient.undoCalendarLink(
    id: String,
    request: CalendarUndoRequest,
): CalendarUndoAnswer =
    send(
        CalendarUndoAnswer.serializer(),
        "/todos/calendar/links/${encodePath(id)}/undo",
        method = "POST",
        body = encode(CalendarUndoRequest.serializer(), request),
    )

/** The server talks to a CalDAV host for these calls (its own limit is 30 s). */
private const val CALENDAR_SERVER_TIMEOUT_MS = 60_000L

private const val MODEL_TIMEOUT_MS = 60_000L

private fun encodePath(segment: String): String = URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
