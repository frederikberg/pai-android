package com.frederikberg.pai.kit.push

import com.frederikberg.pai.kit.nav.DeepLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PushReceiptTest {
    private fun of(json: String) = PushReceipt.of(json.toByteArray())

    @Test
    fun aMessageOpensWhereItsUrlPoints() {
        val receipt =
            of(
                """{"title":"Build · done","body":"all green","url":"/session/s1?n=n1","tag":"pai-n1",
                    "channel":"sessions","notification_id":"n1","session_id":"s1","unread":2}""",
            ) as PushReceipt.Show

        assertEquals(DeepLink.Notification("n1", "s1"), DeepLink.parse(receipt.notification.link))
        assertEquals("sessions", receipt.notification.kind)
        assertEquals("pai-n1", receipt.notification.tag)
        // What the tray's Reply and Mark read act on.
        assertEquals("n1", receipt.notification.notificationId)
        assertEquals("s1", receipt.notification.sessionId)
    }

    @Test
    fun aKindTheAppHasNeverHeardOfIsStillShownUnderItsOwnName() {
        val receipt =
            of("""{"title":"Storm","body":"b","url":"/apps/weather","tag":"pai-w1","channel":"weather_warnings"}""")
                as PushReceipt.Show

        assertEquals("weather_warnings", receipt.notification.kind)
    }

    @Test
    fun aLinkTheAppCannotPlaceOpensTheNotificationsInstead() {
        val receipt = of("""{"title":"t","body":"b","url":"/apps/somewhere-new","tag":"x","channel":"sessions"}""")

        assertEquals(PushReceipt.NOTIFICATIONS_LINK, (receipt as PushReceipt.Show).notification.link)
    }

    @Test
    fun anAlarmPushRingsInsteadOfPostingANotification() {
        val receipt =
            of(
                """{"title":"⏰ Wake up","body":"Ringing","url":"/apps/alarm","tag":"pai-alarm-a1","channel":"alarm",
                    "alarm_id":"a1"}""",
            )

        assertEquals(PushReceipt.Ring("a1", "Wake up"), receipt)
    }

    @Test
    fun anAlarmThatStoppedTakesItsRingBack() {
        assertEquals(PushReceipt.StopRing("a1"), of("""{"kind":"alarm_stopped","alarm_id":"a1"}"""))
    }

    @Test
    fun aSignalThisVersionDoesNotKnowShowsNothing() {
        assertEquals(PushReceipt.Ignore, of("""{"kind":"something_new"}"""))
    }

    @Test
    fun contentThatCannotBeReadStillSaysSomethingArrived() {
        listOf(PushReceipt.of(null), of("not json"), of("""["a"]""")).forEach { receipt ->
            assertTrue(receipt.toString(), receipt is PushReceipt.Show)
            assertEquals(PushReceipt.NOTIFICATIONS_LINK, (receipt as PushReceipt.Show).notification.link)
        }
    }
}
