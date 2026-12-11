package com.frederikberg.pai.terminal

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.terminal.ApiTerminalRemote
import com.frederikberg.pai.kit.terminal.TerminalStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * A terminal for [sessionId], not yet connected. It is not kept with the connection's other stores: the
 * agent captures the pane only while somebody watches, so the screen that shows it starts it and
 * closes it.
 */
fun AppGraph.openTerminal(
    connection: Connection,
    sessionId: String,
): TerminalStore {
    val scope = CoroutineScope(appScope.coroutineContext + SupervisorJob(appScope.coroutineContext[Job]))
    return TerminalStore(
        scope,
        connection.streams.openTerminal(sessionId),
        ApiTerminalRemote(connection.api, sessionId),
        closeStream = {
            connection.streams.closeTerminal(it)
            scope.cancel()
        },
    )
}
