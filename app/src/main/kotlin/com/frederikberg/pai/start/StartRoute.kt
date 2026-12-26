package com.frederikberg.pai.start

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.live.OfflineNotice
import com.frederikberg.pai.kit.nav.AppEntry
import com.frederikberg.pai.kit.nav.AppOrder
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.notifications.unreadNotifications
import com.frederikberg.pai.settings.appOrder
import com.frederikberg.pai.ui.kit.ServiceNotice
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/** Home wired to the connection: the apps this person may open, in their order, with what each says. */
@Composable
fun StartRoute(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
    service: ServiceNotice?,
) {
    val arranged by arrangedApps(graph, connection)
    val reachability by connection.reachability.collectAsState()
    val unread by graph.unreadNotifications(connection).collectAsState()
    val me by connection.me.me.collectAsState()
    val inFront by graph.lifecycle.inFront.collectAsState()
    val now by minuteClock(inFront)
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    val shown = arranged.first + arranged.rest

    suspend fun readAll() =
        coroutineScope { shown.forEach { app -> launch { graph.appStatus(connection, app.id).refresh() } } }
    // Each time Home comes into view, once it is known what this person has.
    LaunchedEffect(shown.map { it.id }, inFront) {
        connection.me.me.first { it != null }
        if (inFront) readAll()
    }
    StartScreen(
        state =
            StartUiState(
                first = arranged.first.onHome(graph, connection),
                rest = arranged.rest.onHome(graph, connection),
                now = now,
                name =
                    me
                        ?.displayName
                        ?.trim()
                        ?.substringBefore(' ')
                        ?.takeIf { it.isNotEmpty() },
                offline = OfflineNotice.make(reachability),
                service = service,
                unread = unread,
                refreshing = refreshing,
            ),
        onOpen = { tile ->
            if (arranged.first.any { it.id == tile.id }) nav.switchTo(tile.id) else nav.open(tile.route)
        },
        onSettings = { nav.open(Route.Settings) },
        onNotifications = { nav.open(Route.Notifications()) },
        onAsk = { dictate -> nav.open(Route.NewSession(dictate = dictate)) },
        onRefresh = {
            scope.launch {
                refreshing = true
                try {
                    graph.serviceHealth(connection).load()
                    readAll()
                } finally {
                    refreshing = false
                }
            }
        },
    )
}

/** The apps this person may open, arranged as they want them on every device. */
@Composable
fun arrangedApps(
    graph: AppGraph,
    connection: Connection,
): State<AppOrder.Arranged> {
    val capabilities by connection.me.capabilities.collectAsState()
    val order by graph.appOrder(connection).collectAsState()
    return remember(capabilities, order) {
        mutableStateOf(AppOrder.arrange(order, AppRegistry.listed(capabilities)))
    }
}

/** The apps as Home and the Apps sheet draw them, each with its line as it stands. */
@Composable
fun List<AppEntry>.onHome(
    graph: AppGraph,
    connection: Connection,
): List<AppOnHome> =
    mapNotNull { app ->
        AppTile.of(app.id)?.let { tile ->
            val line by remember(connection, app.id) { graph.appStatus(connection, app.id).line }.collectAsState()
            AppOnHome(tile, line)
        }
    }

/** The time, right to the minute while the app is in front: the greeting and the day turn by themselves. */
@Composable
private fun minuteClock(inFront: Boolean): State<LocalDateTime> =
    produceState(LocalDateTime.now(), inFront) {
        while (inFront) {
            value = LocalDateTime.now()
            delay((60 - value.second) * 1000L)
        }
    }
