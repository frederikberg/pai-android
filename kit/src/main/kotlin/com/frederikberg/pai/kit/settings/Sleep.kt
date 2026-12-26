package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** The hours the sessions are put away, as wall-clock minutes of the day in the phone's zone; it may cross midnight. */
@Serializable
data class SleepWindow(
    val start: Int = 22 * 60,
    val end: Int = 5 * 60,
) {
    val isValid: Boolean get() = start != end && start in 0 until DAY && end in 0 until DAY

    fun contains(
        at: Instant,
        zone: ZoneId,
    ): Boolean {
        val minute = at.atZone(zone).let { it.hour * 60 + it.minute }
        return if (start < end) minute in start until end else minute >= start || minute < end
    }

    /** The first moment after [at] the clock reads [minute]; a time the clock skips is the first after the gap. */
    private fun next(
        minute: Int,
        at: Instant,
        zone: ZoneId,
    ): Instant {
        val date = at.atZone(zone).toLocalDate()
        val time = LocalTime.of(minute / 60, minute % 60)
        val today = ZonedDateTime.of(date, time, zone).toInstant()
        return if (today.isAfter(at)) today else ZonedDateTime.of(date.plusDays(1), time, zone).toInstant()
    }

    fun nextEnd(
        at: Instant,
        zone: ZoneId,
    ): Instant = next(end, at, zone)

    fun nextBoundary(
        at: Instant,
        zone: ZoneId,
    ): Instant = minOf(next(start, at, zone), next(end, at, zone))

    companion object {
        private const val DAY = 24 * 60

        fun text(minute: Int): String = "%02d:%02d".format(java.util.Locale.ROOT, minute / 60, minute % 60)
    }
}

/** What sleep mode keeps on this phone. The server is told the window only. */
@Serializable
data class SleepSettings(
    val enabled: Boolean = false,
    val window: SleepWindow = SleepWindow(),
    /** The PIN as a salted digest: it keeps a person from changing this on a whim, nothing more. */
    val salt: String = "",
    val digest: String = "",
    /** Set by "Wake early": the app is normal until this moment (epoch milliseconds). */
    val skipUntil: Long? = null,
)

data class SleepState(
    val settings: SleepSettings,
    /** The one answer to "is it sleep time". */
    val asleep: Boolean,
    /** When the current window ends; null while awake. */
    val until: Instant? = null,
    /** Why the server did not take the last change, which was therefore taken back. */
    val refusal: String? = null,
)

/** Where the settings stay on the phone, as one text. */
interface SleepStorage {
    fun read(): String?

    fun write(text: String)
}

/** The server's side of the window: what this phone tells it. Throws [ApiError] when it is not taken. */
fun interface SleepServer {
    suspend fun tell(choice: JsonObject)
}

/**
 * Sleep mode: a daily window in which the sessions are put away on this phone and the server holds their pushes back.
 * A change shows at once; a server that refuses it takes it back and says why. A server that cannot be reached keeps
 * it, and [sync] tells it later.
 */
