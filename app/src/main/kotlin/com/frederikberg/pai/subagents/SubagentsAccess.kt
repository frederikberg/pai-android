package com.frederikberg.pai.subagents

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.subagents.ApiSubagentPages
import com.frederikberg.pai.kit.subagents.ApiSubagentRemote
import com.frederikberg.pai.kit.subagents.SubagentControlsStore
import com.frederikberg.pai.kit.subagents.SubagentListStore

private data class ControlsKey(
    val sessionId: String,
)

private data class ListKey(
    val parentId: String,
)

/** What the bar under subagent [sessionId]'s transcript offers; kept for the sign-in, so what was typed survives leaving the screen. */
fun AppGraph.subagentControls(
    connection: Connection,
    sessionId: String,
): SubagentControlsStore =
    connectionStores.get(connection, ControlsKey(sessionId)) { scope ->
        SubagentControlsStore(sessionId, ApiSubagentRemote(connection.api), scope)
    }

/** The subagents of [parentId]. */
fun AppGraph.subagentList(
    connection: Connection,
    parentId: String,
): SubagentListStore =
    connectionStores.get(
        connection,
        ListKey(parentId),
    ) { SubagentListStore(parentId, ApiSubagentPages(connection.api)) }
