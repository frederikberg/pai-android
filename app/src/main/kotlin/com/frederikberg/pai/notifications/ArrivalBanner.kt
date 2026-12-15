package com.frederikberg.pai.notifications

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.nav.DeepLink
import com.frederikberg.pai.kit.notifications.Arrival
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator

object ArrivalBannerTags {
    const val BANNER = "arrival-banner"
}

/**
 * A notification arriving while the app is open, shown over any screen for a moment (the server pushes
 * nothing to a phone in use); mounted once above the navigation. A press opens the notifications. It also
 * starts what runs while someone is signed in: presence, and taking back tray notifications read elsewhere.
 */
@Composable
fun ArrivalBannerOverlay(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(graph, connection) { graph.startNotificationsRuntime(connection) }
    val banners = graph.arrivalBanners(connection)
    val arrival by banners.current.collectAsState()
    // The open list takes the arrival in itself.
    val listOpen by graph.notificationsStore(connection).isOpen.collectAsState()
    val shown = arrival
    if (shown != null && !listOpen) {
        ArrivalBanner(shown, onOpen = {
            banners.dismiss()
            nav.openLink(DeepLink.Notifications)
        }, modifier)
    }
}

/** One arrival: its title over a card at the top, a press anywhere on it opens the notifications. */
@Composable
fun ArrivalBanner(
    arrival: Arrival,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Surface(
            onClick = onOpen,
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth().testTag(ArrivalBannerTags.BANNER),
        ) {
            Text(
                arrival.title.ifBlank { stringResource(R.string.notifications_arrival_untitled) },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}
