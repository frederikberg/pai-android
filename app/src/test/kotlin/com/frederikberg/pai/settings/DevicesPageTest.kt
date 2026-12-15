package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.frederikberg.pai.contract.SignIn
import com.frederikberg.pai.contract.SignInKind
import com.frederikberg.pai.contract.WatchKey
import com.frederikberg.pai.contract.WatchKeyCreated
import com.frederikberg.pai.kit.settings.SignInsState
import com.frederikberg.pai.kit.settings.WatchKeysState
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
@Config(sdk = [35], qualifiers = "w390dp-h1100dp-xxhdpi")
class DevicesPageTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun signIn(
        id: String,
        kind: String = "app",
        name: String? = id,
        active: Boolean = true,
        current: Boolean = false,
    ) = SignIn(
        id = id,
        kind = SignInKind(kind),
        name = name,
        firstSeenAt = "2026-11-01T09:00:00+00:00",
        lastSeenAt = "2026-11-02T09:00:00+00:00",
        revokedAt = if (active) null else "2026-11-03T09:00:00+00:00",
        active = active,
        current = current,
    )

    private val key = WatchKey("k1", "fenix 8", "pw_a1", "2026-11-02T10:00:00+00:00")

    private fun show(
        signIns: SignInsState =
            SignInsState(
                rows =
                    listOf(
                        signIn("pixel", current = true),
                        signIn("iphone"),
                        signIn("browsers", kind = "browser", name = null),
                        signIn("old", active = false),
                    ),
            ),
        keys: WatchKeysState? = WatchKeysState(keys = listOf(key)),
    ) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                Column {
                    DevicesPage(
                        signIns = signIns,
                        keys = keys,
                        onSignOut = { calls += "out:${it.id}" },
                        onSignOutEverywhere = { calls += "everywhere" },
                        onCreateKey = { calls += "create:$it" },
                        onRevokeKey = { calls += "revoke:${it.id}" },
                        onCopyKey = { calls += "copy:$it" },
                        onKeySeen = { calls += "seen" },
                    )
                }
            }
        }
    }

    @Test
    fun onlyAnotherActiveDeviceCanBeSignedOutAndAskingComesFirst() {
        show()

        compose.onNodeWithTag(DevicesTags.signOut("pixel")).assertDoesNotExist()
        compose.onNodeWithTag(DevicesTags.signOut("old")).assertDoesNotExist()
        compose.onNodeWithTag(DevicesTags.signOut("browsers")).assertExists()
        compose.onNodeWithTag(DevicesTags.signOut("iphone")).performClick()
        assertEquals(emptyList<String>(), calls)

        compose.onNodeWithTag(DevicesTags.SIGN_OUT_CONFIRM).performClick()
        assertEquals(listOf("out:iphone"), calls)
    }

    @Test
    fun signingOutEverywhereSaysThisPhoneGoesToo() {
        show()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/devices-page.png")

        compose.onNodeWithTag(DevicesTags.EVERYWHERE).performClick()
        compose.onNode(hasText("this phone included", substring = true)).assertExists()
        compose.onNodeWithTag(DevicesTags.EVERYWHERE_CONFIRM).performClick()

        assertEquals(listOf("everywhere"), calls)
    }

    @Test
    fun withNothingActiveThereIsNothingToSignOutOf() {
        show(signIns = SignInsState(rows = listOf(signIn("old", active = false))))

        compose.onNodeWithTag(DevicesTags.EVERYWHERE).assertDoesNotExist()
    }

    @Test
    fun aBusyListOffersNoSecondSignOut() {
        show(signIns = SignInsState(rows = listOf(signIn("iphone")), busy = true))

        compose.onNodeWithTag(DevicesTags.signOut("iphone")).assertIsNotEnabled()
        compose.onNodeWithTag(DevicesTags.EVERYWHERE).assertIsNotEnabled()
    }

    @Test
    fun aNamedKeyIsCreatedOnlyWithAName() {
        show()

        compose.onNodeWithTag(DevicesTags.NEW_KEY).performClick()
        compose.onNodeWithTag(DevicesTags.NEW_KEY_CREATE).assertIsNotEnabled()
        compose.onNodeWithTag(DevicesTags.NEW_KEY_NAME).performTextInput("edge 1040")
        compose.onNodeWithTag(DevicesTags.NEW_KEY_CREATE).assertIsEnabled().performClick()

        assertEquals(listOf("create:edge 1040"), calls)
    }

    @Test
    fun revokingAKeyAsksFirst() {
        show()

        compose.onNodeWithTag(DevicesTags.revokeKey("k1")).performClick()
        assertEquals(emptyList<String>(), calls)
        compose.onNodeWithTag(DevicesTags.REVOKE_KEY_CONFIRM).performClick()

        assertEquals(listOf("revoke:k1"), calls)
    }

    @Test
    fun aNewKeyIsShownOnceWithNothingToDismissItButDone() {
        show(keys = WatchKeysState(keys = listOf(key), justCreated = WatchKeyCreated("k2", "edge", "pw_plain-secret")))
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/devices-new-key.png")

        compose.onNodeWithTag(DevicesTags.KEY_PLAIN).assertExists()
        compose.onNodeWithTag(DevicesTags.KEY_COPY).performClick()
        compose.onNodeWithTag(DevicesTags.KEY_DONE).performClick()

        assertEquals(listOf("copy:pw_plain-secret", "seen"), calls)
    }

    @Test
    fun aPersonWithoutTheAlarmAppHasNoWatchKeys() {
        show(keys = null)

        compose.onNodeWithTag(DevicesTags.NEW_KEY).assertDoesNotExist()
    }
}
