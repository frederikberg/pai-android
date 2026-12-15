package com.frederikberg.pai.settings

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.live.healSignals
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.SettingsStore
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * The registry of [connection]'s server: read from the copy of the last answer first, then from the
 * server, and again each time the account stream reconnects.
 */
fun AppGraph.settingsStore(connection: Connection): SettingsStore =
    connectionStores.get(connection, "settings.registry") { scope ->
        SettingsStore(connection.api, cacheStore(connection, "settings")).also { store ->
            scope.launch {
                store.restore()
                store.load()
            }
            scope.launch { connection.healSignals().collect { store.load() } }
        }
    }

/** The person's `app_order` setting, which the start screen draws its apps in; empty is the default order. */
fun AppGraph.appOrder(connection: Connection): StateFlow<List<String>> = settingsStore(connection).appOrder
