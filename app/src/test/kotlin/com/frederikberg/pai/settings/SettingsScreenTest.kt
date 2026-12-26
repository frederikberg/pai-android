package com.frederikberg.pai.settings

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.frederikberg.pai.contract.MeResponse
import com.frederikberg.pai.contract.UserRole
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.notifications.NOTIFICATION_SETTINGS_CATEGORY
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
class SettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()
    private val me =
        MeResponse(identity = "alex@example.com", role = UserRole.Guest, displayName = "Alex Example")

    private fun show(
        me: MeResponse? = this.me,
        isOwner: Boolean = false,
    ) {
        compose.setContent {
            PaiTheme {
                SettingsScreen(
                    pages = SettingsPage.entries,
                    serverUrl = "https://pai.example.com",
                    me = me,
                    isOwner = isOwner,
                    versionName = "0.1.0",
                    onPage = { calls += "page:${it.id}" },
                    onSignOut = { calls += "sign-out" },
                    onBack = { calls += "back" },
                )
            }
        }
    }

    @Test
    fun theConnectionSectionNamesTheServerThePersonAndTheirRole() {
        show()

        compose.onNodeWithText("https://pai.example.com").assertExists()
        compose.onNodeWithText("Alex Example").assertExists()
        compose.onNodeWithText("Guest").assertExists()
        compose.onNodeWithText("0.1.0").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/settings.png")
    }

    @Test
    fun beforeTheServerHasSaidWhoTheyAreOnlyTheServerShows() {
        show(me = null)

        compose.onNodeWithText("Signed in as").assertDoesNotExist()
        compose.onNodeWithText("https://pai.example.com").assertExists()
    }

    @Test
    fun theOwnerIsLabelledAsOne() {
        show(me.copy(role = UserRole.Owner), isOwner = true)

        compose.onNodeWithText("Owner").assertExists()
    }

    @Test
    fun theNotificationCentresLinkNamesTheNotificationsPage() {
        assertEquals(SettingsPage.Notifications, SettingsPage.of(NOTIFICATION_SETTINGS_CATEGORY))
    }

    @Test
    fun everyPageOfTheListOpensItself() {
        show()

        SettingsPage.entries.forEach { compose.onNodeWithTag(SettingsTags.page(it)).performClick() }

        assertEquals(SettingsPage.entries.map { "page:${it.id}" }, calls)
    }

    @Test
    fun signingOutAsksFirstAndOnlyThenSignsOut() {
        show()

        compose.onNodeWithTag(SettingsTags.SIGN_OUT).performScrollTo().performClick()
        assertEquals(emptyList<String>(), calls)
        compose.onNodeWithText("Sign out?").assertExists()
        compose.onNodeWithTag(SettingsTags.CONFIRM_SIGN_OUT).performClick()

        assertEquals(listOf("sign-out"), calls)
    }

    @Test
    fun cancellingTheConfirmationKeepsThePersonSignedIn() {
        show()

        compose.onNodeWithTag(SettingsTags.SIGN_OUT).performScrollTo().performClick()
        compose.onNodeWithText("Cancel").performClick()

        assertEquals(emptyList<String>(), calls)
        compose.onNodeWithText("Sign out?").assertDoesNotExist()
    }
}
