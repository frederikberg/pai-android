package com.frederikberg.pai.notifications

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** How many notifications of [connection] are unread, for the badge on the start screen's bell. */
fun AppGraph.unreadNotifications(connection: Connection): StateFlow<Int> =
    connectionStores.get(connection, "notifications.unread") { MutableStateFlow(0) }
