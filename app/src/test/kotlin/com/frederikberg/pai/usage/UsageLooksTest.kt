package com.frederikberg.pai.usage

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.GuestCredit
import com.frederikberg.pai.contract.Usage
import com.frederikberg.pai.kit.usage.UsageState
import com.frederikberg.pai.ui.recordScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class UsageLooksTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val now = Instant.parse("2026-11-20T09:30:00Z")

    private fun record(
        name: String,
        percent: Int,
        level: String,
        credit: String,
    ) {
        val usage =
            ContractJson.decodeFromString(
                Usage.serializer(),
                """{"five_hour":{"utilization":$percent.0,"resets_at":"2026-11-20T14:00:00+00:00",
                     "pace":{"line_percent":40.0,"delta_points":15.0,"level":"$level","forecast_percent":130.0,
                       "full_at":"2026-11-20T12:40:00+00:00"}},
                   "seven_day":{"utilization":26.0,"resets_at":"2026-11-23T09:00:00+00:00",
                     "pace":{"line_percent":30.0,"delta_points":-4.0,"level":"on_pace","forecast_percent":70.0}},
                   "seven_day_models":[{"model":"Fable","utilization":12.0,"resets_at":"2026-11-23T09:00:00+00:00"}]}""",
            )
        val month = ContractJson.decodeFromString(GuestCredit.serializer(), credit)
        compose.recordScreen(name) {
            UsageScreen(UsageState(usage, isLoading = false, credit = month), {}, {}, now = now)
        }
    }

    private fun credit(
        state: String,
        percent: Int,
    ) = """{"enabled":true,"share":{"state":"$state","percent":$percent.0,"level":"over",
           "resets_at":"2026-12-01T00:00:00+00:00"}}"""

    @Test
    fun runningLow() = record("usage", 72, "over", credit("warning", 84))

    @Test
    fun usedUp() = record("usage-used-up", 100, "far_over", credit("paused", 312))

    @Test
    fun explained() = compose.recordScreen("usage-how") { HowUsageWorks {} }
}
