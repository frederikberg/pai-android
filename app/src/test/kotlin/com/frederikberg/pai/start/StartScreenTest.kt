package com.frederikberg.pai.start

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.frederikberg.pai.kit.live.OfflineNotice
import com.frederikberg.pai.kit.live.Reachability
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.ui.theme.PaiTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class StartScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val opened = mutableListOf<String>()
    private val bars = mutableListOf<String>()

    private val guestTiles = AppRegistry.all.mapNotNull { AppTile.of(it.id) }

    private fun show(state: StartUiState) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                StartScreen(
                    state,
                    onOpen = { opened += it.id },
                    onSettings = { bars += "settings" },
                    onNotifications = { bars += "notifications" },
                )
            }
        }
    }

    @Test
    fun everyAppOfTheRegistryHasATileAndATileOpensItsApp() {
        assertEquals(AppRegistry.all.size, guestTiles.size)
        show(StartUiState(guestTiles))

        compose.onNodeWithText("Open items").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/start.png")
        compose.onNodeWithTag(StartTags.tile(AppRegistry.TODOS)).performClick()
        assertEquals(listOf(AppRegistry.TODOS), opened)
    }

    @Test
    fun theBellCarriesTheUnreadCountAndOpensTheNotificationsApp() {
        show(StartUiState(guestTiles, unread = 7))

        compose.onNodeWithContentDescription("Notifications, 7 unread").performClick()
        assertEquals(listOf("notifications"), bars)
        compose.onNodeWithTag(StartTags.SETTINGS).performClick()
        assertEquals(listOf("notifications", "settings"), bars)
    }

    @Test
    fun theReportsTileCarriesTheUnreadReportsAndNoOtherTileDoes() {
        show(StartUiState(guestTiles, unreadReports = 3))

        compose.onNodeWithTag(StartTags.tile(AppRegistry.REPORTS)).assert(hasText("3"))
        compose.onNodeWithTag(StartTags.tile(AppRegistry.SESSIONS)).assert(!hasText("3"))
    }

    @Test
    fun anOfflineServerIsSaidSoInACapsule() {
        show(StartUiState(guestTiles, notice = OfflineNotice.make(Reachability.Offline)))

        compose.onNodeWithText("Offline").assertExists()
    }
}
