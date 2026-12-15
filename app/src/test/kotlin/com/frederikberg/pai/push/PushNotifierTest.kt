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

    private fun show(json: String) =
        notifier.show(
            (PushReceipt.of(json.toByteArray()) as PushReceipt.Show).notification,
        )

    private val sessionPush =
        """{"title":"Build","body":"Shall I deploy?","url":"/session/s1?n=n1","tag":"pai-n1","channel":"sessions",
            "notification_id":"n1","session_id":"s1"}"""
    private val todoPush =
        """{"title":"Nudge","body":"Call","url":"/apps/todos/t/42","tag":"pai-n2","channel":"todos","notification_id":"n2"}"""

    @Test
    fun aSessionNotificationOffersReplyAndMarkReadAndOtherRowsOnlyMarkRead() {
        show(sessionPush)
        show(todoPush)

        val byTag = system.activeNotifications.associate { it.tag to it.notification }
        val session = byTag.getValue("pai-n1").actions.orEmpty()
        assertEquals(listOf("Reply", "Mark read"), session.map { it.title.toString() })
        assertNotNull("the reply takes typed text", session.first().remoteInputs.single())
        assertEquals(
            listOf("Mark read"),
            byTag
                .getValue("pai-n2")
                .actions
                .orEmpty()
                .map { it.title.toString() },
        )
    }

    @Test
    fun theTrayNamesItsRowsAndTakesBackOnlyTheOneAskedFor() {
        show(sessionPush)
        show(todoPush)

        assertEquals(setOf("n1", "n2"), notifier.shownNotificationIds().toSet())
        notifier.cancelNotification("n1")
        assertEquals(listOf("n2"), notifier.shownNotificationIds())
    }

    @Test
    fun aReplyThatDidNotGoOutStaysInTheNotificationWithItsTextAndItsActions() {
        show(sessionPush)

        notifier.showReplyNotSent("pai-n1", "yes, deploy", "No connection.")

        val shown = system.activeNotifications.single().notification
        val text = shown.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString()
        assertEquals(true, "yes, deploy" in text && "No connection." in text)
        assertEquals(2, shown.actions.size)
    }
}
