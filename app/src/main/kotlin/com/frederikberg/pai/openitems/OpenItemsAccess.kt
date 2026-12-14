package com.frederikberg.pai.openitems

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.composer.draftLines
import com.frederikberg.pai.kit.live.NotificationEvent
import com.frederikberg.pai.kit.live.healSignals
import com.frederikberg.pai.kit.openitems.ApiOpenItemsRemote
import com.frederikberg.pai.kit.openitems.OpenItemsStore
import com.frederikberg.pai.kit.session.Connection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/**
 * The open items of [connection]: refreshed when the account stream says they changed and on every
 * reconnect, with picks that are still on their way sent again when the connection returns and when
 * the app comes to the front. Picks the server has not taken yet are kept on the phone's files, which
 * are cleared with the rest when the person signs out.
 */
fun AppGraph.openItems(connection: Connection): OpenItemsStore =
    connectionStores.get(connection, OpenItemsStore::class) { scope ->
        val decisionsChanged: Flow<Unit> =
            connection.streams.notifications.events
                .filterIsInstance<NotificationEvent.Signal>()
                .filter { it.name == "decisions" }
                .map { }
        val cameToFront: Flow<Unit> = lifecycle.inFront.filter { it }.map { }
        OpenItemsStore(
            remote = ApiOpenItemsRemote(connection.api),
            scope = scope,
            drafts = draftLines(connection),
            canDecide = { connection.me.capabilities.value.canOpenOpenItems },
            awaitKnown = { connection.me.capabilities.first { it.role != null } },
            refreshOn = merge(decisionsChanged, connection.healSignals()),
            retryOn = merge(connection.healSignals(), cameToFront),
            disk = filesStore(connection, OPEN_ITEMS_AREA),
        )
    }

private const val OPEN_ITEMS_AREA = "openitems"
