package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.TodoChangeRequest
import com.frederikberg.pai.contract.TodoParseRequest
import com.frederikberg.pai.contract.TodoQueryRequest
import com.frederikberg.pai.kit.net.ApiClient
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The Todos app. */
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
            "parseTodo" to { parseTodo(TodoParseRequest("buy milk")) },
            "getTodoEvents" to { getTodoEvents(0, 0) },
        )
}
