package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.TodoExplainAnswer
import com.frederikberg.pai.contract.TodoExplainRequest
import com.frederikberg.pai.contract.TodoLogbookAnswer
import com.frederikberg.pai.contract.TodoPeopleAnswer
import com.frederikberg.pai.contract.TodoRecent
import com.frederikberg.pai.contract.TodoSearchAnswer
import com.frederikberg.pai.contract.TodoSearchRequest
import com.frederikberg.pai.contract.TodoUpcomingAnswer
import com.frederikberg.pai.contract.TodoViewCountsAnswer
import com.frederikberg.pai.kit.net.ApiClient

/** The next [days] days, and the last [before] ones, today being the first of those. */
suspend fun ApiClient.getTodosUpcoming(
    days: Int,
    before: Int,
): TodoUpcomingAnswer =
    send(
        TodoUpcomingAnswer.serializer(),
        "/todos/upcoming",
        query = listOf("days" to "$days", "before" to "$before"),
    )

/** What was finished, the newest day first; [cursor] is the end of the part read before. */
suspend fun ApiClient.getTodosLogbook(cursor: String? = null): TodoLogbookAnswer =
    send(
        TodoLogbookAnswer.serializer(),
        "/todos/logbook",
        query = listOfNotNull(cursor?.let { "cursor" to it }),
    )

/** Everything the search box shows for a text; with an empty one, what was opened and searched lately. */
suspend fun ApiClient.searchTodos(request: TodoSearchRequest): TodoSearchAnswer =
    send(
        TodoSearchAnswer.serializer(),
        "/todos/search",
        method = "POST",
        body = encode(TodoSearchRequest.serializer(), request),
    )

/** Remembers what was opened from a search, for every device of the person. */
suspend fun ApiClient.rememberTodoRecent(recent: TodoRecent) =
    sendNoContent("/todos/recents", method = "POST", body = encode(TodoRecent.serializer(), recent))

suspend fun ApiClient.getTodoViewCounts(): TodoViewCountsAnswer =
    send(TodoViewCountsAnswer.serializer(), "/todos/views/counts")

/** The people the person can share a list with. */
suspend fun ApiClient.getTodosPeople(): TodoPeopleAnswer = send(TodoPeopleAnswer.serializer(), "/todos/people")

/** Reads a view's query without running it; a query that cannot be read is refused with the reason. */
suspend fun ApiClient.explainTodoQuery(request: TodoExplainRequest): TodoExplainAnswer =
    send(
        TodoExplainAnswer.serializer(),
        "/todos/explain",
        method = "POST",
        body = encode(TodoExplainRequest.serializer(), request),
    )
