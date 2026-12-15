package com.frederikberg.pai.kit.notifications

import com.frederikberg.pai.kit.api.ReadTarget
import com.frederikberg.pai.kit.api.RecordingApi
import com.frederikberg.pai.kit.api.ScheduledChoice
import com.frederikberg.pai.kit.api.listNotifications
import com.frederikberg.pai.kit.api.markNotificationsRead
import okhttp3.Request
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationsApiTest {
    private val recording = RecordingApi()

    private fun Request.bodyText() = Buffer().also { body?.writeTo(it) }.readUtf8()

    @Test
    fun theListAsksForTheRowKindsThisAppDrawsAndNarrowsOnlyWhenToldTo() {
        val bare = recording.call { listNotifications(limit = 50) }
        // Without it the server serves todo and report rows as plain session rows.
        assertEquals("reminder,todo,report", bare.url.queryParameter("accept_kinds"))
        assertNull(bare.url.queryParameter("channel"))
        assertNull(bare.url.queryParameter("scheduled"))
        assertNull(bare.url.queryParameter("unread"))

        val narrowed =
            recording.call {
                listNotifications(
                    50,
                    "n9",
                    "sessions",
                    ScheduledChoice.Exclude,
                    unreadOnly = true,
                )
            }
        assertEquals("sessions", narrowed.url.queryParameter("channel"))
        assertEquals("exclude", narrowed.url.queryParameter("scheduled"))
        assertEquals("only", narrowed.url.queryParameter("unread"))
        assertEquals("n9", narrowed.url.queryParameter("before_id"))
    }

    @Test
    fun markingTheShownRowsReadSendsTheSameNarrowingTheListUses() {
        assertEquals("""{"all":true}""", recording.call { markNotificationsRead(ReadTarget.All()) }.bodyText())
        assertEquals(
            """{"all":true,"channel":"sessions","scheduled":"only"}""",
            recording.call { markNotificationsRead(ReadTarget.All("sessions", ScheduledChoice.Only)) }.bodyText(),
        )
    }
}
