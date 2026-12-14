package com.frederikberg.pai.kit.weather

import com.frederikberg.pai.contract.LocationPointReport
import com.frederikberg.pai.kit.alarm.AlarmTime
import com.frederikberg.pai.kit.api.postLocationPoints
import com.frederikberg.pai.kit.net.ApiClient
import kotlinx.coroutines.CancellationException
import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt

/** One position of the phone: [accuracyM] is the radius in metres the system gives, when it says. */
data class PositionFix(
    val lat: Double,
    val lon: Double,
    val accuracyM: Float?,
    val at: Instant,
)

/** Where a position comes from; the Android implementation reads the coarse system location and answers null without permission or a fix. */
interface PositionProvider {
    suspend fun latest(): PositionFix?
}

/** Where a position goes; [ApiLocationRemote] is the real one. */
interface LocationRemote {
    suspend fun report(points: List<LocationPointReport>)
}

class ApiLocationRemote(
    private val api: ApiClient,
) : LocationRemote {
    override suspend fun report(points: List<LocationPointReport>) {
        api.postLocationPoints(points)
    }
}

/**
 * Sends the phone's latest coarse position, which is what the weather is answered for, while
 * [enabled] says this phone is the one the person picked to report. It sends at most once per
 * [minGap] unless asked to [force], and a failed send is simply tried again at the next
 * opportunity: a position is only ever the latest one, so nothing is queued.
 */
class LocationReporter(
    private val positions: PositionProvider,
    private val remote: LocationRemote,
    private val enabled: suspend () -> Boolean,
    private val now: () -> Instant = Instant::now,
    private val minGap: Duration = MIN_GAP,
) {
    private var lastSentAt: Instant? = null

    /** True when a position reached the server. */
    suspend fun report(force: Boolean = false): Boolean {
        val last = lastSentAt
        if (!force && last != null && Duration.between(last, now()) < minGap) return false
        if (!enabled()) return false
        val fix = positions.latest() ?: return false
        return try {
            remote.report(
                listOf(
                    LocationPointReport(
                        lat = fix.lat,
                        lon = fix.lon,
                        accuracyM = fix.accuracyM?.roundToInt(),
                        recordedAt = AlarmTime.wireString(fix.at),
                    ),
                ),
            )
            lastSentAt = now()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    companion object {
        val MIN_GAP: Duration = Duration.ofMinutes(10)
    }
}
