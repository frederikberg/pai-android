package com.frederikberg.pai.weather

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.LocationSource
import com.frederikberg.pai.contract.StoredLocation
import com.frederikberg.pai.contract.WeatherAnswer
import com.frederikberg.pai.kit.fixtures.PlacesFixtures
import com.frederikberg.pai.kit.weather.LocationDevice
import com.frederikberg.pai.kit.weather.LocationDeviceState
import com.frederikberg.pai.kit.weather.WeatherUiState
import com.frederikberg.pai.ui.theme.PaiTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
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
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class WeatherScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()
    private val now = Instant.parse("2026-12-11T08:00:00Z")
    private val answer =
        ContractJson.decodeFromString(
            WeatherAnswer.serializer(),
            PlacesFixtures.routes.getValue("GET /api/weather"),
        )

    @Test
    fun theWeatherShowsBothRainRowsAndTheFooterNamingThePlace() {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                WeatherScreen(
                    WeatherUiState(weather = answer, loading = false, arrivedAt = now),
                    now,
                    ZoneOffset.UTC,
                    onShare = {},
                    onRetry = {},
                    onBack = {},
                )
            }
        }

        compose.onNodeWithTag(WeatherTags.NOW).assertExists()
        compose.onNodeWithTag(WeatherTags.LATER).assertExists()
        compose.onNodeWithTag(WeatherTags.FOOTER).assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/weather.png")
    }

    @Test
    fun aFailedFirstReadOffersToTryAgain() {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                WeatherScreen(WeatherUiState(loading = false), now, ZoneOffset.UTC, onShare = {}, onRetry = {
                    calls +=
                        "retry"
                }, onBack = {})
            }
        }

        compose.onNodeWithTag(WeatherTags.RETRY).performClick()
        assertEquals(listOf("retry"), calls)
    }

    private val devices =
        listOf(
            LocationDevice("a1", "Pixel", "2026-12-11T07:55:00+00:00", thisPhone = true),
            LocationDevice("a2", "Tablet", "2026-12-09T07:55:00+00:00", thisPhone = false),
        )

    private fun showLocation(
        state: LocationDeviceState,
        permitted: Boolean = true,
    ) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                LocationSettingsScreen(
                    state = state,
                    now = now,
                    zone = ZoneOffset.UTC,
                    permitted = permitted,
                    onPick = { calls += "pick:${it?.id}" },
                    onAllow = { calls += "allow" },
                    onBack = {},
                )
            }
        }
    }

    @Test
    fun theLocationPageListsTheDevicesAndPicksOneOrNone() {
        val stored =
            StoredLocation(50.7, 6.1, "Example City", "2026-12-11T07:50:00+00:00", 1500.0, LocationSource("web"))
        showLocation(LocationDeviceState(devices = devices, pickedId = "a1", stored = stored, loaded = true))

        compose.onNodeWithTag(LocationTags.device("a2")).performScrollTo().performClick()
        compose.onNodeWithTag(LocationTags.NONE).performClick()
        assertEquals(listOf("pick:a2", "pick:null"), calls)
        compose.onNodeWithTag(LocationTags.STORED).assertExists()
        compose.onNodeWithTag(LocationTags.ALLOW).assertDoesNotExist()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/location-settings.png")
    }

    @Test
    fun thisPhonePickedWithoutPermissionAsksForIt() {
        showLocation(LocationDeviceState(devices = devices, pickedId = "a1", loaded = true), permitted = false)

        compose.onNodeWithTag(LocationTags.ALLOW).performClick()
        assertEquals(listOf("allow"), calls)
    }

    @Test
    fun anotherPhonePickedNeedsNoPermissionHere() {
        showLocation(LocationDeviceState(devices = devices, pickedId = "a2", loaded = true), permitted = false)

        compose.onNodeWithTag(LocationTags.ALLOW).assertDoesNotExist()
    }
}
