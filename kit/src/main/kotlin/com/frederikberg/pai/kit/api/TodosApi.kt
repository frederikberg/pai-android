package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.TodoApplyResult
import com.frederikberg.pai.contract.TodoChangeRequest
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

private fun encodePath(segment: String): String = URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
