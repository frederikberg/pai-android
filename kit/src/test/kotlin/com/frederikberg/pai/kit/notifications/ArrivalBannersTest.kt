@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.notifications

import com.frederikberg.pai.contract.NotificationKind
import com.frederikberg.pai.contract.PaiNotification
import com.frederikberg.pai.contract.SseNotificationEvent
import com.frederikberg.pai.kit.live.NotificationEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private fun row(
    id: String,
    title: String,
    read: Boolean = false,
) = PaiNotification(
    id = id,
    kind = NotificationKind.Agent,
    title = title,
    createdAt = "2026-11-20T09:00:00+00:00",
    readAt = if (read) "2026-11-20T09:00:00+00:00" else null,
)

class ArrivalBannersTest {
    @Test
    fun anArrivalShowsForAMomentANewerOneReplacesItAndAReadOneShowsNothing() =
        runTest {
            val events = MutableSharedFlow<NotificationEvent>()
            val banners = ArrivalBanners(backgroundScope, shownForMs = 1_000)
            banners.follow(events)
            runCurrent()

            suspend fun arrive(row: PaiNotification) {
                events.emit(NotificationEvent.Notification(SseNotificationEvent(row, 1)))
                runCurrent()
            }
            arrive(row("a", "First"))
            assertEquals("First", banners.current.value?.title)
            advanceTimeBy(600)
            arrive(row("b", "Second"))
            advanceTimeBy(600)
            assertEquals(
                "the first one's timer must not take the second one down",
                "Second",
                banners.current.value?.title,
            )
            advanceTimeBy(500)
            assertNull(banners.current.value)

            arrive(row("c", "Quiet", read = true))
            assertNull(banners.current.value)
        }
}
