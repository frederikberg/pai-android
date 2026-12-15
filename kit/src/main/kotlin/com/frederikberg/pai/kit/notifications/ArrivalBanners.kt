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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One notification arriving while the app is open, as the banner at the top shows it. */
data class Arrival(
    val id: String,
    val title: String,
)

/**
 * The in-app counterpart of a push: while the app is in use the server pushes nothing, so an arrival is
 * shown here instead, for [shownForMs] and then gone. A newer arrival replaces the one on screen.
 */
class ArrivalBanners(
    private val scope: CoroutineScope,
    private val shownForMs: Long = SHOWN_FOR_MS,
) {
    private val _current = MutableStateFlow<Arrival?>(null)
    val current: StateFlow<Arrival?> = _current.asStateFlow()

    private var hide: Job? = null

    /** Shows every notification [events] carries, for as long as [scope] lives. */
    fun follow(events: Flow<NotificationEvent>) {
        scope.launch {
            events.collect { if (it is NotificationEvent.Notification) show(it.event.notification) }
        }
    }

    /** Shows [notification] unless it was recorded already read, which is meant to reach nobody. */
    fun show(notification: PaiNotification) {
        if (!notification.isUnread) return
        show(Arrival(notification.id, notification.listTitle))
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
        const val SHOWN_FOR_MS = 2_500L
    }
}
