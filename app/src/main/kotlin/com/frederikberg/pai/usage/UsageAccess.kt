package com.frederikberg.pai.usage

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.usage.UsageStore

/** The plan's usage of [connection]'s server, shared by the Usage app and every badge. */
fun AppGraph.usageStore(connection: Connection): UsageStore =
    connectionStores.get(connection, "usage") { UsageStore(connection.api) }
