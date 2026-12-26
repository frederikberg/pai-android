package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.frederikberg.pai.contract.NotificationKindInfo
import com.frederikberg.pai.contract.PushDevice
import com.frederikberg.pai.contract.PushDeviceKind
import com.frederikberg.pai.kit.settings.NotificationRow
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
@Config(sdk = [35], qualifiers = "w390dp-h1400dp-xxhdpi")
class NotificationsPageTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun row(
        id: String,
        everywhere: Boolean = true,
        mail: Boolean? = null,
        tick: Boolean? = true,
    ) = NotificationRow(
        kind =
            NotificationKindInfo(
                id = id,
                label = id.replaceFirstChar { it.uppercase() },
                help = "Help for $id.",
                everywhereKey = "notify_$id",
                mailKey = if (mail != null) "mail_$id" else null,
                reaches = listOf(PushDeviceKind.Android),
            ),
        everywhere = everywhere,
        mail = mail,
        phoneTick = tick,
    )

    private fun show(
        rows: List<NotificationRow>,
        phoneKnown: Boolean = true,
        others: List<PushDevice> = emptyList(),
        pausedUntil: Instant? = null,
    ) {
        compose.setContent {
            PaiTheme {
                Column {
                    NotificationsPage(
                        rows = rows,
                        phoneKnown = phoneKnown,
                        onEverywhere = { r, on -> calls += "everywhere:${r.kind.id}:$on" },
                        onPhoneTick = { r, on -> calls += "phone:${r.kind.id}:$on" },
                        onMail = { r, on -> calls += "mail:${r.kind.id}:$on" },
                        otherDevices = others,
                        pausedUntil = { pausedUntil },
                        onOpenDevice = { calls += "open:${it.id}" },
                        sleepValue = "Off",
                        onOpenSleep = { calls += "sleep" },
                        thisPhone = { Text("push section") },
                    )
                }
            }
        }
    }

    private fun open(kindId: String) = compose.onNodeWithTag(NotificationTags.kind(kindId)).performClick()

    @Test
    fun everyServedKindIsOneRowThatOpensToWhereItGoes() {
        show(listOf(row("sessions", mail = true), row("reports", tick = false), row("weather", everywhere = false)))

        compose.onNodeWithTag(NotificationTags.everywhere("weather")).assertIsOff()
        compose.onNodeWithTag(NotificationTags.everywhere("sessions")).assertIsOn()
        compose.onNodeWithTag(NotificationTags.mail("sessions")).assertDoesNotExist()
        compose.onNodeWithText("Not on this phone").assertExists()
        compose.onNodeWithText("Off on all devices").assertExists()
        compose.onNodeWithText("push section").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/settings-notifications.png")

        open("sessions")
        open("reports")

        compose.onNodeWithTag(NotificationTags.phone("sessions")).assertIsOn()
        compose.onNodeWithTag(NotificationTags.mail("sessions")).assertIsOn()
        compose.onNodeWithTag(NotificationTags.phone("reports")).assertIsOff()
        compose.onNodeWithTag(NotificationTags.mail("reports")).assertDoesNotExist()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/settings-notifications-open.png")
    }

    @Test
    fun eachControlWritesItsOwnKindAndTheNewValue() {
        show(listOf(row("sessions", mail = true), row("reports", tick = false)))

        compose.onNodeWithTag(NotificationTags.everywhere("sessions")).performClick()
        open("sessions")
        open("reports")
        compose.onNodeWithTag(NotificationTags.phone("reports")).performClick()
        compose.onNodeWithTag(NotificationTags.mail("sessions")).performClick()
        compose.onNodeWithTag(NotificationTags.SLEEP).performClick()

        assertEquals(listOf("everywhere:sessions:false", "phone:reports:true", "mail:sessions:false", "sleep"), calls)
    }

    @Test
    fun aKindOffOnAllDevicesOffersNoChoiceOfWhereAndTurnsBackOnWithItsRow() {
        show(listOf(row("reports", everywhere = false, tick = true)))

        compose.onNodeWithTag(NotificationTags.kind("reports")).assertDoesNotExist()
        compose.onNodeWithTag(NotificationTags.everywhere("reports")).performClick()
        assertEquals(listOf("everywhere:reports:true"), calls)
    }

    @Test
    fun withEveryKindOffTheNothingIsPushedLineShows() {
        show(listOf(row("sessions", everywhere = false), row("todos", everywhere = false)))

        compose.onNodeWithTag(NotificationTags.NOTHING).assertExists()
    }

    @Test
    fun beforeThisPhoneIsRegisteredThereIsNoTickForItAndTheReasonIsSaid() {
        show(listOf(row("sessions", mail = true, tick = null)), phoneKnown = false)

        compose.onNodeWithTag(NotificationTags.TICKS_UNAVAILABLE).assertExists()
        open("sessions")
        compose.onNodeWithTag(NotificationTags.phone("sessions")).assertDoesNotExist()
    }

    @Test
    fun eachOtherDeviceOpensItsOwnPageAndSaysWhenItIsPaused() {
        val others =
            listOf(
                PushDevice("d1", PushDeviceKind.Iphone, "Alex's iPhone"),
                PushDevice("d2", PushDeviceKind.Browser, "Firefox"),
            )
        show(listOf(row("sessions")), others = others, pausedUntil = Instant.parse("2026-11-20T15:30:00Z"))

        compose.onNodeWithTag(NotificationTags.device("d2")).performClick()

        assertEquals(listOf("open:d2"), calls)
        compose.onAllNodesWithText("Paused until", substring = true).assertCountEquals(others.size)
    }

    @Test
    fun withNoOtherDeviceThereIsNoSectionForThem() {
        show(listOf(row("sessions")))

        compose.onNodeWithText("Your other devices").assertDoesNotExist()
    }
}
