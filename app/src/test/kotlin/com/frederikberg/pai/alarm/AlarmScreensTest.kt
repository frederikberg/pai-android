package com.frederikberg.pai.alarm

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.frederikberg.pai.contract.AlarmState
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.kit.alarm.AlarmUiState
import com.frederikberg.pai.kit.fixtures.PlacesFixtures
import com.frederikberg.pai.ui.recordScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class AlarmScreensTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val fixture =
        ContractJson.decodeFromString(AlarmState.serializer(), PlacesFixtures.routes.getValue("GET /api/alarm"))
    private val actions = AlarmActions({ _, _, _, _ -> true }, { _, _ -> true }, { true }, {}, {}, {}, {}, {})

    private fun record(
        name: String,
        state: AlarmUiState,
        fullScreenAllowed: Boolean = true,
        adding: Boolean = false,
    ) = compose.recordScreen(name) {
        AlarmScreen(
            state = state,
            now = Instant.parse("2026-11-20T09:30:00Z"),
            zone = ZoneOffset.UTC,
            initialTime = LocalTime.of(7, 0),
            actions = actions,
            startAdding = adding,
            fullScreenAllowed = fullScreenAllowed,
        )
    }

    @Test
    fun list() = record("alarm", AlarmUiState(alarms = fixture.alarms, loaded = true), fullScreenAllowed = false)

    @Test
    fun empty() = record("alarm-empty", AlarmUiState(loaded = true))

    @Test
    fun newAlarm() = record("alarm-new", AlarmUiState(loaded = true), adding = true)

    @Test
    fun ringing() {
        compose.recordScreen("alarm-ringing") {
            RingingScreen(
                "Kuchen aus dem Ofen holen",
                "2026-11-20T09:30:00+00:00",
                ZoneOffset.UTC,
                acting = null,
                onStop = {},
                onSnooze = {},
            )
        }
    }

    @Test
    fun whileAStopIsOnItsWayNeitherButtonCanBePressedAgain() {
        compose.recordScreen("alarm-stopping", looks = listOf(com.frederikberg.pai.ui.Look.Light), prepare = {
            onNodeWithTag(RingingTags.STOP).assertIsNotEnabled()
            onNodeWithTag(RingingTags.SNOOZE).assertIsNotEnabled()
            onNodeWithTag(RingingTags.TIME).assertDoesNotExist()
            onNodeWithTag(RingingTags.ACTING).assertTextEquals("Stopping…")
        }) {
            RingingScreen(null, null, ZoneOffset.UTC, acting = RingAct.Stop, onStop = {}, onSnooze = {})
        }
    }

    @Test
    fun ringSettings() {
        compose.recordScreen("alarm-ring-settings") { RingSettingsPage(60, 5, {}, {}, {}) }
    }
}
