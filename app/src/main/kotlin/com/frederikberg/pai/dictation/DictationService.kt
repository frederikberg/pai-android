package com.frederikberg.pai.dictation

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
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.frederikberg.pai.MainActivity
import com.frederikberg.pai.PaiApp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.dictation.DictationPhase
import com.frederikberg.pai.kit.dictation.DictationState
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.session.SessionState
import com.frederikberg.pai.sessions.sessionDirectory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.UUID

/**
 * Keeps a take recording with the screen off or the app in the background: a foreground service of the
 * microphone type, which is what lets the app keep the microphone once it leaves the screen, with an ongoing
 * notification that says where the words go and stops the take. It holds the CPU awake until the take's last
 * words are in. The take itself belongs to [com.frederikberg.pai.kit.dictation.Dictation]; the service only
 * shows it and ends when it does.
 *
 * Started from the tap on the microphone, while the app is on screen: a microphone service cannot be
 * started from the background.
 */
class DictationService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wakeLock: PowerManager.WakeLock? = null
    private var shown = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        val graph = (application as PaiApp).currentGraph()
        val connection = (graph.session.state.value as? SessionState.SignedIn)?.connection
        val dictation = connection?.let { graph.dictation(it) }
        if (intent?.action == ACTION_STOP) {
            dictation?.stop()
            return START_NOT_STICKY
        }
        if (shown) return START_NOT_STICKY
        val state = dictation?.state?.value ?: DictationState()
        ensureChannel(this)
        val titleOf = { key: String ->
            connection?.let {
                graph
                    .sessionDirectory(it)
                    .session(key)
                    .value
                    ?.title
                    ?.takeIf { title -> title.isNotBlank() }
            }
        }
        // A service started as a foreground one must become one before anything else, even when it is about to end.
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification(state, titleOf),
                MICROPHONE_TYPE,
            )
        } catch (e: RuntimeException) {
            // Refused (the app left the screen before the service came up, or the permission is gone): the take
            // keeps recording for as long as the app is on screen.
            Timber.w(e, "dictation could not become a foreground service")
            stopSelf()
            return START_NOT_STICKY
        }
        if (dictation == null || !state.isActive) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        shown = true
        wakeLock =
            getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pai:dictation")
                .apply { acquire(WAKE_LOCK_CEILING_MS) }
        scope.launch {
            dictation.state.collect { current ->
                if (!current.isActive) {
                    stopSelf()
                } else {
                    getSystemService(NotificationManager::class.java).notify(
                        NOTIFICATION_ID,
                        notification(current, titleOf),
                    )
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        super.onDestroy()
    }

    private fun notification(
        state: DictationState,
        titleOf: (String) -> String?,
    ): Notification {
        val key = state.draftKey ?: NEW_DRAFT_KEY
        // A take for a field that is no session's (a report, a todo) has no place to name: the tap brings the app back.
        val session = runCatching { UUID.fromString(key) }.isSuccess
        val place =
            when {
                key == NEW_DRAFT_KEY -> getString(R.string.sessiontools_dictation_into_new)
                session ->
                    titleOf(key)?.let { getString(R.string.sessiontools_dictation_into, it) }
                        ?: getString(R.string.sessiontools_dictation_into_session)
                else -> null
            }
        val intent =
            when {
                key == NEW_DRAFT_KEY -> Intent(Intent.ACTION_VIEW, "pai://createsession".toUri())
                session -> Intent(Intent.ACTION_VIEW, "pai://session/$key".toUri())
                else -> Intent(Intent.ACTION_MAIN)
            }.setClass(this, MainActivity::class.java)
        val open =
            PendingIntent.getActivity(
                this,
                0,
                intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val stop =
            PendingIntent.getService(
                this,
                1,
                Intent(this, DictationService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE,
            )
        val finishing = state.phase == DictationPhase.Finishing
        return NotificationCompat
            .Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(titleFor(state)))
            .setContentText(place)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .apply {
                if (!finishing) {
                    setUsesChronometer(true)
                    setWhen(System.currentTimeMillis() - (SystemClock.elapsedRealtime() - state.startedAtMs))
                    addAction(0, getString(R.string.sessiontools_dictation_stop), stop)
                }
            }.build()
    }

    private fun titleFor(state: DictationState): Int =
        when {
            state.phase == DictationPhase.Finishing -> R.string.sessiontools_dictation_finishing
            state.phase == DictationPhase.Reconnecting -> R.string.sessiontools_dictation_reconnecting
            state.phase == DictationPhase.Connecting -> R.string.sessiontools_dictation_connecting
            state.muted -> R.string.sessiontools_dictation_notification_muted
            else -> R.string.sessiontools_dictation_notification_recording
        }

    companion object {
        /** The microphone type exists from Android 11; before it a foreground service may record anyway. */
        private val MICROPHONE_TYPE =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0

        private const val CHANNEL_ID = "dictation"
        private const val NOTIFICATION_ID = 0x5D1C
        private const val ACTION_STOP = "com.frederikberg.pai.dictation.STOP"

        /** A take that somehow never ends still lets the phone sleep eventually. */
        private const val WAKE_LOCK_CEILING_MS = 6 * 60 * 60 * 1000L

        /** Brings the service up for the take that just started; called while the app is on screen. */
        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, DictationService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, DictationService::class.java))
        }

        private fun ensureChannel(context: Context) {
            val channel =
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.sessiontools_dictation_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { description = context.getString(R.string.sessiontools_dictation_channel_text) }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}
