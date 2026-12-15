package com.frederikberg.pai.push

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.frederikberg.pai.kit.push.PushBackend
import com.frederikberg.pai.kit.push.PushStatus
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
class PushSectionTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private val callbacks =
        PushSectionCallbacks(
            onEnable = { calls += "enable" },
            onDisable = { calls += "disable" },
            onAllowSystem = { calls += "allow" },
            onSendTest = { calls += "test" },
            onGetDistributor = { calls += "get" },
            onChooseDistributor = { calls += "choose" },
        )

    private fun show(
        backend: PushBackend,
        status: PushStatus,
        systemAllowed: Boolean = true,
    ) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                PushSection(backend, status, notice = null, systemAllowed = systemAllowed, callbacks = callbacks)
            }
        }
    }

    @Test
    fun withoutGoogleOrAHelperAppTheOnlyWayOnIsToGetOne() {
        show(PushBackend.UnifiedPush, PushStatus.NoDistributor)

        compose.onRoot().captureRoboImage("build/outputs/roborazzi/push_section_no_helper.png")
        compose.onNodeWithTag(PushTags.ENABLE).assertIsNotEnabled()
        compose.onNodeWithTag(PushTags.GET_DISTRIBUTOR).performClick()
        assertEquals(listOf("get"), calls)
    }

    @Test
    fun anOffPhoneIsTurnedOnWithOneTap() {
        show(PushBackend.Fcm, PushStatus.Off)

        compose.onNodeWithTag(PushTags.ENABLE).performClick()
        assertEquals(listOf("enable"), calls)
    }

    @Test
    fun aRegisteredPhoneCanBeTestedAndTurnedOff() {
        show(PushBackend.Fcm, PushStatus.Registered("s1"))

        compose.onRoot().captureRoboImage("build/outputs/roborazzi/push_section_on.png")
        compose.onNodeWithTag(PushTags.TEST).performClick()
        compose.onNodeWithTag(PushTags.DISABLE).performClick()
        assertEquals(listOf("test", "disable"), calls)
    }

    @Test
    fun aRegistrationAndroidStopsShowingAsksForThePermission() {
        show(PushBackend.Fcm, PushStatus.Registered("s1"), systemAllowed = false)

        compose.onRoot().captureRoboImage("build/outputs/roborazzi/push_section_blocked.png")
        compose.onNodeWithTag(PushTags.ALLOW).assertIsDisplayed().performClick()
        assertEquals(listOf("allow"), calls)
    }
}
