package com.frederikberg.pai.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.dictation.RecordingReturnHost
import com.frederikberg.pai.feedback.CrashRecorder
import com.frederikberg.pai.feedback.CrashSheetHost
import com.frederikberg.pai.feedback.reportWaiting
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.notifications.ArrivalBannerOverlay
import com.frederikberg.pai.notifications.unreadNotifications
import com.frederikberg.pai.settings.sleepStore
import com.frederikberg.pai.start.AppTile
import com.frederikberg.pai.start.AppsSheet
import com.frederikberg.pai.start.StartRoute
import com.frederikberg.pai.start.WelcomeGuideHost
import com.frederikberg.pai.start.arrangedApps
import com.frederikberg.pai.start.onHome
import com.frederikberg.pai.start.serviceHealth
import com.frederikberg.pai.ui.AppHeaderControls
import com.frederikberg.pai.ui.LocalAppHeader
import com.frederikberg.pai.ui.NoticesOn
import com.frederikberg.pai.ui.kit.LocalNoticeBoard
import com.frederikberg.pai.ui.kit.NavigationItem
import com.frederikberg.pai.ui.kit.NoticeBoard
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiSnackbarHost
import com.frederikberg.pai.ui.kit.ServiceNotice
import com.frederikberg.pai.ui.theme.PaiColors
import kotlinx.coroutines.flow.filterNotNull

/**
 * The signed-in app: one navigation host whose destinations each area declares in its own
 * `<Area>Destinations.kt`, the navigation bar and the Apps sheet, the notices and the arrival banner over every
 * screen, and the one place a link from outside ([AppGraph.deepLinks]) is opened.
 */
@Composable
fun AppNavigation(
    graph: AppGraph,
    connection: Connection,
) {
    val controller = rememberNavController()
    val nav = remember(controller) { ControllerNavigator(controller) }
    LaunchedEffect(graph, nav) {
        graph.deepLinks.pending
            .filterNotNull()
            .collect { graph.deepLinks.consume()?.let(nav::openLink) }
    }
    LaunchedEffect(controller) {
        controller.currentBackStackEntryFlow.collect { entry ->
            CrashRecorder.screen =
                entry.destination.route
                    ?.substringBefore('/')
                    ?.substringBefore('?')
        }
    }
    // Where the person is, for the strip that leads back to a message box a take is running into.
    val inFront by controller.currentBackStackEntryAsState()
    val front: Route? =
        inFront?.let { entry ->
            when {
                entry.destination.hasRoute<Route.Session>() -> entry.toRoute<Route.Session>()
                entry.destination.hasRoute<Route.NewSession>() -> entry.toRoute<Route.NewSession>()
                else -> null
            }
        }
    val unread by graph.unreadNotifications(connection).collectAsState()
    val reportWaiting by graph.reportWaiting(connection).collectAsState()
    val signedOut by remember(connection) { graph.serviceHealth(connection).signedOut }.collectAsState()
    val service = if (signedOut) ServiceNotice(stringResource(R.string.start_service_signed_out)) else null
    var appsOpen by rememberSaveable { mutableStateOf(false) }
    val sleep = remember(connection) { graph.sleepStore(connection) }
    val sleeping by sleep.state.collectAsState()
    SleepClock(graph, sleep, sleeping)
    val shownUnread = if (sleeping.asleep) 0 else unread
    val header =
        remember(nav, shownUnread, reportWaiting, service) {
            AppHeaderControls(
                unread = shownUnread,
                onApps = { appsOpen = true },
                onNotifications = { nav.open(Route.Notifications()) },
                onReportProblem = { nav.open(Route.ReportProblem(it)) },
                reportWaiting = reportWaiting,
                serviceNotice = service,
            )
        }
    val arranged by arrangedApps(graph, connection)
    val places = navigationPlaces(arranged.first.mapNotNull { AppTile.of(it.id) }, shownUnread, nav)
    val motion = remember(arranged) { ScreenMotion(arranged.first.map { it.id }.toSet()) }
    val board = remember { NoticeBoard() }
    NoticesOn(board, graph.notices)
    CompositionLocalProvider(
        LocalAppHeader provides header,
        LocalAppNavigator provides nav,
        LocalNavigationPlaces provides places,
        LocalNoticeBoard provides board,
    ) {
        Box(Modifier.fillMaxSize().background(PaiColors.current.bg)) {
            NavHost(
                controller,
                startDestination = Route.Start,
                enterTransition = { motion.enter(this) },
                exitTransition = { motion.exit(this) },
                popEnterTransition = { motion.popEnter(this) },
                popExitTransition = { motion.popExit(this) },
            ) {
                firstScreen<Route.Start>(HOME_ID) {
                    // Home says in a card what the other first screens say in a line under their bar.
                    val controls = LocalAppHeader.current
                    CompositionLocalProvider(LocalAppHeader provides controls?.copy(serviceNotice = null)) {
                        StartRoute(graph, connection, nav, controls?.serviceNotice)
                    }
                }
                sessionsDestinations(graph, connection, nav)
                transcriptDestinations(graph, connection, nav)
                composeDestinations(graph, connection, nav)
                notificationsDestinations(graph, connection, nav)
                settingsDestinations(graph, connection, nav)
                openItemsDestinations(graph, connection, nav)
                sessionToolsDestinations(graph, connection, nav)
                placesDestinations(graph, connection, nav)
                reportsDestinations(graph, connection, nav)
                todosDestinations(graph, connection, nav)
                quickActionsDestinations(graph, connection, nav)
                feedbackDestinations(graph, connection, nav)
            }
            SleepGate(graph, connection, sleeping, controller, nav)
            RecordingReturnHost(graph, connection, nav, front)
            if (!sleeping.asleep) {
                ArrivalBannerOverlay(
                    graph,
                    connection,
                    nav,
                    Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing),
                )
            }
            PaiSnackbarHost(board, Modifier.align(Alignment.BottomCenter))
            WelcomeGuideHost(graph, connection)
        }
        if (appsOpen) {
            AppsSheet(
                apps = (arranged.first + arranged.rest).onHome(graph, connection),
                unread = unread,
                onOpen = { nav.open(it.route) },
                onHome = nav::home,
                onDismiss = { appsOpen = false },
            )
        }
        CrashSheetHost(graph, connection)
    }
}

@Composable
private fun navigationPlaces(
    first: List<AppTile>,
    unread: Int,
    nav: AppNavigator,
): NavigationPlaces {
    val home = NavigationItem(HOME_ID, stringResource(R.string.app_home), PaiIcons.home, PaiIcons.homeFill)
    val apps =
        first.map {
            val badge = if (it.id == AppRegistry.NOTIFICATIONS) unread else 0
            NavigationItem(it.id, stringResource(it.label), it.icon, it.filledIcon, badge)
        }
    return NavigationPlaces(listOf(home) + apps, nav::switchTo)
}
