package com.frederikberg.pai.todos

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.e2e.e2eStore
import com.frederikberg.pai.kit.live.healSignals
import com.frederikberg.pai.kit.nav.AppStatus
import com.frederikberg.pai.kit.nav.DerivedStatus
import com.frederikberg.pai.kit.nav.StatusLine
import com.frederikberg.pai.kit.nav.StatusPart
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.todos.ApiCalendarRemote
import com.frederikberg.pai.kit.todos.ApiTodosRemote
import com.frederikberg.pai.kit.todos.CalendarStore
import com.frederikberg.pai.kit.todos.TodoBrowseStore
import com.frederikberg.pai.kit.todos.TodoDates
import com.frederikberg.pai.kit.todos.TodoRow
import com.frederikberg.pai.kit.todos.TodoRows
import com.frederikberg.pai.kit.todos.TodoUploads
import com.frederikberg.pai.kit.todos.TodosState
import com.frederikberg.pai.kit.todos.TodosStore
import kotlinx.coroutines.flow.map

/**
 * The Todos store of [connection], kept for as long as the sign-in lasts. The queue of changes is
 * kept per server in the files store, so a tick made offline is still sent after a restart. Encrypted todos
 * open with the person's key while this phone holds it.
 */
fun AppGraph.todosStore(connection: Connection): TodosStore =
    connectionStores.get(connection, TodosStore::class) { scope ->
        TodosStore(
            remote = ApiTodosRemote(connection.api),
            scope = scope,
            files = filesStore(connection, "todos"),
            cache = cacheStore(connection, "todos"),
            inFront = lifecycle.inFront,
            retryOn = connection.healSignals(),
            key = e2eStore(connection).key,
        )
    }

/** The files on their way to todos of [connection]. */
fun AppGraph.todoUploads(connection: Connection): TodoUploads =
    connectionStores.get(connection, TodoUploads::class) { scope -> TodoUploads(todosStore(connection), scope) }

/** The store of [connection] that finds todos: the days ahead, the logbook, search, the counts of the views. */
fun AppGraph.todoBrowseStore(connection: Connection): TodoBrowseStore =
    connectionStores.get(connection, TodoBrowseStore::class) { _ ->
        TodoBrowseStore(connection.api, todosStore(connection), cacheStore(connection, "todos"))
    }

/** The Calendar section's store of [connection]: its accounts, links and the connect flow in progress. */
fun AppGraph.calendarStore(connection: Connection): CalendarStore =
    connectionStores.get(connection, CalendarStore::class) { _ -> CalendarStore(ApiCalendarRemote(connection.api)) }

/** The page of the Today view, null until the person's views are read. */
private fun todayKey(state: TodosState): String? =
    state.me
        ?.views
        ?.firstOrNull { it.builtin == "today" }
        ?.let { "v/${it.id}" }

/** The rows of the Today page whose day has passed; empty until that page is read. */
internal fun lateToday(state: TodosState): List<TodoRow> {
    val key = todayKey(state) ?: return emptyList()
    val page = state.pages[key]?.takeIf { it.loaded } ?: return emptyList()
    val day = TodoDates.today(state.me?.prefs).toString()
    return TodoRows.sections(page, state, key).flatMap { it.rows }.distinctBy { it.todo.id }.filter { row ->
        val date = row.todo.whenDay?.date
        !row.done && date != null && date < day
    }
}

/**
 * Home's line for Todos: how many the Today page holds and how many of them are late, read off that page's own rows, so
 * the line says what opening the app shows.
 */
fun AppGraph.todosStatus(connection: Connection): AppStatus =
    connectionStores.get(connection, "status.todos") { scope ->
        val store = todosStore(connection)
        DerivedStatus(
            scope,
            store.state.map { state ->
                val key = todayKey(state) ?: return@map null
                val page = state.pages[key]?.takeIf { it.loaded } ?: return@map null
                val late = lateToday(state).size
                StatusLine(
                    listOfNotNull(
                        StatusPart.TodosToday(TodoRows.count(page, state, key)),
                        StatusPart.TodosLate(late).takeIf { late > 0 },
                    ),
                )
            },
        ) {
            store.loadMe()
            todayKey(store.state.value)?.let { store.load(it) }
        }
    }
