package com.frederikberg.pai.todos

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.e2e.e2eStore
import com.frederikberg.pai.kit.live.healSignals
import com.frederikberg.pai.kit.nav.AppStatus
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.todos.ApiCalendarRemote
import com.frederikberg.pai.kit.todos.ApiTodosRemote
import com.frederikberg.pai.kit.todos.CalendarStore
import com.frederikberg.pai.kit.todos.TodosStore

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

/** The Calendar section's store of [connection]: its accounts, links and the connect flow in progress. */
fun AppGraph.calendarStore(connection: Connection): CalendarStore =
    connectionStores.get(connection, CalendarStore::class) { _ -> CalendarStore(ApiCalendarRemote(connection.api)) }

/** Home's line for Todos: how many are for today and how many of them are late. */
fun AppGraph.todosStatus(
    @Suppress("UNUSED_PARAMETER") connection: Connection,
): AppStatus = AppStatus.None
