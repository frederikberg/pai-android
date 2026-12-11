package com.frederikberg.pai.nav

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.PlaceholderScreen

/** One session: its transcript, and a file it names. */
fun NavGraphBuilder.transcriptDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    composable<Route.Session> { PlaceholderScreen(stringResource(R.string.transcript_title), nav::back) }
    composable<Route.FileViewer> { PlaceholderScreen(stringResource(R.string.transcript_file_title), nav::back) }
}
