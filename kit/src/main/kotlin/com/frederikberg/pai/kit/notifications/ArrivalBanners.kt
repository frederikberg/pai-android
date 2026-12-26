package com.frederikberg.pai.kit.notifications

import com.frederikberg.pai.contract.PaiNotification
import com.frederikberg.pai.kit.live.NotificationEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One notification arriving while the app is open, as the banner at the top shows it. */
data class Arrival(
    val id: String,
    val title: String,
    /** The row itself, for its mark and for where a press leads. */
    val notification: PaiNotification? = null,
)

/**
 * The in-app counterpart of a push: while the app is in use the server pushes nothing, so an arrival is
 * shown here instead, for [shownForMs] and then gone. A newer arrival replaces the one on screen.
 *
 * An arrival that came while the app was in the background is shown once more when the app returns to the
 * front within the window the server named with it (`return_window_s`), unless nothing is unread by then or
 * the notifications are open: the server holds the push for that long, and this is what replaces it. A
 * server that names no window gets no replay.
 */
class ArrivalBanners(
    private val scope: CoroutineScope,
    private val shownForMs: Long = SHOWN_FOR_MS,
    private val inFront: StateFlow<Boolean>,
    private val unread: StateFlow<Int>,
    private val notificationsOpen: StateFlow<Boolean>,
    private val nowMs: () -> Long = { System.nanoTime() / NANOS_PER_MS },
) {
    private class Missed(
        val arrival: Arrival,
        val untilMs: Long,
    )

    private var missed: Missed? = null

    private val _current = MutableStateFlow<Arrival?>(null)
    val current: StateFlow<Arrival?> = _current.asStateFlow()

    private var hide: Job? = null

    /** Shows every notification [events] carries, for as long as [scope] lives. */
    fun follow(events: Flow<NotificationEvent>) {
        scope.launch {
            events.collect { if (it is NotificationEvent.Notification) arrived(it) }
        }
        scope.launch { inFront.filter { it }.collect { returned() } }
    }

    private fun arrived(event: NotificationEvent.Notification) {
        val notification = event.event.notification
        if (!notification.isUnread) return
        val arrival = Arrival(notification.id, notification.listTitle, notification)
        val windowS = event.event.returnWindowS
        missed =
            if (inFront.value || windowS == null || windowS <= 0) {
                null
            } else {
                Missed(arrival, nowMs() + (windowS * MS_PER_S).toLong())
            }
        show(arrival)
    }

    private fun returned() {
        val back = missed
        missed = null
        if (back == null || nowMs() > back.untilMs) return
        if (notificationsOpen.value || unread.value == 0) return
        show(back.arrival)
    }

    /** Shows [notification] unless it was recorded already read, which is meant to reach nobody. */
    fun show(notification: PaiNotification) {
        if (!notification.isUnread) return
        show(Arrival(notification.id, notification.listTitle, notification))
    }

    @Synchronized
    fun show(arrival: Arrival) {
        _current.value = arrival
        hide?.cancel()
        hide =
            scope.launch {
                delay(shownForMs)
                _current.update { if (it == arrival) null else it }
            }
    }

    @Synchronized
    fun dismiss() {
        hide?.cancel()
        _current.value = null
    }

    companion object {
        const val SHOWN_FOR_MS = 5_000L
        private const val MS_PER_S = 1_000
        private const val NANOS_PER_MS = 1_000_000L
    }
}
