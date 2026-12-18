package com.frederikberg.pai.settings

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.live.healSignals
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.GuideMarks
import com.frederikberg.pai.kit.settings.HelpStore
import com.frederikberg.pai.kit.settings.PushDevicesStore
import com.frederikberg.pai.kit.settings.SettingsStore
import com.frederikberg.pai.kit.settings.SignInsStore
import com.frederikberg.pai.kit.settings.WatchKeysStore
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

/** The person's phones and browsers with their notification ticks and pauses; read again when the account stream reconnects. */
fun AppGraph.pushDevicesStore(connection: Connection): PushDevicesStore =
    connectionStores.get(connection, "settings.pushDevices") { scope ->
        PushDevicesStore(connection.api).also { store ->
            scope.launch { connection.healSignals().collect { store.load() } }
        }
    }

/** The person's signed-in phones and browsers. */
fun AppGraph.signInsStore(connection: Connection): SignInsStore =
    connectionStores.get(connection, "settings.signIns") { SignInsStore(connection.api) }

/** The person's watch keys; a new key's plain text lives in this store until it is acknowledged. */
fun AppGraph.watchKeysStore(connection: Connection): WatchKeysStore =
    connectionStores.get(connection, "settings.watchKeys") { WatchKeysStore(connection.api) }

/** The words of the welcome guide and Help; the dismissals of the guide live in this app's settings preferences. */
fun AppGraph.helpStore(connection: Connection): HelpStore =
    connectionStores.get(connection, "settings.help") {
        val prefs = prefs("settings")
        HelpStore(
            connection.api,
            object : GuideMarks {
                override fun seen(identity: String) = prefs.contains(guideKey(identity))

                override fun markSeen(identity: String) = prefs.edit().putBoolean(guideKey(identity), true).apply()
            },
        )
    }

private fun guideKey(identity: String) = "guide_seen:$identity"
