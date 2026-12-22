package com.frederikberg.pai.nav

import androidx.navigation.NavHostController
import com.frederikberg.pai.kit.nav.DeepLink
import com.frederikberg.pai.kit.nav.TodoPage

/**
 * How a screen moves the person: every destination function gets one, and no screen touches the
 * navigation controller itself.
 */
interface AppNavigator {
    fun open(route: Route)

    /** Back one screen; on the start screen it does nothing (the system leaves the app). */
    fun back()

    fun openSession(
        id: String,
        messageId: Long? = null,
        notificationId: String? = null,
    )

    /** Replaces everything above the start screen with [routes]. */
    fun replaceStack(routes: List<Route>)

    /**
     * Shows what [link] names. From the start screen alone the whole path opens, so Back walks up
     * through the app; anywhere else only the target opens on top, so Back returns to where the
     * person was.
     */
    fun openLink(link: DeepLink)
}

/** The routes a link lands on, the app's first screen first. */
fun DeepLink.routes(): List<Route> =
    when (this) {
        is DeepLink.Session -> listOf(Route.Sessions, Route.Session(id, messageId = messageId))
        is DeepLink.Notification ->
            sessionId?.let { listOf(Route.Sessions, Route.Session(it, notificationId = id)) }
                ?: listOf(Route.Notifications(notificationId = id))
        DeepLink.Sessions -> listOf(Route.Sessions)
        DeepLink.CreateSession -> listOf(Route.Sessions, Route.NewSession)
        DeepLink.Notifications -> listOf(Route.Notifications())
        is DeepLink.Reports -> listOfNotNull(Route.Reports, id?.let { Route.Report(it) })
        is DeepLink.Alarm -> listOf(Route.Alarm(id))
        DeepLink.Weather -> listOf(Route.Weather)
        is DeepLink.Todos ->
            when (val page = page) {
                null -> listOf(Route.Todos(todo))
                is TodoPage.View -> listOf(Route.Todos(), Route.TodosPage("v/${page.id}", todo))
                is TodoPage.List -> listOf(Route.Todos(), Route.TodosPage("l/${page.id}", todo))
                TodoPage.Calendar -> listOf(Route.Todos(), Route.TodosCalendar)
            }
    }

/** [AppNavigator] over the one navigation controller of the signed-in app. */
class ControllerNavigator(
    private val controller: NavHostController,
) : AppNavigator {
    override fun open(route: Route) {
        controller.navigate(route)
    }

    override fun back() {
        if (controller.previousBackStackEntry != null) controller.popBackStack()
    }

    override fun openSession(
        id: String,
        messageId: Long?,
        notificationId: String?,
    ) = open(Route.Session(id, messageId, notificationId))

    override fun replaceStack(routes: List<Route>) {
        controller.popBackStack(Route.Start, inclusive = false)
        routes.filter { it != Route.Start }.forEach { controller.navigate(it) }
    }

    override fun openLink(link: DeepLink) {
        val routes = link.routes()
        if (controller.previousBackStackEntry == null) {
            routes.forEach { controller.navigate(it) }
        } else {
            controller.navigate(routes.last())
        }
    }
}
