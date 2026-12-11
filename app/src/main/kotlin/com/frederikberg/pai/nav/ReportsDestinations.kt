package com.frederikberg.pai.nav

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.PlaceholderScreen

/** The Reports app: the list and one report. */
fun NavGraphBuilder.reportsDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    composable<Route.Reports> { PlaceholderScreen(stringResource(R.string.app_reports), nav::back) }
    composable<Route.Report> { PlaceholderScreen(stringResource(R.string.reports_report_title), nav::back) }
}
