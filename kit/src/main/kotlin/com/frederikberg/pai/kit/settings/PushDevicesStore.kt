package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.contract.PushDevice
import com.frederikberg.pai.kit.api.listPushDevices
import com.frederikberg.pai.kit.api.patchPushDevice
import com.frederikberg.pai.kit.api.pausePatch
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** How long a pause lasts, as a person picks it. */
enum class PausePreset {
    Minutes30,
    Hour1,
    Hours3,
    UntilMorning,
    ;

    /** The moment the pause ends: [now] plus the duration, or the next 07:00 in [zone]. */
    fun endsAt(
        now: Instant,
        zone: ZoneId,
    ): Instant =
        when (this) {
            Minutes30 -> now.plus(Duration.ofMinutes(30))
            Hour1 -> now.plus(Duration.ofHours(1))
            Hours3 -> now.plus(Duration.ofHours(3))
            UntilMorning -> {
                val local = now.atZone(zone)
                val today = local.toLocalDate().atTime(LocalTime.of(MORNING_HOUR, 0)).atZone(zone)
                (if (today.toInstant().isAfter(now)) today else today.plusDays(1)).toInstant()
            }
        }

    private companion object {
        const val MORNING_HOUR = 7
    }
}

/** The caller's own push devices; [devices] is null until the first read succeeds. */
data class PushDevicesState(
    val devices: List<PushDevice>? = null,
    val error: String? = null,
    val busy: Boolean = false,
) {
    /** This phone's own row, when the server lists one. */
    val thisDevice: PushDevice? get() = devices?.firstOrNull { it.thisDevice }

    /** The person's other phones and browsers. */
    val others: List<PushDevice> get() = devices.orEmpty().filter { !it.thisDevice }
}

/**
 * The caller's own phones and browsers with what each chose. A person pauses or resumes another
 * device from here; a phone's on/off and sleep window are written by that phone itself.
 */
class PushDevicesStore(
    private val api: ApiClient,
    private val now: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val _state = MutableStateFlow(PushDevicesState())
    val state: StateFlow<PushDevicesState> = _state.asStateFlow()

    suspend fun load() {
        try {
            _state.value = _state.value.copy(devices = api.listPushDevices(), error = null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _state.value = _state.value.copy(error = e.userMessage)
        }
    }

    suspend fun pause(
        device: PushDevice,
        preset: PausePreset,
    ) = change(device, UTC_WRITE.format(preset.endsAt(now(), zone()).atOffset(ZoneOffset.UTC)))

    suspend fun resume(device: PushDevice) = change(device, null)

    /** Whether [device] is paused at the moment of asking, and until when. */
    fun pausedUntil(device: PushDevice): Instant? = parseIsoInstant(device.pausedUntil)?.takeIf { it.isAfter(now()) }

    private companion object {
        /** The server wants a time with its offset; `xxx` writes `+00:00` where ISO's own form writes `Z`. */
        val UTC_WRITE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx")
    }

    private suspend fun change(
        device: PushDevice,
        untilIso: String?,
    ) {
        if (_state.value.busy) return
        _state.value = _state.value.copy(busy = true)
        try {
            api.patchPushDevice(device.id, pausePatch(untilIso))
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _state.value = _state.value.copy(busy = false, error = e.userMessage)
            return
        }
        try {
            load()
        } finally {
            _state.value = _state.value.copy(busy = false)
        }
    }
}
