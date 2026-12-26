package com.frederikberg.pai.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.SleepState
import com.frederikberg.pai.kit.settings.SleepStore
import com.frederikberg.pai.playback.playback
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.theme.PaiColors
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant

/** Moves [sleep] on as time passes, while the app is in front. */
@Composable
fun SleepClock(
    graph: AppGraph,
    sleep: SleepStore,
    state: SleepState,
) {
    val inFront by graph.lifecycle.inFront.collectAsState()
    LaunchedEffect(state.settings, inFront) {
        while (inFront) {
            sleep.refresh()
            val next = sleep.nextBoundary() ?: break
            delay(Duration.between(Instant.now(), next).toMillis().coerceAtLeast(MINIMUM_WAIT_MS))
        }
    }
}

/**
 * While sleep mode is on, no screen about the sessions stays open: one reached by a link, a notification or a shortcut
 * leads Home, which says until when. Reading a reply aloud stops as the window begins.
 */
@Composable
fun SleepGate(
    graph: AppGraph,
    connection: Connection,
    state: SleepState,
    controller: NavHostController,
    nav: AppNavigator,
) {
    val entry by controller.currentBackStackEntryAsState()
    val context = LocalContext.current
    val resources = LocalResources.current
    val blocked = state.asleep && entry?.destination?.isSessionSurface() == true
    LaunchedEffect(state.asleep) { if (state.asleep) graph.playback(connection).pause() }
    LaunchedEffect(blocked) {
        if (!blocked) return@LaunchedEffect
        nav.home()
        val until = state.until ?: return@LaunchedEffect
        graph.notices.show(resources.getString(R.string.settings_sleep_blocked, PaiTime.clock(context, until)))
    }
    if (blocked) Box(Modifier.fillMaxSize().background(PaiColors.current.bg))
}

private fun NavDestination.isSessionSurface(): Boolean =
    hasRoute(Route.Sessions::class) ||
        hasRoute(Route.Session::class) ||
        hasRoute(Route.FileViewer::class) ||
        hasRoute(Route.NewSession::class) ||
        hasRoute(Route.SessionDetails::class) ||
        hasRoute(Route.FullText::class) ||
        hasRoute(Route.TableViewer::class) ||
        hasRoute(Route.Subagents::class) ||
        hasRoute(Route.Terminal::class) ||
        hasRoute(Route.Notifications::class) ||
        hasRoute(Route.Usage::class) ||
        hasRoute(Route.Reports::class) ||
        hasRoute(Route.Report::class)

private const val MINIMUM_WAIT_MS = 1_000L
