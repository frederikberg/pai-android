package com.frederikberg.pai.weather

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import com.frederikberg.pai.kit.weather.PositionFix
import com.frederikberg.pai.kit.weather.PositionProvider
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant
import kotlin.coroutines.resume

/**
 * The phone's approximate position from the network provider, which the coarse location permission
 * allows: a last known fix when it is recent, otherwise one fresh fix, otherwise the older last
 * known one. Null without the permission or without any fix.
 */
class AndroidPositionProvider(
    private val context: Context,
) : PositionProvider {
    @SuppressLint("MissingPermission")
    override suspend fun latest(): PositionFix? {
        if (!isPermitted(context)) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val provider = LocationManager.NETWORK_PROVIDER
        if (!manager.isProviderEnabled(provider)) return manager.lastKnownOf(provider)?.toFix()
        val known = manager.lastKnownOf(provider)
        if (known != null &&
            Duration.between(Instant.ofEpochMilli(known.time), Instant.now()) < FRESH
        ) {
            return known.toFix()
        }
        val current = withTimeoutOrNull(FIX_WAIT_MS) { manager.currentOf(provider) }
        return (current ?: known)?.toFix()
    }

    @SuppressLint("MissingPermission")
    private fun LocationManager.lastKnownOf(
        provider: String,
    ): Location? = runCatching { getLastKnownLocation(provider) }.getOrNull()

    @SuppressLint("MissingPermission")
    private suspend fun LocationManager.currentOf(provider: String): Location? =
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            LocationManagerCompat.getCurrentLocation(this, provider, signal, ContextCompat.getMainExecutor(context)) {
                if (continuation.isActive) continuation.resume(it)
            }
        }

    private fun Location.toFix() =
        PositionFix(latitude, longitude, if (hasAccuracy()) accuracy else null, Instant.ofEpochMilli(time))

    companion object {
        private val FRESH: Duration = Duration.ofMinutes(10)
        private const val FIX_WAIT_MS = 10_000L

        fun isPermitted(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
    }
}
