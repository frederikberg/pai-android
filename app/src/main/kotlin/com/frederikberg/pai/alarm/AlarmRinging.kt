package com.frederikberg.pai.alarm

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.kit.Sign

/**
 * The entry point of a ringing alarm: a full-screen notification that opens [RingingActivity] over
 * the lock screen, and the permission Android 14 and later asks for before it may do that. The push
 * that wakes a closed app calls [show] for each ring push of an alarm and [cancel] when the alarm
 * stops; the server repeats the push until the alarm is stopped, so [show] replaces what is posted.
 */
object AlarmRinging {
    const val CHANNEL_ID = "alarm"

    /** The longest ring the server allows a person to set (600 s): a notification left from a missed stop push ends then. */
    private const val LONGEST_RING_MS = 600_000L

    private const val TAG = "alarm-ring"
    private const val NOTIFICATION_ID = 1

    /** The intent that opens the ringing screen for [alarmId], [name] being what shows until the app has read it. */
    fun intent(
        context: Context,
        alarmId: String?,
        name: String?,
    ): Intent =
        Intent(context, RingingActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(RingingActivity.EXTRA_ALARM_ID, alarmId)
            .putExtra(RingingActivity.EXTRA_ALARM_NAME, name)

    /** Posts (or replaces) the ringing notification of [alarmId]; false without permission to notify. */
    @SuppressLint("MissingPermission")
    fun show(
        context: Context,
        alarmId: String?,
        name: String?,
    ): Boolean {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        ensureChannel(context)
        val screen =
            PendingIntent.getActivity(
                context,
                0,
                intent(context, alarmId, name),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val notification =
            NotificationCompat
                .Builder(context, CHANNEL_ID)
                .setSmallIcon(Sign.Alarm.filled)
                .setContentTitle(
                    "⏰ ${name?.takeIf { it.isNotBlank() } ?: context.getString(R.string.places_alarm_default_name)}",
                ).setContentText(context.getString(R.string.places_alarm_ringing))
                .setCategory(Notification.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(screen)
                .setFullScreenIntent(screen, true)
                // Without a group of its own Android 16 puts it into one bundle with the app's other notifications
                // while it is posted, and a bundled one neither opens its screen nor wakes the phone.
                .setGroup(TAG)
                .setAutoCancel(true)
                .setTimeoutAfter(LONGEST_RING_MS)
                .build()
        manager.notify(TAG, NOTIFICATION_ID, notification)
        return true
    }

    /** Removes the ringing notification, once the alarm has stopped. */
    fun cancel(context: Context) = NotificationManagerCompat.from(context).cancel(TAG, NOTIFICATION_ID)

    /** Whether a notification of this app may take over the screen; always true before Android 14, where the manifest permission decides. */
    fun canUseFullScreenIntent(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
            context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    /** The system page where the person allows full-screen alerts for this app; null before Android 14, where there is none. */
    fun fullScreenSettingsIntent(context: Context): Intent? =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            null
        } else {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    private fun ensureChannel(context: Context) {
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.places_alarm_channel),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.places_alarm_channel_text)
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                    AudioAttributes
                        .Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}
