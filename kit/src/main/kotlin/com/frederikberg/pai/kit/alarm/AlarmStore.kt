package com.frederikberg.pai.kit.alarm

import com.frederikberg.pai.contract.Alarm
import com.frederikberg.pai.contract.AlarmState
import com.frederikberg.pai.contract.RingingAlarm
import com.frederikberg.pai.kit.api.createAlarm
import com.frederikberg.pai.kit.api.deleteAlarm
import com.frederikberg.pai.kit.api.dismissRingingAlarms
import com.frederikberg.pai.kit.api.getAlarms
import com.frederikberg.pai.kit.live.NotificationEvent
import com.frederikberg.pai.kit.live.healSignals
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.session.Connection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId

/** The calls the Alarm app makes; [ApiAlarmRemote] is the real one. */
interface AlarmRemote {
    suspend fun state(): AlarmState

    suspend fun create(
        fireAt: Instant,
        name: String?,
    ): Alarm

    suspend fun delete(id: String)

    suspend fun dismissRinging()
}

class ApiAlarmRemote(
    private val api: ApiClient,
) : AlarmRemote {
    override suspend fun state() = api.getAlarms()

    override suspend fun create(
        fireAt: Instant,
        name: String?,
    ) = api.createAlarm(AlarmTime.wireString(fireAt), name)

    override suspend fun delete(id: String) = api.deleteAlarm(id)

    override suspend fun dismissRinging() = api.dismissRingingAlarms()
}

/** When the alarm app should read again: a ring started or stopped, or the account stream reconnected. */
fun Connection.alarmSignals(): Flow<Unit> =
    merge(
        streams.notifications.events
            .filterIsInstance<NotificationEvent.Signal>()
            .filter { it.name == "alarm" }
            .map { },
        healSignals(),
    )

/** What the Alarm screen draws. [error] is a message in words, shown once and then cleared. */
data class AlarmUiState(
    val alarms: List<Alarm> = emptyList(),
    val ringing: List<RingingAlarm> = emptyList(),
    val loaded: Boolean = false,
    val error: String? = null,
)

/**
 * The Alarm app's state. The server owns every change; the store reads again after each action and
 * on every signal. Being at the Alarm screen with the app in front stops every ringing alarm, with
 * nothing to press, as on the web and the iPhone; a ring that could not be stopped (offline) stays
 * in [state] for the screen to offer a Stop button. While the screen is up, a slow poll covers
 * what the stream does not say (a fixture run has no stream).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AlarmStore(
    private val remote: AlarmRemote,
    scope: CoroutineScope,
    signals: Flow<Unit>,
    private val inFront: StateFlow<Boolean>,
    private val now: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val pollMs: Long = POLL_MS,
) {
    private val _state = MutableStateFlow(AlarmUiState())
    val state: StateFlow<AlarmUiState> = _state.asStateFlow()

    private val viewing = MutableStateFlow(false)
    private val atScreen = combine(viewing, inFront) { screen, front -> screen && front }.distinctUntilChanged()
    private val reading = Mutex()

    init {
        scope.launch { signals.collect { refresh() } }
        scope.launch {
            atScreen.collectLatest { here ->
                while (here) {
                    refresh()
                    delay(pollMs)
                }
            }
        }
    }

    /** The Alarm screen is up (or gone). */
    fun setViewing(value: Boolean) {
        viewing.value = value
    }

    fun errorShown() = _state.update { it.copy(error = null) }

    suspend fun refresh() {
        reading.withLock {
            try {
                var answer = remote.state()
                if (viewing.value && inFront.value && answer.ringing.isNotEmpty()) {
                    remote.dismissRinging()
                    answer = remote.state()
                }
                _state.update { it.copy(alarms = answer.alarms, ringing = answer.ringing, loaded = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loaded = true, error = e.message ?: "Could not load the alarms") }
            }
        }
    }

    /** Arms an alarm for the next [hour]:[minute]; the alarm as the server took it, null when it did not. */
    suspend fun addAt(
        hour: Int,
        minute: Int,
        name: String,
    ): Alarm? = add(AlarmTime.nextOccurrence(hour, minute, now(), zone()), name)

    /** Arms an alarm for a duration from now. */
    suspend fun addIn(
        hours: Int,
        minutes: Int,
        seconds: Int,
        name: String,
    ): Alarm? {
        val at = AlarmTime.relativeFireDate(hours, minutes, seconds, now()) ?: return null
        return add(at, name)
    }

    /** Arms an alarm for [at]. */
    suspend fun add(
        at: Instant,
        name: String,
    ): Alarm? {
        var armed: Alarm? = null
        act { armed = remote.create(at, name.trim().ifEmpty { null }) }
        return armed
    }

    suspend fun delete(alarm: Alarm) = act { remote.delete(alarm.id) }

    /** Arms a deleted alarm again for its own time; refused by the server once that time has passed. */
    suspend fun restore(alarm: Alarm): Boolean = add(AlarmTime.parse(alarm.fireAt), alarm.name) != null

    /** Stops what rings, for the Stop button. */
    suspend fun dismissRinging() = act { remote.dismissRinging() }

    /**
     * Arms the ringing alarm [name] again in [SNOOZE_MINUTES] and only then stops what rings: when the server does
     * not take the new one, the ring goes on.
     */
    suspend fun snooze(name: String): Boolean {
        if (add(now().plusSeconds(SNOOZE_MINUTES * 60L), name) == null) return false
        return dismissRinging()
    }

    private suspend fun act(call: suspend () -> Unit): Boolean {
        val done =
            try {
                call()
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "That did not work") }
                false
            }
        refresh()
        return done
    }

    companion object {
        const val POLL_MS = 3_000L
        const val SNOOZE_MINUTES = 5
    }
}
