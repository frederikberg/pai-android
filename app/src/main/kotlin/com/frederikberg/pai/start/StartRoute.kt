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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.live.OfflineNotice
import com.frederikberg.pai.kit.nav.AppEntry
import com.frederikberg.pai.kit.nav.AppOrder
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.nav.WaitingThing
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.SleepStore
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.notifications.unreadNotifications
import com.frederikberg.pai.openitems.openItems
import com.frederikberg.pai.settings.PinSheet
import com.frederikberg.pai.settings.appOrder
import com.frederikberg.pai.settings.sleepStore
import com.frederikberg.pai.ui.kit.ServiceNotice
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId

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
    val sleep = remember(connection) { graph.sleepStore(connection) }
    val sleeping by sleep.state.collectAsState()
    var waking by rememberSaveable { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    val shown = arranged.first + arranged.rest

    // Until everything was read once, what waits would change under the person's eyes as the answers come in.
    var read by rememberSaveable { mutableStateOf(false) }

    suspend fun readAll() {
        coroutineScope {
            shown.forEach { app -> launch { graph.appStatus(connection, app.id).refresh() } }
            launch { graph.openItems(connection).refresh() }
        }
        read = true
    }
    LaunchedEffect(Unit) {
        delay(READ_AT_MOST_MS)
        read = true
    }
    val waiting =
        waitingThing(
            graph,
            connection,
            shown.map { it.id }.toSet(),
            awake = !sleeping.asleep,
            now.atZone(ZoneId.systemDefault()).toInstant(),
        )
    var answering by rememberSaveable { mutableStateOf<String?>(null) }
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
                sleepUntil = sleeping.until,
                waiting = waiting.takeIf { read },
            ),
        onOpen = { tile ->
            if (arranged.first.any { it.id == tile.id }) nav.switchTo(tile.id) else nav.open(tile.route)
        },
        onSettings = { nav.open(Route.Settings) },
        onNotifications = { nav.open(Route.Notifications()) },
        onAsk = { dictate -> nav.open(Route.NewSession(dictate = dictate)) },
        onWake = { waking = true },
        onWaiting = { thing ->
            when (thing) {
                is WaitingThing.Question -> answering = thing.item.id
                is WaitingThing.Conversation -> nav.openSession(thing.sessionId)
                is WaitingThing.Ring -> nav.open(Route.Alarm())
                is WaitingThing.Late -> nav.open(Route.Todos(todo = thing.todo))
            }
        },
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
    answering?.let { id ->
        QuestionSheet(graph, connection, id, onConversation = nav::openSession) { answering = null }
    }
    if (waking) {
        PinSheet(
            title = stringResource(R.string.settings_sleep_wake),
            check = sleep::check,
            onDismiss = { waking = false },
        ) {
            graph.appScope.launch { sleep.wakeEarly() }
        }
    }
}

/** How long Home waits for a slow answer before it says what waits from what it has. */
private const val READ_AT_MOST_MS = 4_000L

/** The apps this person may open, arranged as they want them on every device. */
@Composable
fun arrangedApps(
    graph: AppGraph,
    connection: Connection,
): State<AppOrder.Arranged> {
    val capabilities by connection.me.capabilities.collectAsState()
    val order by graph.appOrder(connection).collectAsState()
    val asleep by remember(connection) { graph.sleepStore(connection) }.state.collectAsState()
    return remember(capabilities, order, asleep.asleep) {
        val listed = AppRegistry.listed(capabilities)
        // Sleep mode puts the apps about the sessions away, from Home, the bar and the Apps sheet alike.
        val awake = if (asleep.asleep) listed.filterNot { it.id in SleepStore.NIGHT_APPS } else listed
        mutableStateOf(AppOrder.arrange(order, awake))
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
