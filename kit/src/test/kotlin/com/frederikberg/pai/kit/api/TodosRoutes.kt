package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.E2EKeyUpload
import com.frederikberg.pai.contract.TodoChangeRequest
import com.frederikberg.pai.contract.TodoParseRequest
import com.frederikberg.pai.contract.TodoQueryRequest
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
            "parseTodo" to { parseTodo(TodoParseRequest("buy milk")) },
            "getTodoEvents" to { getTodoEvents(0, 0) },
            // The encryption key is the Todos app's on this phone: it is what opens encrypted todos.
            "getE2EKey" to { getE2EKey() },
            "putE2EKey" to { putE2EKey(E2EKeyUpload("k", "p", "w")) },
        )
}
