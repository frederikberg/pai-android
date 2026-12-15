package com.frederikberg.pai.push

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.frederikberg.pai.MainActivity
import com.frederikberg.pai.R
import com.frederikberg.pai.alarm.AlarmRinging
import com.frederikberg.pai.contract.NotificationKindInfo
import com.frederikberg.pai.kit.push.PushReceipt
import com.frederikberg.pai.kit.push.TrayNotification

/**
 * Turns what a push asks for into the system's notifications: one Android channel per notification
 * kind the server serves, named by the server's label, so the person can tune each kind in the
 * system's settings too. A ringing alarm is [AlarmRinging]'s, on its own channel.
 */
class PushNotifier(
    private val context: Context,
) {
    private val manager = NotificationManagerCompat.from(context)
    private val system get() = context.getSystemService(NotificationManager::class.java)

    /** False when the person (or Android 13's default) has not allowed this app to post notifications. */
    fun isAllowed(): Boolean = manager.areNotificationsEnabled()

    /** Whether the runtime permission still has to be asked for: Android 13 and later, not yet granted. */
    fun needsPermissionRequest(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED

    /**
     * Makes the channels match the kinds the person has: each one created or renamed, and a channel of a
     * kind no longer served removed, so a guest's phone never lists the owner's kinds.
     */
    fun syncChannels(kinds: List<NotificationKindInfo>) {
        // A server that serves no list says nothing about which kinds exist.
        if (kinds.isEmpty()) return
        val shown = kinds.filter { it.id != PushReceipt.ALARM_KIND }
        shown.forEach { createChannel(it.id, it.label.ifBlank { it.id }, it.help) }
        val wanted = shown.map { channelId(it.id) }.toSet()
        system.notificationChannels
            .map { it.id }
            .filter { it.startsWith(CHANNEL_PREFIX) && it !in wanted }
            .forEach(system::deleteNotificationChannel)
    }

    /** Does what [receipt] asks; [alarmsRinging] reads whether any alarm still rings, null when it cannot tell. */
    suspend fun deliver(
        receipt: PushReceipt,
        alarmsRinging: suspend () -> Boolean?,
    ) {
        when (receipt) {
            is PushReceipt.Show -> show(receipt.notification)
            is PushReceipt.Ring -> AlarmRinging.show(context, receipt.alarmId, receipt.name)
            is PushReceipt.StopRing -> AlarmRinging.cancel(context)
            PushReceipt.RecheckAlarms -> if (alarmsRinging() == false) AlarmRinging.cancel(context)
            PushReceipt.Ignore -> Unit
        }
    }

    @SuppressLint("MissingPermission")
    fun show(notification: TrayNotification) {
        if (!isAllowed()) return
        val channel = channelId(notification.kind)
        // A kind that arrives before the channels were read from the server is filed under its id until then.
        if (system.getNotificationChannel(channel) == null) createChannel(notification.kind, notification.kind, "")
        val built =
            NotificationCompat
                .Builder(context, channel)
                .setSmallIcon(R.drawable.ic_stat_notification)
                .setContentTitle(notification.title ?: context.getString(R.string.app_name))
                .setContentText(notification.body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(notification.body))
                .setAutoCancel(true)
                .setContentIntent(tapIntent(notification))
                .apply { notification.unread?.let(::setNumber) }
                .build()
        try {
            manager.notify(notification.tag, NOTIFICATION_ID, built)
        } catch (_: SecurityException) {
            // The permission was withdrawn between the check above and now.
        }
    }

    /** Takes every notification of the app back, at sign-out: they belong to the account that left. */
    fun cancelAll() = manager.cancelAll()

    private fun createChannel(
        kind: String,
        name: String,
        help: String,
    ) {
        system.createNotificationChannel(
            NotificationChannel(channelId(kind), name, NotificationManager.IMPORTANCE_HIGH).apply {
                if (help.isNotBlank()) description = help
            },
        )
    }

    /** Opens the app at the push's link, as a link from outside would. */
    private fun tapIntent(notification: TrayNotification): PendingIntent =
        PendingIntent.getActivity(
            context,
            notification.tag.hashCode(),
            Intent(context, MainActivity::class.java)
                .setData(notification.link.toUri())
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP,
                ),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    companion object {
        /** Every channel of a notification kind; other channels (the alarm's, playback's) are not this class's. */
        private const val CHANNEL_PREFIX = "kind-"
        private const val NOTIFICATION_ID = 1

        fun channelId(kind: String) = CHANNEL_PREFIX + kind
    }
}
