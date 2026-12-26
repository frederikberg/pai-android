package com.frederikberg.pai.notifications

import android.content.SharedPreferences
import androidx.core.content.edit
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.api.reportPresence
import com.frederikberg.pai.kit.live.NotificationEvent
import com.frederikberg.pai.kit.live.healSignals
import com.frederikberg.pai.kit.nav.AppStatus
import com.frederikberg.pai.kit.nav.DerivedStatus
import com.frederikberg.pai.kit.nav.StatusLine
import com.frederikberg.pai.kit.nav.StatusPart
import com.frederikberg.pai.kit.notifications.ApiNotificationsRemote
import com.frederikberg.pai.kit.notifications.ArrivalBanners
import com.frederikberg.pai.kit.notifications.FilterMemory
import com.frederikberg.pai.kit.notifications.NotificationsStore
import com.frederikberg.pai.kit.notifications.PresenceReporter
import com.frederikberg.pai.kit.notifications.SourceChoice
import com.frederikberg.pai.kit.push.TrayReconciliation
import com.frederikberg.pai.kit.session.Connection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import java.util.UUID

private const val NOTIFICATIONS_AREA = "notifications"

/**
 * The notification feed of [connection], kept for as long as the sign-in lasts: the counts follow the
 * account stream whether or not the screen is open, so the bell is right wherever it is drawn. Whether
 * this person has scheduled runs to tell apart follows their role.
 */
fun AppGraph.notificationsStore(connection: Connection): NotificationsStore =
    connectionStores.get(connection, NotificationsStore::class) { scope ->
        val store =
            NotificationsStore(
                ApiNotificationsRemote(connection.api),
                scope,
                PreferencesFilterMemory(prefs(NOTIFICATIONS_AREA)),
            )
        store.start(connection.streams.notifications.events, connection.healSignals())
        scope.launch { connection.me.capabilities.collect { store.setScheduledSource(it.isOwner) } }
        store
    }

/** How many notifications of [connection] are unread, for the bell. */
fun AppGraph.unreadNotifications(connection: Connection): StateFlow<Int> = notificationsStore(connection).unread

/** The banner for a notification that arrives while the app is open. */
fun AppGraph.arrivalBanners(connection: Connection): ArrivalBanners =
    connectionStores.get(connection, ArrivalBanners::class) { scope ->
        val store = notificationsStore(connection)
        ArrivalBanners(
            scope,
            inFront = lifecycle.inFront,
            unread = store.unread,
            notificationsOpen = store.isOpen,
        ).also { it.follow(connection.streams.notifications.events) }
    }

/**
 * What runs for as long as someone is signed in, started once by the overlay mounted above the
 * navigation: presence, so the server pushes nothing to any device while this app is in front, and
 * the tray, whose notifications are taken back once their row is read anywhere. Starting it again
 * for the same connection does nothing.
 */
fun AppGraph.startNotificationsRuntime(connection: Connection) {
    connectionStores.get(connection, "notifications.runtime") { scope ->
        val clientId = clientId()
        val presence =
            PresenceReporter(lifecycle.inFront, { active -> connection.api.reportPresence(clientId, active) })
        scope.launch { presence.run() }
        val notifier = push.notifier
        val readElsewhere: Flow<Unit> =
            connection.streams.notifications.events
                .filterIsInstance<NotificationEvent.Read>()
                .map { }
        scope.launch {
            // The server tells a phone in the background nothing when a row is read, so the tray is checked on coming back too.
            merge(lifecycle.inFront.filter { it }.map { }, readElsewhere).collect {
                val shown = notifier.shownNotificationIds()
                if (shown.isNotEmpty()) {
                    TrayReconciliation.readAmong(connection.api, shown).forEach(notifier::cancelNotification)
                }
            }
        }
    }
}

/** Names this install to the server's presence table; kept in preferences so a restart reports as the same client. */
private fun AppGraph.clientId(): String {
    val prefs = prefs(NOTIFICATIONS_AREA)
    return prefs.getString(CLIENT_ID, null)
        ?: "android-${UUID.randomUUID()}".also { prefs.edit { putString(CLIENT_ID, it) } }
}

private const val CLIENT_ID = "client_id"

/** The last filter, on this phone only. */
private class PreferencesFilterMemory(
    private val prefs: SharedPreferences,
) : FilterMemory {
    override var kindId: String
        get() = prefs.getString(KIND, null) ?: com.frederikberg.pai.kit.notifications.NotificationFilter.ALL
        set(value) = prefs.edit { putString(KIND, value) }

    override var source: SourceChoice
        get() = SourceChoice.of(prefs.getString(SOURCE, null))
        set(value) = prefs.edit { putString(SOURCE, value.wire) }

    override var unreadOnly: Boolean
        get() = prefs.getBoolean(UNREAD_ONLY, false)
        set(value) = prefs.edit { putBoolean(UNREAD_ONLY, value) }

    private companion object {
        const val KIND = "filter_kind"
        const val SOURCE = "filter_source"
        const val UNREAD_ONLY = "filter_unread_only"
    }
}

/** Home's line for Notifications: how many are new. */
fun AppGraph.notificationsStatus(connection: Connection): AppStatus =
    connectionStores.get(connection, "status.notifications") { scope ->
        val lines = unreadNotifications(connection).map { if (it > 0) StatusLine(StatusPart.New(it)) else null }
        DerivedStatus(scope, lines)
    }
