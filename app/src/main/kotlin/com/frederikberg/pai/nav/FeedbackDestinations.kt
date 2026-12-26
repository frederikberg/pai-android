package com.frederikberg.pai.nav

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.feedback.ReportProblemRoute
import com.frederikberg.pai.kit.session.Connection

/** Saying what went wrong. */
fun NavGraphBuilder.feedbackDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    composable<Route.ReportProblem> { entry ->
        ReportProblemRoute(graph, connection, entry.toRoute<Route.ReportProblem>().sessionId, nav)
    }
}
