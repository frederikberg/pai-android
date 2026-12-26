package com.frederikberg.pai.start

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.frederikberg.pai.kit.live.OfflineNotice
import com.frederikberg.pai.kit.live.Reachability
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.nav.StatusLine
import com.frederikberg.pai.kit.nav.StatusPart
import com.frederikberg.pai.kit.nav.UsageLevel
import com.frederikberg.pai.nav.LocalNavigationPlaces
import com.frederikberg.pai.nav.NavigationPlaces
import com.frederikberg.pai.nav.WithNavigationBar
import com.frederikberg.pai.ui.Look
import com.frederikberg.pai.ui.kit.NavigationItem
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.ServiceNotice
import com.frederikberg.pai.ui.recordScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class StartScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val opened = mutableListOf<String>()

    private val lines =
        mapOf(
            AppRegistry.SESSIONS to StatusLine(StatusPart.Words("Gewürze für veganen Braten")),
            AppRegistry.TODOS to StatusLine(StatusPart.TodosToday(5), StatusPart.TodosLate(1)),
            AppRegistry.NOTIFICATIONS to StatusLine(StatusPart.New(2)),
            AppRegistry.ALARM to StatusLine(StatusPart.Words("Tomorrow 07:00")),
            AppRegistry.WEATHER to StatusLine(StatusPart.Degrees(4), StatusPart.Words("light rain")),
            AppRegistry.USAGE to StatusLine(StatusPart.Usage(UsageLevel.Plenty)),
            AppRegistry.REPORTS to StatusLine(StatusPart.Unread(1)),
        )

    private val apps = AppRegistry.all.map { AppOnHome(AppTile.of(it.id)!!, lines[it.id]) }

    private val home =
        StartUiState(
            first = apps.take(2),
            rest = apps.drop(2),
            now = LocalDateTime.of(2026, 12, 25, 9, 41),
            name = "Anna",
            unread = 2,
        )

    @Composable
    private fun Home(state: StartUiState) {
        val places =
            listOf(NavigationItem("home", "Home", PaiIcons.home, PaiIcons.homeFill)) +
                state.first.map {
                    NavigationItem(
                        it.tile.id,
                        it.tile.id.replaceFirstChar(Char::uppercase),
                        it.tile.icon,
                        it.tile.filledIcon,
                    )
                }
        CompositionLocalProvider(LocalNavigationPlaces provides NavigationPlaces(places) {}) {
            WithNavigationBar("home") {
                StartScreen(
                    state,
                    onOpen = { opened += it.id },
                    onSettings = { opened += "settings" },
                    onNotifications = { opened += "bell" },
                    onAsk = { dictate -> opened += if (dictate) "speak" else "type" },
                    onRefresh = {},
                )
            }
        }
    }

    @Test
    fun everyAppOfTheRegistryHasATile() {
        AppRegistry.all.forEach { assertNotNull(it.id, AppTile.of(it.id)) }
    }

    @Test
    fun homeShowsWhatGoesOnAndATileOpensItsApp() {
        compose.recordScreen("home", prepare = { onNodeWithTag(StartTags.tile(AppRegistry.TODOS)).performClick() }) {
            Home(home)
        }
        assertEquals(List(Look.entries.size) { AppRegistry.TODOS }, opened)
    }

    @Test
    fun whatKeepsThePersonFromAnAnswerStandsOverTheWayToAsk() {
        val state =
            home.copy(
                offline = OfflineNotice.make(Reachability.Offline),
                service =
                    ServiceNotice(
                        "PAI cannot answer right now. The person who looks after it has to sign it in again.",
                    ),
                now = home.now.withHour(19),
                name = null,
            )
        compose.recordScreen(
            "home-notices",
            prepare = { onNodeWithText("Good evening").assertExists() },
        ) { Home(state) }
    }

    @Test
    fun theAppsSheetOffersEveryAppOverAnyScreen() {
        compose.recordScreen("apps-sheet") {
            PaiScaffold { }
            AppsSheet(apps, unread = 2, onOpen = {}, onHome = {}, onDismiss = {})
        }
    }
}
