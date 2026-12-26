package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.contract.PushDevice
import com.frederikberg.pai.contract.PushDevicePatch
import com.frederikberg.pai.kit.api.listPushDevices
import com.frederikberg.pai.kit.api.updatePushDevice
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicInteger

/** How long a pause lasts, as a person picks it; every client offers the same four. */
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
                val today =
                    now
                        .atZone(zone)
                        .toLocalDate()
                        .atTime(LocalTime.of(MORNING_HOUR, 0))
                        .atZone(zone)
                (if (today.toInstant().isAfter(now)) today else today.plusDays(1)).toInstant()
            }
        }

    companion object {
        /** When "until morning" ends. */
        const val MORNING_HOUR = 7
    }
}

/** The person's own push devices; [devices] is null until the first read succeeds. */
data class PushDevicesState(
    val devices: List<PushDevice>? = null,
    val error: String? = null,
) {
    /** The person's other phones and browsers: every device but the one asking. */
    val others: List<PushDevice> get() = devices.orEmpty().filter { !it.thisDevice }
}

/**
 * The person's own phones and browsers with what each chose. A tick or a pause on any of them is
 * written from here and shown at once; a refusal puts the old state back and its text stays
 * visible. This phone's own ticks go through `PushControl`, which shares the route.
 */
class PushDevicesStore(
    private val api: ApiClient,
    private val now: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val _state = MutableStateFlow(PushDevicesState())
    val state: StateFlow<PushDevicesState> = _state.asStateFlow()

    /** Writes in flight; the list is read again after the last, so a read older than a write never draws over it. */
    private val writesInFlight = AtomicInteger(0)

    suspend fun load() {
        try {
            val read = api.listPushDevices()
            _state.update { it.copy(devices = read, error = null) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _state.update { it.copy(error = e.userMessage) }
        }
    }

    /** Ticks or unticks one notification kind on [device]. */
    suspend fun setTick(
        device: PushDevice,
        kindId: String,
        on: Boolean,
    ) {
        val current = _state.value.devices?.firstOrNull { it.id == device.id } ?: return
        if ((kindId !in current.mutedChannels) == on) return
        val muted = current.mutedChannels.filter { it != kindId } + if (on) emptyList() else listOf(kindId)
        replace(current.copy(mutedChannels = muted))
        write(current, PushDevicePatch(mutedChannels = muted))
    }

    /** No push to [device] until [preset] ends. */
    suspend fun pause(
        device: PushDevice,
        preset: PausePreset,
    ) {
        val until = UTC_WRITE.format(preset.endsAt(now(), zone()).atOffset(ZoneOffset.UTC))
        replace(device.copy(pausedUntil = until))
        write(device, PushDevicePatch(pausedUntil = JsonPrimitive(until)))
    }

    suspend fun resume(device: PushDevice) {
        replace(device.copy(pausedUntil = null))
        write(device, PushDevicePatch(pausedUntil = JsonNull))
    }

    /** When [device] is paused at the moment of asking, until when; null once the time has passed. */
    fun pausedUntil(device: PushDevice): Instant? = parseIsoInstant(device.pausedUntil)?.takeIf { it.isAfter(now()) }

    private fun replace(device: PushDevice) {
        _state.update { state ->
            state.copy(devices = state.devices?.map { if (it.id == device.id) device else it })
        }
    }

    private suspend fun write(
        device: PushDevice,
        patch: PushDevicePatch,
    ) {
        writesInFlight.incrementAndGet()
        var refusal: String? = null
        try {
            api.updatePushDevice(device.id, patch)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            refusal = e.userMessage
        } finally {
            if (writesInFlight.decrementAndGet() == 0) {
                load()
                // A refused write's text outlives the read that puts the old state back.
                if (refusal != null) _state.update { it.copy(error = refusal) }
            }
        }
    }

    private companion object {
        /** The server wants a time with its offset; `xxx` writes `+00:00` where ISO's own form writes `Z`. */
        val UTC_WRITE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx")
    }
}
