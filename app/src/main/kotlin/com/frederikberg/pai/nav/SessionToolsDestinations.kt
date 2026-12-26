package com.frederikberg.pai.nav

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.terminal.TerminalScreen
import com.frederikberg.pai.terminal.openTerminal
import com.frederikberg.pai.ui.PlaceholderScreen
import kotlinx.coroutines.launch

/** A session's terminal. */
fun NavGraphBuilder.sessionToolsDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    composable<Route.PastRecordings> {
        PlaceholderScreen(stringResource(R.string.sessiontools_past_recordings_title), nav::back)
    }
    composable<Route.Terminal> { entry ->
        val sessionId = entry.toRoute<Route.Terminal>().sessionId
        val store = remember(sessionId) { graph.openTerminal(connection, sessionId) }
        DisposableEffect(store) {
            store.start()
            onDispose { store.close() }
        }
        LaunchedEffect(store) { store.failures.collect { graph.notices.show(it) } }
        val scope = rememberCoroutineScope()
        val state by store.state.collectAsState()
        TerminalScreen(
            state = state,
            nowMs = System::currentTimeMillis,
            onSend = store::sendInput,
            onScroll = { direction -> scope.launch { store.scroll(direction) } },
            onBack = nav::back,
        )
    }
}
