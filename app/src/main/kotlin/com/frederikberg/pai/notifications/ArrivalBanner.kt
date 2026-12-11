package com.frederikberg.pai.notifications

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator

/** A notification arriving while the app is open, shown over any screen; mounted once above the navigation. Draws nothing. */
@Composable
fun ArrivalBannerOverlay(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
    modifier: Modifier = Modifier,
) {
    Box(modifier)
}
