package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.contract.NotificationKindInfo
import com.frederikberg.pai.contract.PushDevice
import com.frederikberg.pai.contract.PushDeviceKind
import com.frederikberg.pai.contract.SettingKind
import com.frederikberg.pai.contract.SettingSchema
import com.frederikberg.pai.contract.SettingScope
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationRowsTest {
    private val phones = listOf(PushDeviceKind.Iphone, PushDeviceKind.Android)

    private fun kind(
        id: String,
        mail: Boolean = false,
        reaches: List<PushDeviceKind> = phones,
    ) = NotificationKindInfo(
        id = id,
        label = id,
        everywhereKey = "notify_$id",
        mailKey = if (mail) "mail_$id" else null,
        reaches = reaches,
    )

    private fun phone(vararg unticked: String) =
        PushDevice("d1", PushDeviceKind.Android, "Pixel", thisDevice = true, mutedChannels = unticked.toList())

    private fun state(
        kinds: List<NotificationKindInfo>,
        values: Map<String, Boolean> = emptyMap(),
    ) = SettingsState(
        kinds = kinds,
        person = JsonObject(values.mapValues { JsonPrimitive(it.value) }),
    )

    @Test
    fun aKindTheServerAddsLaterGetsItsRowsFromTheListAlone() {
        val rows = NotificationRows.of(state(listOf(kind("sessions"), kind("weather", mail = true))), phone())

        assertEquals(listOf("sessions", "weather"), rows.map { it.kind.id })
        assertEquals("mail_weather", rows[1].kind.mailKey)
        assertEquals(true, rows[1].mail)
        assertNull(rows[0].mail)
    }

    @Test
    fun theEverywhereSwitchIsTheValueThenTheSchemasDefaultThenOn() {
        val schema =
            SettingSchema(SettingScope.Person, SettingKind.Bool, default = JsonPrimitive(false), ui = false)
        val withDefault =
            SettingsState(
                kinds = listOf(kind("reports"), kind("todos"), kind("alarm")),
                schema = mapOf("notify_reports" to schema),
                person = JsonObject(mapOf("notify_alarm" to JsonPrimitive(false))),
            )

        val rows = NotificationRows.of(withDefault, phone()).associate { it.kind.id to it.everywhere }

        assertEquals(mapOf("reports" to false, "todos" to true, "alarm" to false), rows)
    }

    @Test
    fun thisPhoneIsTickedForEveryKindItHasNotUntickedAndOnlyForKindsThatReachAnAndroidPhone() {
        val rows =
            NotificationRows
                .of(
                    state(
                        listOf(
                            kind("sessions"),
                            kind("reports"),
                            kind("alarm", reaches = listOf(PushDeviceKind.Iphone)),
                        ),
                    ),
                    phone("reports"),
                ).associate { it.kind.id to it.phoneTick }

        assertEquals(mapOf("sessions" to true, "reports" to false, "alarm" to null), rows)
    }

    @Test
    fun beforeThisPhoneIsRegisteredThereAreNoTicksToShow() {
        val rows = NotificationRows.of(state(listOf(kind("sessions"))), phone = null)

        assertNull(rows.single().phoneTick)
    }

    @Test
    fun nothingReachesAnyoneOnlyWhenEveryKindIsOffEverywhere() {
        val kinds = listOf(kind("sessions"), kind("todos"))

        assertFalse(
            NotificationRows.reachesNothing(NotificationRows.of(state(kinds, mapOf("notify_sessions" to false)), null)),
        )
        assertTrue(
            NotificationRows.reachesNothing(
                NotificationRows.of(state(kinds, mapOf("notify_sessions" to false, "notify_todos" to false)), null),
            ),
        )
        assertFalse("no kinds served says nothing", NotificationRows.reachesNothing(emptyList()))
    }

    @Test
    fun aDeviceGetsOnlyTheKindsThatReachItsSortWithItsOwnTicks() {
        val rows =
            NotificationRows.of(
                state(
                    listOf(
                        kind("sessions", reaches = listOf(PushDeviceKind.Browser)),
                        kind("todos", reaches = listOf(PushDeviceKind.Browser, PushDeviceKind.Iphone)),
                        kind("alarm", reaches = phones),
                    ),
                ),
                null,
            )
        val browser = PushDevice("b1", PushDeviceKind.Browser, "Firefox", mutedChannels = listOf("todos"))

        val ticks = NotificationRows.forDevice(rows, browser)

        assertEquals(listOf("sessions", "todos"), ticks.map { it.row.kind.id })
        assertEquals(listOf(true, false), ticks.map { it.ticked })
    }
}
