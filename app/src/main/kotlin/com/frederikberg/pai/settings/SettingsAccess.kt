package com.frederikberg.pai.settings

import androidx.core.content.edit
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.api.patchSleep
import com.frederikberg.pai.kit.live.healSignals
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.GuideMarks
import com.frederikberg.pai.kit.settings.HelpStore
import com.frederikberg.pai.kit.settings.PushDevicesStore
import com.frederikberg.pai.kit.settings.SettingsStore
import com.frederikberg.pai.kit.settings.SignInsStore
import com.frederikberg.pai.kit.settings.SleepStorage
import com.frederikberg.pai.kit.settings.SleepStore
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

/**
 * Sleep mode, whose settings are this phone's own and whose window the server is told, so that it holds this phone's
 * pushes back. It is told again each time the account stream reconnects.
 */
fun AppGraph.sleepStore(connection: Connection): SleepStore =
    connectionStores.get(connection, "settings.sleep") { scope ->
        val prefs = prefs("sleep")
        val devices = pushDevicesStore(connection)
        val storage =
            object : SleepStorage {
                override fun read(): String? = prefs.getString(SLEEP, null)

                override fun write(text: String) = prefs.edit { putString(SLEEP, text) }
            }
        // A phone without push has no row on the server, and nothing there to hold back.
        SleepStore(storage, { choice ->
            devices.load()
            val mine =
                devices.state.value.devices
                    ?.firstOrNull { it.thisDevice }
            if (mine != null) {
                connection.api.patchSleep(mine.id, choice)
                devices.load()
            }
        }).also { store ->
            scope.launch { store.sync() }
            scope.launch { connection.healSignals().collect { store.sync() } }
        }
    }

private const val SLEEP = "settings"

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
