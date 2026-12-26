package com.frederikberg.pai.nav

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.todos.TodosRoute
import com.frederikberg.pai.todos.calendar.CalendarRoute
import com.frederikberg.pai.todos.search.TodoSearchScreen
import com.frederikberg.pai.todos.settings.TodosSettingsScreen

/** The Todos app: its home and one view or list. */
fun NavGraphBuilder.todosDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    firstScreen<Route.Todos>(AppRegistry.TODOS) { entry ->
        val route = entry.toRoute<Route.Todos>()
        TodosRoute(graph, connection, nav, page = null, todo = route.todo, door = route.door)
    }
    composable<Route.TodosPage> { entry ->
        val route = entry.toRoute<Route.TodosPage>()
        TodosRoute(graph, connection, nav, page = route.key, todo = route.todo)
    }
    composable<Route.TodosSearch> { TodoSearchScreen(graph, connection, nav) }
    composable<Route.TodosSettings> { entry ->
        TodosSettingsScreen(graph, connection, entry.toRoute<Route.TodosSettings>().page, nav)
    }
    composable<Route.TodosCalendar> { CalendarRoute(graph, connection, nav::back) }
}
