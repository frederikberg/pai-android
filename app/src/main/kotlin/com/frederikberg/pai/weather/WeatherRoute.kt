package com.frederikberg.pai.weather

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/**
 * The Weather screen wired to the connection. Each time the app is in front on this screen the
 * phone's approximate position is reported (when allowed, at most every ten minutes) and the answer
 * read again, so the weather is for where the phone is now.
 */
@Composable
fun WeatherRoute(
    graph: AppGraph,
    connection: Connection,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val store = remember(graph, connection) { graph.weatherStore(connection) }
    val reporter = remember(graph, connection) { graph.locationReporter(connection) }
    val devices = remember(graph, connection) { graph.locationDevices(connection) }
    val state by store.state.collectAsState()
    val inFront by graph.lifecycle.inFront.collectAsState()
    val scope = rememberCoroutineScope()
    val denied = stringResource(R.string.places_weather_position_denied)

    suspend fun reportAndRead(force: Boolean) {
        if (reporter.report(force)) store.load()
    }

    // Sharing is the person's own choice of this phone as the reporting one, then the report itself.
    suspend fun shareThisPhone() {
        if (devices.useThisPhone(true)) reportAndRead(force = true)
    }

    val request =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) scope.launch { shareThisPhone() } else graph.notices.show(denied)
        }

    LaunchedEffect(store) { store.keepFresh() }
    LaunchedEffect(inFront) { if (inFront) reportAndRead(force = false) }
    LaunchedEffect(state.error) {
        state.error?.let {
            graph.notices.show(it)
            store.errorShown()
        }
    }
    var refreshing by remember { mutableStateOf(false) }
    WeatherScreen(
        state = state,
        refreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                // Where the phone is now, then the weather there.
                reporter.report(true)
                store.load()
                refreshing = false
            }
        },
        now = Instant.now(),
        zone = ZoneId.systemDefault(),
        onShare = {
            if (AndroidPositionProvider.isPermitted(context)) {
                scope.launch { shareThisPhone() }
            } else {
                request.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        },
        onRetry = { scope.launch { store.load() } },
        onBack = onBack,
    )
}
