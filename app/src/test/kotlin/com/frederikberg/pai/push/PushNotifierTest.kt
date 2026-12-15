package com.frederikberg.pai.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.frederikberg.pai.contract.NotificationKindInfo
import com.frederikberg.pai.kit.nav.DeepLink
import com.frederikberg.pai.kit.push.PushReceipt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PushNotifierTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val system = context.getSystemService(NotificationManager::class.java)
    private val notifier = PushNotifier(context)

    private fun kind(
        id: String,
        label: String,
    ) = NotificationKindInfo(id = id, label = label, everywhereKey = "notify_$id")

    @Test
    fun aTapOpensThePlaceThePushNamesInTheKindsOwnChannel() {
        notifier.syncChannels(listOf(kind("todos", "Todos")))
        val receipt =
            PushReceipt.of(
                """{"title":"Nudge","body":"Call the plumber","url":"/apps/todos/t/42","tag":"pai-n9","channel":"todos"}"""
                    .toByteArray(),
            ) as PushReceipt.Show

        notifier.show(receipt.notification)

        val posted = shadowOf(system).allNotifications.single()
        assertEquals(PushNotifier.channelId("todos"), posted.channelId)
        val opened = shadowOf(posted.contentIntent).savedIntent
        assertEquals(DeepLink.Todos(null, 42), DeepLink.parse(opened.dataString!!))
    }

    @Test
    fun theChannelsFollowTheKindsServedAndLeaveTheAlarmsAlone() {
        system.createNotificationChannel(NotificationChannel("alarm", "Alarms", NotificationManager.IMPORTANCE_HIGH))
        notifier.syncChannels(listOf(kind("sessions", "Sessions"), kind("alerts", "Alerts"), kind("alarm", "Alarms")))

        notifier.syncChannels(listOf(kind("sessions", "Sessions"), kind("todos", "Todos"), kind("alarm", "Alarms")))

        val ids = system.notificationChannels.map { it.id }.toSet()
        assertEquals(setOf("alarm", PushNotifier.channelId("sessions"), PushNotifier.channelId("todos")), ids)
        assertEquals("Todos", system.getNotificationChannel(PushNotifier.channelId("todos")).name)
    }

    @Test
    fun aKindArrivingBeforeTheListWasReadStillGetsAChannel() {
        notifier.show(
            (
                PushReceipt.of(
                    """{"title":"t","body":"b","url":"/apps/reports/r1","tag":"x","channel":"reports"}""".toByteArray(),
                )
                    as PushReceipt.Show
            ).notification,
        )

        assertNotNull(system.getNotificationChannel(PushNotifier.channelId("reports")))
    }
}
