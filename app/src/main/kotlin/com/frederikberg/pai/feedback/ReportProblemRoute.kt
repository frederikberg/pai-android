package com.frederikberg.pai.feedback

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.ui.PlaceholderScreen

/** "Report a problem", about the session [sessionId] when it was opened from one. */
@Composable
fun ReportProblemRoute(
    graph: AppGraph,
    connection: Connection,
    sessionId: String?,
    nav: AppNavigator,
) {
    PlaceholderScreen(stringResource(R.string.feedback_title), nav::back)
}
