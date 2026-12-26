package com.frederikberg.pai.usage

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.nav.AppStatus
import com.frederikberg.pai.kit.nav.DerivedStatus
import com.frederikberg.pai.kit.nav.StatusLine
import com.frederikberg.pai.kit.nav.StatusPart
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.usage.UsageStore
import com.frederikberg.pai.kit.usage.tightest
import kotlinx.coroutines.flow.map

/** The plan's usage of [connection]'s server, shared by the Usage app and every badge. */
fun AppGraph.usageStore(connection: Connection): UsageStore =
    connectionStores.get(connection, "usage") { UsageStore(connection.api) }

/** Home's line for Usage: the budget with the least left, in words. */
fun AppGraph.usageStatus(connection: Connection): AppStatus =
    connectionStores.get(connection, "status.usage") { scope ->
        val store = usageStore(connection)
        DerivedStatus(
            scope,
            store.state.map { state -> state.tightest()?.let { StatusLine(StatusPart.Usage(it)) } },
        ) {
            store.refresh()
            // Only a guest has a month of ultra-fast; the owner's answer to that route is another thing.
            val capabilities = connection.me.capabilities.value
            if (capabilities.role != null && !capabilities.isOwner) store.loadCredit()
        }
    }