class SleepStore(
    private val storage: SleepStorage,
    private val server: SleepServer,
    private val now: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val writes = Mutex()
    private var wrongTries = 0
    private var lockedUntil: Instant? = null

    private val _state = MutableStateFlow(stateOf(read()))
    val state: StateFlow<SleepState> = _state.asStateFlow()

    /** The next moment [SleepState.asleep] can change by itself; null while sleep mode is off. */
    fun nextBoundary(): Instant? {
        val settings = _state.value.settings
        if (!settings.enabled) return null
        val at = now()
        val boundary = settings.window.nextBoundary(at, zone())
        val skip = settings.skipUntil?.let(Instant::ofEpochMilli)?.takeIf { it.isAfter(at) }
        return skip?.let { minOf(it, boundary) } ?: boundary
    }

    /** Works out [state] again from the clock. */
    fun refresh() {
        _state.value = stateOf(_state.value.settings, _state.value.refusal)
    }

    /** Whether [pin] is the one; three wrong tries in a row make the next wait a second. */
    fun check(pin: String): Boolean {
        val settings = _state.value.settings
        if (settings.digest.isEmpty()) return true
        val at = now()
        if (lockedUntil?.let(at::isBefore) == true) return false
        if (digest(settings.salt, pin) == settings.digest) {
            wrongTries = 0
            return true
        }
        if (++wrongTries % TRIES == 0) lockedUntil = at.plusSeconds(1)
        return false
    }

    suspend fun enable(
        window: SleepWindow,
        pin: String,
    ) {
        if (!window.isValid || !isPin(pin)) return
        val salt = salt()
        change { SleepSettings(true, window, salt, digest(salt, pin)) }
    }

    /** The caller has checked the PIN, here as in the changes below. */
    suspend fun setWindow(window: SleepWindow) {
        if (window.isValid) change { it.copy(window = window, skipUntil = null) }
    }

    suspend fun disable() = change { SleepSettings(window = it.window) }

    fun setPin(pin: String) {
        if (!isPin(pin)) return
        val salt = salt()
        publish(_state.value.settings.copy(salt = salt, digest = digest(salt, pin)))
    }

    suspend fun wakeEarly() {
        val until = _state.value.until ?: return
        change { it.copy(skipUntil = until.toEpochMilli()) }
    }

    /** Tells the server what this phone holds; a refusal turns sleep mode off, since no push would be held back. */
    suspend fun sync() =
        writes.withLock {
            val settings = _state.value.settings
            if (!settings.enabled) return@withLock
            try {
                server.tell(choice(settings))
                _state.value = _state.value.copy(refusal = null)
            } catch (e: ApiError) {
                if (!e.isTransient) publish(SleepSettings(window = settings.window), e.userMessage)
            }
        }

    private suspend fun change(edit: (SleepSettings) -> SleepSettings) =
        writes.withLock {
            val before = _state.value.settings
            val next = edit(before)
            publish(next)
            // While it is off before and after there is nothing the server holds.
            if (!before.enabled && !next.enabled) return@withLock
            try {
                server.tell(choice(next))
            } catch (e: ApiError) {
                if (!e.isTransient) publish(before, e.userMessage)
            }
        }

    /** The window as `PATCH /push/devices/{id}` takes it; off clears it there. */
    private fun choice(settings: SleepSettings): JsonObject {
        if (!settings.enabled) return JsonObject(mapOf("sleep" to JsonNull, "sleep_skip_until" to JsonNull))
        val window =
            JsonObject(
                mapOf(
                    "start" to JsonPrimitive(SleepWindow.text(settings.window.start)),
                    "end" to JsonPrimitive(SleepWindow.text(settings.window.end)),
                    "tz" to JsonPrimitive(zone().id),
                ),
            )
        val skip = settings.skipUntil?.let(Instant::ofEpochMilli)?.takeIf { it.isAfter(now()) }
        return JsonObject(
            mapOf(
                "sleep" to window,
                "sleep_skip_until" to (skip?.let { JsonPrimitive(it.toString()) } ?: JsonNull),
            ),
        )
    }

    private fun publish(
        settings: SleepSettings,
        refusal: String? = null,
    ) {
        storage.write(ContractJson.encodeToString(SleepSettings.serializer(), settings))
        _state.value = stateOf(settings, refusal)
    }

    private fun read(): SleepSettings =
        storage
            .read()
            ?.let { runCatching { ContractJson.decodeFromString(SleepSettings.serializer(), it) }.getOrNull() }
            ?: SleepSettings()

    private fun stateOf(
        settings: SleepSettings,
        refusal: String? = null,
    ): SleepState {
        val at = now()
        val asleep =
            settings.enabled &&
                (settings.skipUntil ?: 0) <= at.toEpochMilli() &&
                settings.window.contains(at, zone())
        return SleepState(settings, asleep, if (asleep) settings.window.nextEnd(at, zone()) else null, refusal)
    }

    companion object {
        private const val TRIES = 3
        private const val SALT_BYTES = 16

        /** The apps that are about the sessions, which sleep mode puts away. */
        val NIGHT_APPS: Set<String> =
            setOf(AppRegistry.SESSIONS, AppRegistry.NOTIFICATIONS, AppRegistry.USAGE, AppRegistry.REPORTS)

        fun isPin(text: String): Boolean = text.length in 4..6 && text.all { it in '0'..'9' }

        private fun salt(): String = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes).hex()

        private fun digest(
            salt: String,
            pin: String,
        ): String = MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray()).hex()

        private fun ByteArray.hex(): String = joinToString("") { "%02x".format(it) }
    }
}
