package com.frederikberg.pai.kit.weather

import com.frederikberg.pai.contract.WeatherAnswer
import com.frederikberg.pai.contract.WeatherReason
import com.frederikberg.pai.kit.api.getWeather
import com.frederikberg.pai.kit.api.getWeatherRadarPicture
import com.frederikberg.pai.kit.live.healSignals
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.session.Connection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant

/** The calls the Weather app makes; [ApiWeatherRemote] is the real one. */
interface WeatherRemote {
    suspend fun weather(): WeatherAnswer

    suspend fun radarPicture(size: Int): ByteArray?
}

class ApiWeatherRemote(
    private val api: ApiClient,
) : WeatherRemote {
    override suspend fun weather() = api.getWeather()

    override suspend fun radarPicture(size: Int) = api.getWeatherRadarPicture(size)
}

/** When the weather should be read again by itself: each time the account stream (re)connects. */
fun Connection.weatherSignals(): Flow<Unit> = healSignals()

/**
 * What the Weather screen draws. A read that fails, or brings an answer in which no source said
 * anything, keeps [weather] on screen with [staleSince] set, until it is [WeatherStore.KEEP] old.
 */
data class WeatherUiState(
    val weather: WeatherAnswer? = null,
    val loading: Boolean = true,
    val error: String? = null,
    /** When the last answer that knew something arrived; null before the first. */
    val arrivedAt: Instant? = null,
    /** [arrivedAt] while a read since has failed. */
    val staleSince: Instant? = null,
    /** The radar picture of [weather] (PNG bytes); null while there is none. */
    val radarPicture: ByteArray? = null,
)

/**
 * The Weather app's answer, all computed by the server. An answer older than [KEEP] is not kept:
 * rain decided that long ago is no answer.
 */
class WeatherStore(
    private val remote: WeatherRemote,
    scope: CoroutineScope,
    signals: Flow<Unit>,
    private val now: () -> Instant = Instant::now,
) {
    private val _state = MutableStateFlow(WeatherUiState())
    val state: StateFlow<WeatherUiState> = _state.asStateFlow()
    private val reading = Mutex()

    init {
        scope.launch { signals.collect { load() } }
    }

    fun errorShown() {
        _state.value = _state.value.copy(error = null)
    }

    /** Reads the answer, and again whenever the one on screen reaches the age a failed read may keep it to. Runs until cancelled. */
    suspend fun keepFresh() {
        while (true) {
            load()
            val until = _state.value.arrivedAt?.plus(KEEP) ?: return
            val wait = Duration.between(now(), until)
            delay(if (wait.isNegative || wait.isZero) KEEP.toMillis() else wait.toMillis())
        }
    }

    suspend fun load() {
        reading.withLock {
            val before = _state.value
            var fresh: WeatherAnswer? = null
            var failure: String? = null
            try {
                fresh = remote.weather()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e.message ?: "Could not load the weather"
            }
            if (fresh != null && !knowsNothing(fresh)) {
                // The picture belongs to this answer: a new answer without one clears the old picture.
                val picture =
                    if (fresh.radarPictureAt ==
                        null
                    ) {
                        null
                    } else {
                        runCatching { remote.radarPicture(RADAR_SIZE) }.getOrNull()
                    }
                _state.value = WeatherUiState(fresh, false, null, now(), null, picture)
                return
            }
            val kept = before.arrivedAt?.let { Duration.between(it, now()) < KEEP } ?: false
            _state.value =
                WeatherUiState(
                    weather = if (kept) before.weather else fresh,
                    loading = false,
                    error = failure ?: if (kept) "Radar and forecast unreachable" else null,
                    arrivedAt = before.arrivedAt,
                    staleSince = before.arrivedAt,
                    radarPicture = if (kept) before.radarPicture else null,
                )
        }
    }

    /** An answer for a known location in which no source said anything counts as a failed read. */
    private fun knowsNothing(answer: WeatherAnswer): Boolean =
        answer.now.reason == WeatherReason.SourceUnavailable &&
            answer.later.reason == WeatherReason.SourceUnavailable &&
            answer.conditions.reason == WeatherReason.SourceUnavailable

    companion object {
        /** How long a failed read keeps the answer on screen, as on the watch and the web. */
        val KEEP: Duration = Duration.ofMinutes(30)

        /** Edge in pixels the picture is asked for. */
        const val RADAR_SIZE = 720
    }
}
