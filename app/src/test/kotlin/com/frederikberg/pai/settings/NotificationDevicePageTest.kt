package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.frederikberg.pai.contract.NotificationKindInfo
import com.frederikberg.pai.contract.PushDevice
import com.frederikberg.pai.contract.PushDeviceKind
import com.frederikberg.pai.contract.PushDeviceSleep
import com.frederikberg.pai.kit.settings.DeviceTick
import com.frederikberg.pai.kit.settings.NotificationRow
import com.frederikberg.pai.kit.settings.PausePreset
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h900dp-xxhdpi")
class NotificationDevicePageTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private val iphone =
        PushDevice(
            "d1",
            PushDeviceKind.Iphone,
            "Alex's iPhone",
            sleep = PushDeviceSleep("22:00", "07:00", "Europe/Berlin"),
        )

    private fun tick(
        id: String,
        ticked: Boolean,
        everywhere: Boolean = true,
    ) = DeviceTick(
        NotificationRow(
            NotificationKindInfo(
                id = id,
                label = id.replaceFirstChar { it.uppercase() },
                everywhereKey = "notify_$id",
                reaches = listOf(PushDeviceKind.Iphone),
            ),
            everywhere = everywhere,
            mail = null,
            phoneTick = null,
        ),
        ticked,
    )

    private fun show(
        device: PushDevice? = iphone,
        pausedUntil: Instant? = null,
        ticks: List<DeviceTick> =
            listOf(tick("sessions", true), tick("todos", false), tick("reports", true, everywhere = false)),
    ) {
        compose.setContent {
            PaiTheme {
                Column {
                    NotificationDevicePage(
                        device = device,
                        pausedUntil = pausedUntil,
                        ticks = ticks,
                        onPause = { calls += "pause:$it" },
                        onResume = { calls += "resume" },
                        onTick = { t, on -> calls += "tick:${t.row.kind.id}:$on" },
                    )
                }
            }
        }
    }

    @Test
    fun anUnpausedDeviceOffersTheFourPausesAndItsSleepWindowIsReadOnly() {
        show()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/device-page.png")

        compose.onNodeWithTag(DevicePageTags.RESUME).assertDoesNotExist()
        compose.onNodeWithTag(DevicePageTags.SLEEP).assertExists()
        compose.onNodeWithTag(DevicePageTags.pause(PausePreset.Hours3)).performClick()

        assertEquals(listOf("pause:Hours3"), calls)
    }

    @Test
    fun aPausedDeviceShowsUntilWhenAndResumes() {
        show(pausedUntil = Instant.parse("2026-11-20T15:30:00Z"))

        compose.onNodeWithTag(DevicePageTags.pause(PausePreset.Hour1)).assertDoesNotExist()
        compose.onNodeWithTag(DevicePageTags.PAUSED).assertExists()
        compose.onNodeWithTag(DevicePageTags.RESUME).performClick()

        assertEquals(listOf("resume"), calls)
    }

    @Test
    fun aTickOnTheDeviceReportsTheKindAndTheNewState() {
        show()

        compose.onNodeWithTag(DevicePageTags.tick("todos")).performClick()
        compose.onNodeWithTag(DevicePageTags.tick("reports")).performClick()

        compose.onNodeWithTag(DevicePageTags.tick("reports")).assertIsOff().assertIsNotEnabled()
        assertEquals(listOf("tick:todos:true"), calls)
    }

    @Test
    fun aDeviceTheServerNoLongerListsSaysSo() {
        show(device = null)

        compose.onNodeWithTag(DevicePageTags.GONE).assertExists()
        compose.onNodeWithTag(DevicePageTags.pause(PausePreset.Hour1)).assertDoesNotExist()
    }
}
