package com.frederikberg.pai.todos

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.live.healSignals
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.todos.ApiTodosRemote
import com.frederikberg.pai.kit.todos.TodosStore

/**
 * The Todos store of [connection], kept for as long as the sign-in lasts. The queue of changes is
 * kept per server in the files store, so a tick made offline is still sent after a restart.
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
        )
    }
