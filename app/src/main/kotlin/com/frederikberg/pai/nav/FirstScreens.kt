package com.frederikberg.pai.nav

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.start.AppTile
import com.frederikberg.pai.ui.LocalAppHeader
import com.frederikberg.pai.ui.kit.NavigationItem
import com.frederikberg.pai.ui.kit.PaiNavigationBar
import com.frederikberg.pai.ui.kit.keepsNoticesAbove
import com.frederikberg.pai.ui.theme.PaiColors

object NavigationBarTags {
    fun item(id: String) = "navigation-$id"
}

/** What stands in the navigation bar, Home first, and what a tap on it does. */
@Immutable
data class NavigationPlaces(
    val items: List<NavigationItem>,
    val onSelect: (String) -> Unit,
)

/** Null where no navigation surrounds the screen. */
val LocalNavigationPlaces = compositionLocalOf<NavigationPlaces?> { null }

private val LocalNavigationBarReplaced = compositionLocalOf<MutableState<Boolean>?> { null }

/** While [replaced], the screen's own bar stands where the navigation bar does (the actions of a selection). */
@Composable
fun ReplacesNavigationBar(replaced: Boolean) {
    val state = LocalNavigationBarReplaced.current ?: return
    DisposableEffect(state, replaced) {
        state.value = replaced
        onDispose { state.value = false }
    }
}

/**
 * The first screen of the app [appId] (an id of [AppRegistry]), or Home. It carries the navigation bar while the
 * person has the app in it, and is an ordinary page with a way back otherwise; the screen itself does not care.
 */
inline fun <reified T : Route> NavGraphBuilder.firstScreen(
    appId: String,
    noinline content: @Composable (NavBackStackEntry) -> Unit,
) {
    composable<T> { entry -> WithNavigationBar(appId) { content(entry) } }
}

@PublishedApi
@Composable
internal fun WithNavigationBar(
    appId: String,
    content: @Composable () -> Unit,
) {
    val places = LocalNavigationPlaces.current
    if (places == null || places.items.none { it.id == appId }) return content()
    val header = LocalAppHeader.current
    val replaced = remember { mutableStateOf(false) }
    // The keyboard covers the bar; what the bar takes is taken off the insets, so the content ends at the keyboard.
    Scaffold(
        bottomBar = {
            if (!replaced.value) {
                PaiNavigationBar(
                    places.items,
                    appId,
                    places.onSelect,
                    Modifier.keepsNoticesAbove(),
                    itemModifier = { Modifier.testTag(NavigationBarTags.item(it)) },
                )
            }
        },
        containerColor = PaiColors.current.bg,
        contentWindowInsets = WindowInsets(0),
    ) { bar ->
        CompositionLocalProvider(
            LocalAppHeader provides header?.copy(navigationBar = true),
            LocalNavigationBarReplaced provides replaced,
        ) {
            Box(Modifier.padding(bar).consumeWindowInsets(bar)) { content() }
        }
    }
}

/**
 * How screens follow each other: a page comes in from the side over the one it was opened from and leaves the same
 * way, under the finger when it is swiped back; the places of the navigation bar only change over.
 */
internal class ScreenMotion(
    private val first: Set<String>,
) {
    private fun NavDestination.isPlace(): Boolean =
        hasRoute(Route.Start::class) || first.any { id -> AppTile.of(id)?.let { hasRoute(it.route::class) } == true }

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.changesPlace() =
        initialState.destination.isPlace() && targetState.destination.isPlace()

    fun enter(scope: AnimatedContentTransitionScope<NavBackStackEntry>): EnterTransition =
        if (scope.changesPlace()) {
            fadeIn(
                tween(PLACE_MS),
            )
        } else {
            slideInHorizontally(tween(PAGE_MS, easing = EASING)) { it }
        }

    fun exit(scope: AnimatedContentTransitionScope<NavBackStackEntry>): ExitTransition =
        if (scope.changesPlace()) {
            // It stays under the one that comes in until that is opaque, so the bar they share does not dim.
            fadeOut(tween(1, delayMillis = PLACE_MS))
        } else {
            slideOutHorizontally(tween(PAGE_MS, easing = EASING)) { -it / BEHIND }
        }

    fun popEnter(scope: AnimatedContentTransitionScope<NavBackStackEntry>): EnterTransition =
        if (scope.changesPlace()) {
            EnterTransition.None
        } else {
            slideInHorizontally(tween(PAGE_MS, easing = EASING)) { -it / BEHIND }
        }

    fun popExit(scope: AnimatedContentTransitionScope<NavBackStackEntry>): ExitTransition =
        if (scope.changesPlace()) {
            fadeOut(tween(PLACE_MS))
        } else {
            slideOutHorizontally(tween(PAGE_MS, easing = EASING)) { it }
        }

    private companion object {
        const val PAGE_MS = 320
        const val PLACE_MS = 150

        /** The page below moves a quarter as far. */
        const val BEHIND = 4

        /** Material's emphasized deceleration: fast off the mark, soft at the end. */
        val EASING = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    }
}
