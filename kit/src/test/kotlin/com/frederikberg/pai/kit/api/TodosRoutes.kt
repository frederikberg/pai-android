package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.CalendarAccountCreate
import com.frederikberg.pai.contract.CalendarAccountUpdate
import com.frederikberg.pai.contract.CalendarCreate
import com.frederikberg.pai.contract.CalendarLinkCreate
import com.frederikberg.pai.contract.CalendarLinkUpdate
import com.frederikberg.pai.contract.CalendarResolveRequest
import com.frederikberg.pai.contract.CalendarStartRequest
import com.frederikberg.pai.contract.CalendarUndoRequest
import com.frederikberg.pai.contract.E2EKeyUpload
import com.frederikberg.pai.contract.TodoChangeRequest
import com.frederikberg.pai.contract.TodoComposeRequest
import com.frederikberg.pai.contract.TodoExplainRequest
import com.frederikberg.pai.contract.TodoParseRequest
import com.frederikberg.pai.contract.TodoQueryRequest
import com.frederikberg.pai.contract.TodoRecent
import com.frederikberg.pai.contract.TodoSearchRequest
import com.frederikberg.pai.kit.net.ApiClient
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The Todos app and the encryption key its encrypted todos open with. */
object TodosRoutes : RouteArea {
    override val calls: Map<String, suspend ApiClient.() -> Unit> =
        mapOf(
            "getTodosMe" to { getTodosMe() },
            "queryTodos" to { queryTodos(TodoQueryRequest("list:l1")) },
            "runTodoView" to { runTodoView("v1") },
            "getTodo" to { getTodo("12") },
            "applyTodoChange" to {
                applyTodoChange(TodoChangeRequest("c1", listOf(buildJsonObject { put("op", "todo.complete") })))
            },
            "undoTodoChange" to { undoTodoChange("c1", "c2") },
            "getTodoChanges" to { getTodoChanges("t1", 7) },
            "getTodosToday" to { getTodosToday() },
            "composeTodos" to { composeTodos(TodoComposeRequest("buy milk and call Sam")) },
            "putTodoBlob" to { putTodoBlob(byteArrayOf(1), "image/png") },
            "getTodoAttachment" to { getTodoAttachment("a1") },
            "parseTodo" to { parseTodo(TodoParseRequest("buy milk")) },
            "getTodoEvents" to { getTodoEvents(0, 0) },
            // Finding: the days, the logbook, search, the counts of the views, the people of a list.
            "getTodosUpcoming" to { getTodosUpcoming(14, 1) },
            "getTodosLogbook" to { getTodosLogbook() },
            "searchTodos" to { searchTodos(TodoSearchRequest("milk")) },
            "rememberTodoRecent" to { rememberTodoRecent(TodoRecent("query", "milk")) },
            "getTodoViewCounts" to { getTodoViewCounts() },
            "getTodosPeople" to { getTodosPeople() },
            "explainTodoQuery" to { explainTodoQuery(TodoExplainRequest("tag:home")) },
            // The Calendar section: accounts, calendars, links and everything a link does.
            "getTodoCalendar" to { getTodoCalendar() },
            "connectCalendarAccount" to {
                connectCalendarAccount(CalendarAccountCreate("cloud.example.com", "alex", "x"))
            },
            "updateCalendarAccount" to { updateCalendarAccount("a1", CalendarAccountUpdate(password = "x")) },
            "deleteCalendarAccount" to { deleteCalendarAccount("a1") },
            "getCalendarCalendars" to { getCalendarCalendars("a1") },
            "createCalendarCalendar" to { createCalendarCalendar("a1", CalendarCreate("Todos")) },
            "createCalendarLink" to { createCalendarLink(CalendarLinkCreate("a1", "https://x/", "l1")) },
            "updateCalendarLink" to { updateCalendarLink("k1", CalendarLinkUpdate(paused = true)) },
            "disconnectCalendarLink" to { disconnectCalendarLink("k1", removeEvents = true, dryRun = true) },
            "previewCalendarLink" to { previewCalendarLink("k1") },
            "startCalendarLink" to { startCalendarLink("k1", CalendarStartRequest("p1", "leave", false)) },
            "resolveCalendarLink" to { resolveCalendarLink("k1", CalendarResolveRequest("p1", "apply")) },
            "syncCalendarLink" to { syncCalendarLink("k1") },
            "getCalendarActivity" to { getCalendarActivity("k1") },
            "undoCalendarLink" to { undoCalendarLink("k1", CalendarUndoRequest(5, dryRun = true)) },
            // The encryption key is the Todos app's on this phone: it is what opens encrypted todos.
            "getE2EKey" to { getE2EKey() },
            "putE2EKey" to { putE2EKey(E2EKeyUpload("k", "p", "w")) },
        )
}
