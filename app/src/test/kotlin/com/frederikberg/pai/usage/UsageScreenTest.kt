package com.frederikberg.pai.usage

import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.Usage
import com.frederikberg.pai.kit.usage.UsageState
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
@Config(sdk = [35], qualifiers = "w390dp-h1000dp-xxhdpi")
class UsageScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private val owner =
        """{"five_hour":{"utilization":55.0,"resets_at":"2026-11-20T18:20:00+00:00",
             "pace":{"line_percent":40.0,"delta_points":15.0,"level":"over"}},
           "seven_day":{"utilization":26.0,"resets_at":"2026-11-25T09:00:00+00:00",
             "pace":{"line_percent":30.0,"delta_points":-4.0,"level":"on_pace"}},
           "seven_day_models":[{"model":"Fable","utilization":12.0,"resets_at":"2026-11-25T09:00:00+00:00"}]}"""

    private val guest =
        """{"five_hour":{"utilization":10.0},
           "guest":{"share":{"percent":38.0,"used_percent":19.0,"limit_percent":50.0,"forecast_percent":62.0,
             "level":"slightly_over","resets_at":"2026-11-25T09:00:00+00:00"},"plan_alert":["five_hour"]}}"""

    private fun usage(json: String) = ContractJson.decodeFromString(Usage.serializer(), json)

    private fun show(state: UsageState) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                UsageScreen(state, onRetry = { calls += "retry" }, onBack = {
                    calls +=
                        "back"
                })
            }
        }
    }

    @Test
    fun anOwnerSeesEveryReportedWindowWithItsPaceInWords() {
        show(UsageState(usage(owner), isLoading = false))

        compose.onNodeWithText("55%").assertExists()
        compose.onNodeWithText("15 points over a steady pace of 40%").assertExists()
        compose.onNodeWithText("4 points under a steady pace of 30%").assertExists()
        compose.onNodeWithText("7-day Fable").assertExists()
        compose.onNodeWithText("No pace available for this window.").assertExists()
        compose.onNodeWithTag(UsageTags.GUEST_SHARE).assertDoesNotExist()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/usage-owner.png")
    }

    @Test
    fun aGuestSeesTheirShareFirstAndTheWarningWhenThePlanIsNearlyFull() {
        show(UsageState(usage(guest), isLoading = false))

        compose.onNodeWithTag(UsageTags.GUEST_SHARE).assertExists()
        compose.onNodeWithText("38%").assertExists()
        compose.onNodeWithTag(UsageTags.PLAN_ALERT).assertExists()
        compose.onNodeWithText("The plan underneath").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/usage-guest.png")
    }

    @Test
    fun withNoReportTheScreenSaysSoInsteadOfDrawingEmptyBars() {
        show(UsageState(usage("{}"), isLoading = false))

        compose.onNodeWithTag(UsageTags.UNKNOWN).assertExists()
    }

    @Test
    fun aFailedFirstReadOffersARetry() {
        show(UsageState(usage = null, isLoading = false, error = "No connection"))

        compose.onNodeWithText("No connection").assertExists()
        compose.onNodeWithTag(UsageTags.RETRY).performClick()
        assertEquals(listOf("retry"), calls)
    }

    @Test
    fun theBadgeNamesBothPlanWindows() {
        compose.setContent { PaiTheme(dynamicColor = false) { UsageBadgeContent(usage(owner)) } }

        compose
            .onNodeWithTag(UsageBadgeTags.BADGE)
            .assertContentDescriptionEquals("55% of the 5-hour window, 26% of the 7-day window")
    }

    @Test
    fun aGuestsBadgeNamesTheirShareAndTheWarning() {
        compose.setContent { PaiTheme(dynamicColor = false) { UsageBadgeContent(usage(guest)) } }

        compose
            .onNodeWithTag(UsageBadgeTags.BADGE)
            .assertContentDescriptionEquals(
                "Guests have used 38% of their shared part of the week. The plan itself is nearly full",
            )
    }

    @Test
    fun noReportMeansNoBadge() {
        compose.setContent { PaiTheme(dynamicColor = false) { UsageBadgeContent(usage("{}")) } }

        compose.onNodeWithTag(UsageBadgeTags.BADGE).assertDoesNotExist()
    }
}
