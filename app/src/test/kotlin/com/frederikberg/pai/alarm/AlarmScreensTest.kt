package com.frederikberg.pai.alarm

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.frederikberg.pai.contract.AlarmState
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.kit.alarm.AlarmUiState
import com.frederikberg.pai.kit.fixtures.PlacesFixtures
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
import java.time.LocalTime
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class AlarmScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()
    private val fixture =
        ContractJson.decodeFromString(
            AlarmState.serializer(),
            PlacesFixtures.routes.getValue("GET /api/alarm"),
        )
    private val ring = fixture.ringing

    private fun show(
        state: AlarmUiState,
        fullScreenAllowed: Boolean = true,
    ) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                AlarmScreen(
                    state = state,
                    now = Instant.parse("2026-12-11T08:00:00Z"),
                    zone = ZoneOffset.UTC,
                    initialTime = LocalTime.of(9, 0),
                    onSaveAt = { _, _, _ -> true },
                    onSaveIn = { _, _, _, _ -> true },
                    onDelete = {},
                    onStop = { calls += "stop" },
                    onBack = {},
                    fullScreenAllowed = fullScreenAllowed,
                    onAllowFullScreen = { calls += "allow" },
                )
            }
        }
    }

    @Test
    fun theListShowsTheArmedAlarmsAndAPromptToAllowFullScreenRingsOnlyWhenNotAllowed() {
        show(AlarmUiState(alarms = fixture.alarms, loaded = true), fullScreenAllowed = false)

        compose.onNodeWithTag(AlarmTags.row(fixture.alarms[0].id)).assertExists()
        compose.onNodeWithTag(AlarmTags.FULLSCREEN_ALLOW).performClick()
        assertEquals(listOf("allow"), calls)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/alarm-list-fullscreen-prompt.png")
    }

    @Test
    fun noPromptWhenFullScreenRingsAreAllowed() {
        show(AlarmUiState(alarms = fixture.alarms, loaded = true))

        compose.onNodeWithTag(AlarmTags.FULLSCREEN).assertDoesNotExist()
    }

    @Test
    fun aRingTheScreenCouldNotStopOffersAStopButton() {
        val ringing =
            com.frederikberg.pai.contract.RingingAlarm(
                id = "r1",
                name = "Wake up",
                fireAt = "2026-12-11T07:59:00+00:00",
                startedAt = "2026-12-11T07:59:00+00:00",
                endsAt = "2026-12-11T08:00:00+00:00",
            )
        show(AlarmUiState(ringing = listOf(ringing), loaded = true))

        compose.onNodeWithTag(AlarmTags.STOP).performClick()
        assertEquals(listOf("stop"), calls)
    }

    @Test
    fun theRingingScreenShowsTheAlarmAndStopsIt() {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                RingingScreen("Wake up", "2026-12-12T06:30:00+00:00", ZoneOffset.UTC, stopping = false, onStop = {
                    calls +=
                        "stop"
                })
            }
        }

        compose.onNodeWithTag(RingingTags.NAME).assertExists()
        compose.onNodeWithTag(RingingTags.TIME).assertExists()
        compose.onNodeWithTag(RingingTags.STOP).performClick()
        assertEquals(listOf("stop"), calls)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/alarm-ringing.png")
    }

    @Test
    fun whileAStopIsOnItsWayTheButtonCannotBePressedAgain() {
        compose.setContent {
            PaiTheme(dynamicColor = false) { RingingScreen(null, null, ZoneOffset.UTC, stopping = true, onStop = {}) }
        }

        compose.onNodeWithTag(RingingTags.STOP).assertIsNotEnabled()
        compose.onNodeWithTag(RingingTags.TIME).assertDoesNotExist()
    }
}
