package com.frederikberg.pai.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.frederikberg.pai.MainActivity
import com.frederikberg.pai.PaiApp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.SessionState
import timber.log.Timber

/**
 * Keeps the app running between replies while autoplay waits for the next one: a foreground service of the
 * media type with an ongoing notification that ends the wait. The streams that carry the arrivals stay open
 * because the app is a foreground process; this service is the reason it is one. Whether to hold at all is
 * [com.frederikberg.pai.kit.playback.PlaybackKeepAlive]'s decision, and the controller starts and stops
 * the service to match it.
 *
 * Started while the app is on screen or leaving it: a service cannot be started from the background.
 */
class PlaybackWaitService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (intent?.action == ACTION_STOP) {
            val graph = (application as PaiApp).currentGraph()
            (graph.session.state.value as? SessionState.SignedIn)?.connection?.let { graph.playback(it).endWait() }
            stopSelf()
            return START_NOT_STICKY
        }
        if (wakeLock != null) return START_NOT_STICKY
        ensureChannel(this)
        // A service started as a foreground one must become one before anything else.
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), MEDIA_PLAYBACK_TYPE)
        } catch (e: RuntimeException) {
            Timber.w(e, "the wait for the next reply could not become a foreground service")
            stopSelf()
            return START_NOT_STICKY
        }
        wakeLock =
            getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pai:playback-wait")
                .apply { acquire(WAKE_LOCK_CEILING_MS) }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        super.onDestroy()
    }

    private fun notification(): Notification {
        val open =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val stop =
            PendingIntent.getService(
                this,
                1,
                Intent(this, PlaybackWaitService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE,
            )
        return NotificationCompat
            .Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.sessiontools_playback_wait_title))
            .setContentText(getString(R.string.sessiontools_playback_wait_text))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, getString(R.string.sessiontools_playback_wait_stop), stop)
            .build()
    }

    companion object {
        /** The media type exists from Android 10; before it a foreground service may play anyway. */
        private val MEDIA_PLAYBACK_TYPE =
            if (Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.Q
            ) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }

        private const val CHANNEL_ID = "playback_wait"
        private const val NOTIFICATION_ID = 0x5D1D
        private const val ACTION_STOP = "com.frederikberg.pai.playback.STOP_WAIT"

        /** Longer than the keep-alive's own ceiling, so a hold that is never ended still lets the phone sleep. */
        private const val WAKE_LOCK_CEILING_MS = 45 * 60 * 1000L

        /** Brings the service up; false when Android refuses to start it from where the app is now. */
        fun start(context: Context): Boolean =
            try {
                ContextCompat.startForegroundService(context, Intent(context, PlaybackWaitService::class.java))
                true
            } catch (e: RuntimeException) {
                Timber.w(e, "the wait for the next reply was not allowed to start")
                false
            }

        fun stop(context: Context) {
            context.stopService(Intent(context, PlaybackWaitService::class.java))
        }

        private fun ensureChannel(context: Context) {
            val channel =
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.sessiontools_playback_wait_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { description = context.getString(R.string.sessiontools_playback_wait_channel_text) }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}
