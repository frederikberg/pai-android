package com.frederikberg.pai.nav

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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.notifications.ArrivalBannerOverlay
import com.frederikberg.pai.notifications.unreadNotifications
import com.frederikberg.pai.settings.WelcomeGuideHost
import com.frederikberg.pai.start.StartRoute
import com.frederikberg.pai.ui.AppHeaderControls
import com.frederikberg.pai.ui.LocalAppHeader
import com.frederikberg.pai.ui.NoticeHost
import kotlinx.coroutines.flow.filterNotNull

/**
 * The signed-in app: one navigation host whose destinations each area declares in its own
 * `<Area>Destinations.kt`, the notices and the arrival banner over every screen, and the one place a
 * link from outside ([AppGraph.deepLinks]) is opened.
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
    val unread by graph.unreadNotifications(connection).collectAsState()
    val header =
        remember(nav, unread) {
            AppHeaderControls(
                unread = unread,
                onApps = { nav.replaceStack(emptyList()) },
                onNotifications = { nav.open(Route.Notifications()) },
            )
        }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalAppHeader provides header) {
            NavHost(controller, startDestination = Route.Start) {
                composable<Route.Start> { StartRoute(graph, connection, nav) }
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
            }
        }
        ArrivalBannerOverlay(
            graph,
            connection,
            nav,
            Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing),
        )
        WelcomeGuideHost(graph, connection)
        NoticeHost(
            graph.notices,
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }
}
