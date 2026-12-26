package com.frederikberg.pai

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.frederikberg.pai.alarm.AlarmTags
import com.frederikberg.pai.kit.fixtures.Fixtures
import com.frederikberg.pai.kit.fixtures.NotificationsFixtures
import com.frederikberg.pai.kit.fixtures.SettingsFixtures
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.nav.DeepLink
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.nav.HOME_ID
import com.frederikberg.pai.nav.NavigationBarTags
import com.frederikberg.pai.notifications.NotificationsTags
import com.frederikberg.pai.playback.PlaybackTags
import com.frederikberg.pai.reports.ReportsTags
import com.frederikberg.pai.sessions.SessionsTags
import com.frederikberg.pai.settings.AccountTags
import com.frederikberg.pai.settings.AppearanceTags
import com.frederikberg.pai.settings.DevicePageTags
import com.frederikberg.pai.settings.DevicesTags
import com.frederikberg.pai.settings.NotificationTags
import com.frederikberg.pai.settings.SettingsTags
import com.frederikberg.pai.signin.SignInTags
import com.frederikberg.pai.start.AppTile
import com.frederikberg.pai.start.AppsSheetTags
import com.frederikberg.pai.start.StartTags
import com.frederikberg.pai.ui.AppHeaderTags
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The whole signed-in path on canned data: the start screen, every app, settings, sign-out back to the sign-in screen. */
@OptIn(ExperimentalRoborazziApi::class)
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

    private fun waitForGone(tag: String) =
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isEmpty()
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
            waitForText("Yours")

            compose.onNodeWithTag(SettingsTags.ACCOUNT).performClick()
            compose.onNodeWithTag(AccountTags.SIGN_OUT).performScrollTo().performClick()
            compose.onNodeWithTag(AccountTags.CONFIRM_SIGN_OUT).performClick()

            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodes(hasTestTag(SignInTags.SIGN_IN)).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    @Test
    fun theQuestionThatHoldsPaiUpIsAnsweredOverHome() {
        launchFixture().use {
            waitForStart()
            waitForTag(StartTags.WAITING)
            compose.mainClock.advanceTimeBy(1_000)
            captureScreenRoboImage("build/outputs/roborazzi/home-waiting.png")
            compose.onNodeWithTag(StartTags.WAITING).performClick()
            waitForText("Own answer")
            captureScreenRoboImage("build/outputs/roborazzi/home-waiting-answer.png")
            compose.onNodeWithTag(StartTags.tile(AppRegistry.TODOS)).assertExists()
        }
    }

    @Test
    fun settingsOpenNotificationsBuiltFromTheServedKindsAndAppearanceWithTheAppOrder() {
        launchFixture().use { scenario ->
            waitForStart()
            compose.onNodeWithTag(StartTags.SETTINGS).performClick()
            waitForText("Yours")

            compose.onNodeWithTag(SettingsTags.page(SettingsPage.Notifications)).performScrollTo().performClick()
            listOf("sessions", "todos", "reports", "alarm").forEach { waitForTag(NotificationTags.everywhere(it)) }
            compose.onNodeWithTag(NotificationTags.everywhere("reports")).assertIsOff()
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

            compose.onNodeWithTag(SettingsTags.page(SettingsPage.Appearance)).performScrollTo().performClick()
            waitForTag(AppearanceTags.app(AppRegistry.SESSIONS))
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

            compose.onNodeWithTag(SettingsTags.page(SettingsPage.Voices)).performScrollTo().performClick()
            waitForTag(PlaybackTags.VOICE_SPEED)
        }
    }

    @Test
    fun settingsOpenDevicesAndSignInsWithTheWatchKeysAndAnotherDevicesPause() {
        launchFixture().use { scenario ->
            waitForStart()
            compose.onNodeWithTag(StartTags.SETTINGS).performClick()
            waitForText("Yours")

            compose.onNodeWithTag(SettingsTags.page(SettingsPage.Devices)).performScrollTo().performClick()
            waitForTag(DevicesTags.menu(SettingsFixtures.SIGN_IN_IPHONE))
            compose.onNodeWithTag(DevicesTags.menu(SettingsFixtures.SIGN_IN_THIS_PHONE)).assertDoesNotExist()
            waitForTag(DevicesTags.watchKey(SettingsFixtures.WATCH_KEY))
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

            compose.onNodeWithTag(SettingsTags.page(SettingsPage.Notifications)).performScrollTo().performClick()
            waitForTag(NotificationTags.device(SettingsFixtures.DEVICE_IPHONE))
            compose
                .onNodeWithTag(
                    NotificationTags.device(SettingsFixtures.DEVICE_IPHONE),
                ).performScrollTo()
                .performClick()
            waitForTag(DevicePageTags.PAUSED)
            compose.onNodeWithTag(DevicePageTags.SLEEP).assertExists()
            compose.onNodeWithTag(DevicePageTags.tick("todos")).assertIsOff()
            // Back from the device returns to the Notifications page, not to the list.
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            waitForTag(NotificationTags.everywhere("sessions"))
        }
    }

    @Test
    fun whileSleepModeIsOnTheSessionsArePutAwayAndALinkToOneStaysHome() {
        val now = LocalTime.now().let { it.hour * 60 + it.minute }
        ApplicationProvider
            .getApplicationContext<PaiApp>()
            .getSharedPreferences("pai_fixture_sleep", Context.MODE_PRIVATE)
            .edit()
            .putString(
                "settings",
                """{"enabled":true,"window":{"start":${(now + 1380) % 1440},"end":${(now + 60) % 1440}}}""",
            ).commit()

        launchFixture().use {
            waitForStart()
            compose.onNodeWithTag(StartTags.SLEEP).assertExists()
            compose.onNodeWithTag(StartTags.tile(AppRegistry.SESSIONS)).assertDoesNotExist()

            ApplicationProvider
                .getApplicationContext<PaiApp>()
                .currentGraph()
                .deepLinks
                .post(DeepLink.CreateSession(null))

            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodes(hasText("sessions are resting", substring = true)).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag(StartTags.SLEEP).assertExists()
        }
    }

    @Test
    fun turningThePhoneKeepsTheAppOnScreen() {
        launchFixture().use { scenario ->
            waitForStart()
            val lifecycle = ApplicationProvider.getApplicationContext<PaiApp>().currentGraph().lifecycle
            val seen = mutableListOf<Boolean>()
            val watch = CoroutineScope(Dispatchers.Unconfined).launch { lifecycle.inFront.collect { seen += it } }

            scenario.recreate()
            waitForStart()

            watch.cancel()
            assertEquals(listOf(true), seen)
        }
    }

    @Test
    fun backFromSettingsReturnsToTheStartScreen() {
        launchFixture().use { scenario ->
            waitForStart()
            compose.onNodeWithTag(StartTags.SETTINGS).performClick()
            waitForText("Yours")

            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

            waitForStart()
        }
    }

    @Test
    fun everyTileAGuestSeesOpensItsAppAndBackReturns() {
        launchFixture().use { scenario ->
            waitForStart()
            AppRegistry.all.forEach { entry ->
                compose.onNodeWithTag(StartTags.tile(entry.id)).performScrollTo().performClick()
                waitForText(ApplicationProvider.getApplicationContext<PaiApp>().getString(AppTile.of(entry.id)!!.label))
                waitForAppOpened(entry.id)

                scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
                waitForStart()
            }
        }
    }

    /** The tags of the header buttons that are on screen, left to right. */
    private fun leftToRight(vararg tags: String): List<String> =
        tags
            .filter { compose.onAllNodes(hasTestTag(it)).fetchSemanticsNodes().isNotEmpty() }
            .sortedBy {
                compose
                    .onNodeWithTag(it)
                    .fetchSemanticsNode()
                    .boundsInRoot.left
            }

    @Test
    fun everyAppsFirstScreenWearsTheSharedHeaderInOneOrder() {
        val own =
            mapOf(
                AppRegistry.SESSIONS to listOf(SessionsTags.SEARCH, SessionsTags.FILTERS, SessionsTags.MORE),
                AppRegistry.REPORTS to listOf(ReportsTags.LIST_MENU),
            )
        val shared = listOf(AppHeaderTags.APPS, NotificationsTags.BELL)
        launchFixture().use { scenario ->
            waitForStart()
            listOf(
                // In the navigation bar, where the other apps are a tap away already.
                AppRegistry.SESSIONS to
                    listOf(SessionsTags.SEARCH, SessionsTags.FILTERS, NotificationsTags.BELL, SessionsTags.MORE),
                AppRegistry.ALARM to shared,
                AppRegistry.WEATHER to shared,
                AppRegistry.USAGE to shared,
                AppRegistry.REPORTS to shared + listOf(ReportsTags.LIST_MENU),
            ).forEach { (id, expected) ->
                compose.onNodeWithTag(StartTags.tile(id)).performScrollTo().performClick()
                waitForAppOpened(id)
                waitForTag(NotificationsTags.BELL)
                assertEquals(id, expected, leftToRight(*(shared + own[id].orEmpty()).toTypedArray()))
                compose.onRoot().captureRoboImage("build/outputs/roborazzi/header_$id.png")

                scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
                waitForStart()
            }
        }
    }

    @Test
    fun theNavigationBarIsOnHomeAndItsAppsAndAnAppKeepsItsPlace() {
        launchFixture().use { scenario ->
            waitForStart()
            val sessions = NavigationBarTags.item(AppRegistry.SESSIONS)
            compose.onNodeWithTag(sessions).performClick()
            waitForTag(SessionsTags.NEW)
            val row = SessionsTags.row(Fixtures.SESSION_HOME)
            compose.onNodeWithTag(row).performClick()
            waitForGone(sessions)

            // A conversation has no navigation bar; the Apps button in its header leads to the other apps.
            compose.onNodeWithTag(AppHeaderTags.APPS).assertIsDisplayed()
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            waitForTag(sessions)
            compose.onNodeWithTag(NavigationBarTags.item(AppRegistry.TODOS)).performClick()
            waitForGone(SessionsTags.NEW)
            compose.onNodeWithTag(sessions).performClick()
            waitForTag(SessionsTags.NEW)

            // Back from an app of the bar is Home, whatever was visited before.
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            waitForStart()
        }
    }

    @Test
    fun theAppsSheetOpensAnAppOverThePageAndBackReturnsToIt() {
        launchFixture().use { scenario ->
            waitForStart()
            compose.onNodeWithTag(StartTags.tile(AppRegistry.USAGE)).performScrollTo().performClick()
            waitForTag(AppHeaderTags.APPS)
            compose.onNodeWithTag(AppHeaderTags.APPS).performClick()
            waitForTag(AppsSheetTags.HOME)
            compose.onNodeWithTag(StartTags.tile(AppRegistry.TODOS)).performScrollTo().performClick()
            waitForTag(NavigationBarTags.item(AppRegistry.TODOS))

            // Sessions was not opened before: its place in the bar is a fresh one, not the screens left behind.
            compose.onNodeWithTag(NavigationBarTags.item(AppRegistry.SESSIONS)).performClick()
            waitForTag(SessionsTags.NEW)
            compose.onNodeWithTag(NavigationBarTags.item(HOME_ID)).performClick()
            waitForStart()

            compose.onNodeWithTag(StartTags.tile(AppRegistry.USAGE)).performScrollTo().performClick()
            waitForTag(AppHeaderTags.APPS)
            compose.onNodeWithTag(AppHeaderTags.APPS).performClick()
            waitForTag(AppsSheetTags.HOME)
            compose.onNodeWithTag(StartTags.tile(AppRegistry.ALARM)).performScrollTo().performClick()
            waitForTag(AlarmTags.ADD)
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            waitForText("Usage")
            waitForGone(AlarmTags.ADD)
        }
    }

    @Test
    fun theNotificationsAppHasTheAppsButtonAndNoBellOfItsOwn() {
        launchFixture().use {
            waitForStart()
            compose.onNodeWithTag(StartTags.tile(AppRegistry.NOTIFICATIONS)).performScrollTo().performClick()
            waitForTag(NotificationsTags.MORE)
            compose.onNodeWithTag(AppHeaderTags.APPS).assertExists()
            compose.onNodeWithTag(NotificationsTags.BELL).assertDoesNotExist()
            compose.onRoot().captureRoboImage("build/outputs/roborazzi/header_notifications.png")
        }
    }

    @Test
    fun theBellOfAnAppOpensNotificationsAndBackReturnsToTheApp() {
        launchFixture().use { scenario ->
            waitForStart()
            compose.onNodeWithTag(StartTags.tile(AppRegistry.USAGE)).performScrollTo().performClick()
            waitForTag(NotificationsTags.BELL)
            compose.onNodeWithTag(NotificationsTags.BELL).performClick()
            waitForTag(NotificationsTags.MORE)

            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            waitForTag(AppHeaderTags.APPS)
            compose.onNodeWithTag(NotificationsTags.BELL).assertExists()
        }
    }

    @Test
    fun theBellOpensTheNotificationsAppWithAGuestsKindsAndATodoRowOpensTheTodosApp() {
        launchFixture().use { scenario ->
            waitForStart()
            compose.onNodeWithTag(NotificationsTags.BELL).performClick()
            waitForTag(NotificationsTags.row(NotificationsFixtures.NOTIFICATION_TODO))

            compose.onNodeWithTag(NotificationsTags.FILTERS).performClick()
            // The chips are the guest's served kinds: no Alerts, no Reminders, and the alarm has no rows in the inbox.
            listOf("all", "sessions", "todos", "reports").forEach {
                compose.onNodeWithTag(NotificationsTags.kind(it)).assertExists()
            }
            listOf("alerts", "alarm").forEach { compose.onNodeWithTag(NotificationsTags.kind(it)).assertDoesNotExist() }
            // Choosing one closes the sheet.
            compose.onNodeWithTag(NotificationsTags.kind("all")).performClick()
            waitForGone(NotificationsTags.kind("all"))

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
