package com.frederikberg.pai.quickactions

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.ui.PlaceholderScreen

/** The Quick Actions app: tiles that do one thing each. */
@Composable
fun QuickActionsRoute(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    PlaceholderScreen(stringResource(R.string.quickactions_title), nav::back)
}
