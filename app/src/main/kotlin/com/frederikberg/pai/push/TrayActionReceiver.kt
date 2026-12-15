package com.frederikberg.pai.push

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.frederikberg.pai.PaiApp
import com.frederikberg.pai.kit.push.ReplyOutcome
import kotlinx.coroutines.launch

/**
 * What a tapped action of a tray notification does without opening the app: Mark read, and a reply typed
 * into the notification, which goes to the session the row came from. Android gives a receiver a few
 * seconds, which the work holds with `goAsync`. A reply that did not go out is shown in the notification
 * with its text, so it can be sent again from there.
 */
class TrayActionReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val notificationId = intent.getStringExtra(EXTRA_NOTIFICATION_ID) ?: return
        val tag = intent.getStringExtra(EXTRA_TAG) ?: return
        val graph = (context.applicationContext as PaiApp).currentGraph()
        val wiring = graph.push
        val pending = goAsync()
        graph.appScope.launch {
            try {
                when (intent.action) {
                    ACTION_MARK_READ ->
                        if (wiring.trayActions.markRead(
                                notificationId,
                            )
                        ) {
                            wiring.notifier.cancelNotification(notificationId)
                        }
                    ACTION_REPLY -> {
                        val text =
                            RemoteInput
                                .getResultsFromIntent(
                                    intent,
                                )?.getCharSequence(KEY_REPLY)
                                ?.toString()
                                .orEmpty()
                        val sessionId = intent.getStringExtra(EXTRA_SESSION_ID) ?: return@launch
                        when (val outcome = wiring.trayActions.reply(sessionId, text, notificationId)) {
                            ReplyOutcome.Sent -> wiring.notifier.cancelNotification(notificationId)
                            is ReplyOutcome.NotSent -> wiring.notifier.showReplyNotSent(tag, text, outcome.message)
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_MARK_READ = "com.frederikberg.pai.TRAY_MARK_READ"
        const val ACTION_REPLY = "com.frederikberg.pai.TRAY_REPLY"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val EXTRA_TAG = "tag"
        const val EXTRA_SESSION_ID = "session_id"
        const val KEY_REPLY = "reply"
    }
}
