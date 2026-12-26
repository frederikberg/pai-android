package com.frederikberg.pai.settings

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.frederikberg.pai.contract.MeResponse
import com.frederikberg.pai.contract.UserRole
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.notifications.NOTIFICATION_SETTINGS_CATEGORY
import com.frederikberg.pai.ui.theme.PaiTheme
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
                    themeLabel = "Auto",
                    onPage = { calls += "page:${it.id}" },
                    onAccount = { calls += "account" },
                    onBack = { calls += "back" },
                )
            }
        }
    }

    @Test
    fun thePersonCardNamesThemTheirRoleAndTheServerAndOpensTheAccount() {
        show()

        compose.onNodeWithText("Alex Example").assertExists()
        compose.onNodeWithText("Guest · pai.example.com").assertExists()
        compose.onNodeWithTag(SettingsTags.ACCOUNT).performClick()
        assertEquals(listOf("account"), calls)
    }

    @Test
    fun theNotificationCentresLinkNamesTheNotificationsPage() {
        assertEquals(SettingsPage.Notifications, SettingsPage.of(NOTIFICATION_SETTINGS_CATEGORY))
    }

    @Test
    fun everyPageOfTheListOpensItself() {
        show()

        SettingsPage.entries.forEach { compose.onNodeWithTag(SettingsTags.page(it)).performScrollTo().performClick() }

        assertEquals(SettingsPage.entries.map { "page:${it.id}" }, calls)
    }

    @Test
    fun signingOutAsksFirstAndOnlyThenSignsOut() {
        compose.setContent {
            PaiTheme { AccountPage("https://pai.example.com", me, false, { calls += "sign-out" }, {}) }
        }

        compose.onNodeWithTag(AccountTags.SIGN_OUT).performScrollTo().performClick()
        compose.onNodeWithText("Stay").performClick()
        assertEquals(emptyList<String>(), calls)
        compose.onNodeWithTag(AccountTags.SIGN_OUT).performClick()
        compose.onNodeWithTag(AccountTags.CONFIRM_SIGN_OUT).performClick()

        assertEquals(listOf("sign-out"), calls)
    }

    @Test
    fun theAccountNamesThePersonAndNeverTheSignInNumber() {
        val numbered = me.copy(identity = "104233871199004512345")
        compose.setContent {
            PaiTheme { AccountPage("https://pai.example.com", numbered, false, {}, {}) }
        }

        compose.onAllNodesWithText("Alex Example").assertCountEquals(2)
        compose.onNodeWithText("104233871199004512345", substring = true).assertDoesNotExist()
    }
}
