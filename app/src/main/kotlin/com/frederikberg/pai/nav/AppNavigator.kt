package com.frederikberg.pai.nav

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import com.frederikberg.pai.kit.nav.DeepLink
import com.frederikberg.pai.kit.nav.TodoDoor
import com.frederikberg.pai.kit.nav.TodoPage
import com.frederikberg.pai.start.AppTile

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

    /**
     * Goes back to the session's own screen when it is open further down the stack, so that nothing is opened twice;
     * else opens it.
     */
    fun returnToSession(id: String) = openSession(id)

    /** The same for the new-session screen. */
    fun returnToNewSession() = open(Route.NewSession())

    /** Goes to Home ([id] is [HOME_ID]) or to one of the person's first apps, each where it was left. */
    fun switchTo(id: String)

    /** Goes to Home from wherever the person is; the screens left are not kept. */
    fun home()

    /**
     * Shows what [link] names. From the start screen alone the whole path opens, so Back walks up
     * through the app; anywhere else only the target opens on top, so Back returns to where the
     * person was.
     */
    fun openLink(link: DeepLink)
}

/** The navigator, for a part several screens embed (the message box); null in a preview or another activity. */
val LocalAppNavigator = staticCompositionLocalOf<AppNavigator?> { null }

/** The routes a link lands on, the app's first screen first. */
fun DeepLink.routes(): List<Route> =
    when (this) {
        is DeepLink.Session -> listOf(Route.Sessions, Route.Session(id, messageId = messageId))
        is DeepLink.Notification ->
            sessionId?.let { listOf(Route.Sessions, Route.Session(it, notificationId = id)) }
                ?: listOf(Route.Notifications(notificationId = id))
        DeepLink.Sessions -> listOf(Route.Sessions)
        is DeepLink.CreateSession -> listOf(Route.Sessions, Route.NewSession(type))
        is DeepLink.QuickActions -> listOf(Route.QuickActions(camera))
        DeepLink.OpenItems -> listOf(Route.Reports(Route.Reports.OPEN_ITEMS))
        DeepLink.Notifications -> listOf(Route.Notifications())
        is DeepLink.Reports -> listOfNotNull(Route.Reports(), id?.let { Route.Report(it) })
        is DeepLink.Alarm -> listOf(Route.Alarm(id, create))
        DeepLink.Weather -> listOf(Route.Weather)
        DeepLink.Usage -> listOf(Route.Usage)
        is DeepLink.Todos ->
            when (val page = page) {
                null ->
                    if (door == TodoDoor.Search) {
                        listOf(Route.Todos(), Route.TodosSearch)
                    } else {
                        listOf(Route.Todos(todo, door))
                    }
                is TodoPage.View -> listOf(Route.Todos(), Route.TodosPage("v/${page.id}", todo))
                is TodoPage.List -> listOf(Route.Todos(), Route.TodosPage("l/${page.id}", todo))
                TodoPage.Calendar -> listOf(Route.Todos(), Route.TodosCalendar)
            }
    }

/** The place of the navigation bar that is no app. */
const val HOME_ID = "home"

/** [AppNavigator] over the one navigation controller of the signed-in app. */
class ControllerNavigator(
    private val controller: NavHostController,
) : AppNavigator {
    /** A page without arguments that is already in front is not opened over itself. */
    override fun open(route: Route) {
        controller.navigate(route) { launchSingleTop = route is Route.OnePage }
    }

    override fun back() {
        if (controller.previousBackStackEntry != null) controller.popBackStack()
    }

    override fun openSession(
        id: String,
        messageId: Long?,
        notificationId: String?,
    ) = open(Route.Session(id, messageId, notificationId))

    override fun returnToSession(id: String) {
        val open = controller.currentBackStack.value.lastOrNull { it.destination.hasRoute<Route.Session>() }
        if (open != null && open.toRoute<Route.Session>().id == id) {
            controller.popBackStack<Route.Session>(inclusive = false)
        } else {
            openSession(id)
        }
    }

    override fun returnToNewSession() {
        if (!controller.popBackStack<Route.NewSession>(inclusive = false)) open(Route.NewSession())
    }

    /**
     * The navigation bar is only drawn on Home and on the first screens of the apps in it, so the screen left is
     * always one of those. What lies above Home is kept with its places and comes back when its app is chosen again.
     */
    override fun switchTo(id: String) {
        val app = AppTile.of(id)?.route
        val current = controller.currentDestination ?: return
        if (current.hasRoute((app ?: Route.Start)::class)) return
        if (app != null && controller.popBackStack(app::class, inclusive = false)) return
        // Opened from inside another app, the screen left would cover that app the next time it is chosen.
        val below = controller.previousBackStackEntry?.destination
        if (below != null && !below.hasRoute(Route.Start::class)) controller.popBackStack()
        controller.popBackStack<Route.Start>(inclusive = false, saveState = true)
        if (app != null) {
            controller.navigate(app) {
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    override fun home() {
        controller.popBackStack<Route.Start>(inclusive = false)
    }

    override fun openLink(link: DeepLink) {
        val routes = link.routes()
        if (controller.previousBackStackEntry == null) {
            routes.forEach(::open)
        } else {
            open(routes.last())
        }
    }
}
