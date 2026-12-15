@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.notifications

import com.frederikberg.pai.contract.NotificationKind
import com.frederikberg.pai.contract.PaiNotification
import com.frederikberg.pai.contract.SseNotificationEvent
import com.frederikberg.pai.kit.live.NotificationEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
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
            val banners =
                ArrivalBanners(
                    backgroundScope,
                    shownForMs = 1_000,
                    inFront = MutableStateFlow(true),
                    unread = MutableStateFlow(1),
                    notificationsOpen = MutableStateFlow(false),
                )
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

    private class Away(
        scope: kotlinx.coroutines.CoroutineScope,
        private val clock: () -> Long,
    ) {
        val events = MutableSharedFlow<NotificationEvent>()
        val inFront = MutableStateFlow(false)
        val unread = MutableStateFlow(1)
        val open = MutableStateFlow(false)
        val banners = ArrivalBanners(scope, 1_000, inFront, unread, open, clock).also { it.follow(events) }

        suspend fun arrive(
            window: Double?,
            read: Boolean = false,
        ) {
            events.emit(
                NotificationEvent.Notification(
                    SseNotificationEvent(row("a", "Build", read), 1, returnWindowS = window),
                ),
            )
        }
    }

    @Test
    fun anArrivalMissedInTheBackgroundShowsOnceMoreOnReturningWithinTheWindow() =
        runTest {
            val away = Away(backgroundScope) { testScheduler.currentTime }
            runCurrent()
            away.arrive(30.0)
            runCurrent()
            advanceTimeBy(10_000)
            assertNull(away.banners.current.value)

            away.inFront.value = true
            runCurrent()
            assertEquals(
                "Build",
                away.banners.current.value
                    ?.title,
            )

            advanceTimeBy(2_000)
            away.inFront.value = false
            runCurrent()
            away.inFront.value = true
            runCurrent()
            assertNull("shown once, not on every return", away.banners.current.value)
        }

    @Test
    fun noReplayAfterTheWindowWithNothingUnreadWhenTheListIsOpenOrWithoutAWindow() =
        runTest {
            val away = Away(backgroundScope) { testScheduler.currentTime }
            runCurrent()

            away.arrive(30.0)
            runCurrent()
            advanceTimeBy(31_000)
            away.inFront.value = true
            runCurrent()
            assertNull("later than the window", away.banners.current.value)

            away.inFront.value = false
            runCurrent()
            away.arrive(30.0)
            runCurrent()
            advanceTimeBy(1_500)
            away.unread.value = 0
            away.inFront.value = true
            runCurrent()
            assertNull("read meanwhile", away.banners.current.value)

            away.inFront.value = false
            away.unread.value = 1
            runCurrent()
            away.arrive(30.0)
            runCurrent()
            advanceTimeBy(1_500)
            away.open.value = true
            away.inFront.value = true
            runCurrent()
            assertNull("the list is open", away.banners.current.value)

            away.open.value = false
            away.inFront.value = false
            runCurrent()
            away.arrive(null)
            runCurrent()
            advanceTimeBy(2_000)
            away.inFront.value = true
            runCurrent()
            assertNull("an older server names no window", away.banners.current.value)
        }

    @Test
    fun anArrivalWhileInFrontIsNeverReplayed() =
        runTest {
            val away = Away(backgroundScope) { testScheduler.currentTime }
            away.inFront.value = true
            runCurrent()
            away.arrive(30.0)
            runCurrent()
            advanceTimeBy(5_000)
            away.inFront.value = false
            runCurrent()
            away.inFront.value = true
            runCurrent()
            assertNull(away.banners.current.value)
        }
}
