package com.frederikberg.pai

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.frederikberg.pai.kit.fixtures.NotificationsFixtures
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.notifications.NotificationsTags
import com.frederikberg.pai.settings.AppearanceTags
import com.frederikberg.pai.settings.NotificationTags
import com.frederikberg.pai.settings.SettingsTags
import com.frederikberg.pai.signin.SignInTags
import com.frederikberg.pai.start.AppTile
import com.frederikberg.pai.start.StartTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The whole signed-in path on canned data: the start screen, every app, settings, sign-out back to the sign-in screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class MainActivityFlowTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private fun launchFixture(link: String? = null): ActivityScenario<MainActivity> {
        val intent =
            Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
                .putExtra(FixtureMode.EXTRA, true)
                .apply { link?.let { data = Uri.parse(it) } }
        return ActivityScenario.launch(intent)
    }

    private fun waitForTag(tag: String) =
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
        }

    /** The tile's app has taken the screen: the start screen is gone from under it. */
    private fun waitForAppOpened(id: String) =
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasTestTag(StartTags.tile(id))).fetchSemanticsNodes().isEmpty()
        }

    /** The guest's tiles appear once `GET /api/me` has answered. */
    private fun waitForStart() = waitForTag(StartTags.tile(AppRegistry.TODOS))

    private fun waitForText(text: String) =
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
        }

    @Test
    fun fixtureModeOpensOnTheStartScreenAndWalksToSettingsAndBackToSignIn() {
        launchFixture().use {
            waitForStart()
            check(ApplicationProvider.getApplicationContext<PaiApp>().currentGraph().fixtureMode)

            compose.onNodeWithTag(StartTags.SETTINGS).performClick()
            waitForText("Connection")

            compose.onNodeWithTag(SettingsTags.SIGN_OUT).performClick()
            compose.onNodeWithTag(SettingsTags.CONFIRM_SIGN_OUT).performClick()

            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodes(hasTestTag(SignInTags.SIGN_IN)).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    @Test
    fun settingsOpenNotificationsBuiltFromTheServedKindsAndAppearanceWithTheAppOrder() {
        launchFixture().use { scenario ->
            waitForStart()
            compose.onNodeWithTag(StartTags.SETTINGS).performClick()
            waitForText("Connection")

            compose.onNodeWithTag(SettingsTags.page(SettingsPage.Notifications)).performClick()
            listOf("sessions", "todos", "reports", "alarm").forEach { waitForTag(NotificationTags.everywhere(it)) }
            compose.onNodeWithTag(NotificationTags.everywhere("reports")).assertIsOff()
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

            compose.onNodeWithTag(SettingsTags.page(SettingsPage.Appearance)).performClick()
            waitForTag(AppearanceTags.moveDown(AppRegistry.SESSIONS))
        }
    }

    @Test
    fun backFromSettingsReturnsToTheStartScreen() {
        launchFixture().use { scenario ->
            waitForStart()
            compose.onNodeWithTag(StartTags.SETTINGS).performClick()
            waitForText("Connection")

            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

            waitForStart()
        }
    }

    @Test
    fun everyTileAGuestSeesOpensItsAppAndBackReturns() {
        launchFixture().use { scenario ->
            waitForStart()
            AppRegistry.all.forEach { entry ->
                compose.onNodeWithTag(StartTags.tile(entry.id)).performClick()
                waitForText(ApplicationProvider.getApplicationContext<PaiApp>().getString(AppTile.of(entry.id)!!.label))
                waitForAppOpened(entry.id)

                scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
                waitForStart()
            }
        }
    }

    @Test
    fun theBellOpensTheNotificationsAppWithAGuestsKindsAndATodoRowOpensTheTodosApp() {
        launchFixture().use { scenario ->
            waitForStart()
            compose.onNodeWithTag(NotificationsTags.BELL).performClick()
            waitForTag(NotificationsTags.row(NotificationsFixtures.NOTIFICATION_TODO))

            // The chips are the guest's served kinds: no Alerts, no Reminders, and the alarm has no rows in the inbox.
            listOf("all", "sessions", "todos", "reports").forEach {
                compose.onNodeWithTag(NotificationsTags.kind(it)).assertExists()
            }
            listOf("alerts", "alarm").forEach { compose.onNodeWithTag(NotificationsTags.kind(it)).assertDoesNotExist() }

            compose.onNodeWithTag(NotificationsTags.row(NotificationsFixtures.NOTIFICATION_TODO)).performClick()
            waitForAppOpened(AppRegistry.NOTIFICATIONS)
            waitForText("Todos")

            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            waitForTag(NotificationsTags.row(NotificationsFixtures.NOTIFICATION_TODO))
        }
    }

    @Test
    fun aLinkTheAppIsOpenedWithShowsItsPlaceWithItsAppUnderneath() {
        launchFixture("pai://reports/r1").use { scenario ->
            waitForText("Report")

            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            waitForText("Reports")
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            waitForStart()
        }
    }
}
