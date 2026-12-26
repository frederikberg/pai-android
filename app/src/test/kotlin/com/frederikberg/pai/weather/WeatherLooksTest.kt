package com.frederikberg.pai.weather

import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.WeatherAnswer
import com.frederikberg.pai.kit.fixtures.PlacesFixtures
import com.frederikberg.pai.kit.weather.WeatherUiState
import com.frederikberg.pai.ui.recordScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WeatherLooksTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val answer =
        ContractJson.decodeFromString(WeatherAnswer.serializer(), PlacesFixtures.routes.getValue("GET /api/weather"))
    private val now = Instant.parse("2026-11-20T09:30:00Z")

    @Test
    fun weather() {
        record("weather-looks") {}
    }

    @Test
    fun theDaysAndTheFooter() {
        record("weather-days") { onNodeWithTag(WeatherTags.FOOTER).performScrollTo() }
    }

    private fun record(
        name: String,
        prepare: ComposeTestRule.() -> Unit,
    ) {
        compose.recordScreen(name, prepare = prepare) {
            WeatherScreen(
                WeatherUiState(weather = answer, loading = false, arrivedAt = now),
                now,
                ZoneOffset.UTC,
                {},
                {},
                {},
            )
        }
    }
}
