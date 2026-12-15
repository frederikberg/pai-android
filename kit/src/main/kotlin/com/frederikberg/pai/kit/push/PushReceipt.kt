package com.frederikberg.pai.kit.push

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.WebPushPayload
import com.frederikberg.pai.kit.nav.DeepLink
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** One notification for the system tray, decided in full before Android is asked to draw it. */
data class TrayNotification(
    /** Replaces an earlier notification with the same tag: one per feed row. */
    val tag: String,
    /** Null shows the app's name. */
    val title: String?,
    val body: String?,
    /** The notification kind it rides (a `NotificationKindInfo.id`); each kind is a channel of its own. */
    val kind: String,
    /** What a tap opens, in a form [DeepLink.parse] reads. */
    val link: String,
    /** The person's unread count, when the server sent it. */
    val unread: Int?,
    /** The feed row it is one of: what Mark read acts on and what the app takes back once the row is read. */
    val notificationId: String? = null,
    /** The session a reply typed into the notification goes to; null for a row without one. */
    val sessionId: String? = null,
)

/** What one push that reached the phone asks of it. */
sealed interface PushReceipt {
    data class Show(
        val notification: TrayNotification,
    ) : PushReceipt

    /** An alarm rings: the full-screen ring, which the server repeats until someone stops it. */
    data class Ring(
        val alarmId: String,
        val name: String?,
    ) : PushReceipt

    /** An alarm was stopped somewhere: its ring goes. */
    data class StopRing(
        val alarmId: String,
    ) : PushReceipt

    /** A signal that names nothing: read the alarms again, and stop the ring if nothing rings any more. */
    data object RecheckAlarms : PushReceipt

    /** Nothing to do: a signal this version does not act on. */
    data object Ignore : PushReceipt

    companion object {
        /** The kind a push that names none is filed under; every push the server sends names one. */
        const val DEFAULT_KIND = "sessions"
        const val ALARM_KIND = "alarm"
        const val NOTIFICATIONS_LINK = "pai://notifications"
        private const val ALARM_STOPPED = "alarm_stopped"
        private const val ALARM_TITLE_SIGN = "⏰"

        /**
         * Reads the JSON a push carries, the same whichever way it came. Null [content] is a push that
         * would not decrypt or decode: it still says something arrived, and opens the notifications.
         */
        fun of(content: ByteArray?): PushReceipt {
            val json =
                try {
                    content?.let { ContractJson.parseToJsonElement(it.decodeToString()) as? JsonObject }
                } catch (_: SerializationException) {
                    null
                } ?: return Show(unreadable())
            val signal = json["kind"]?.jsonPrimitive?.contentOrNull
            if (signal != null) {
                val alarm = json["alarm_id"]?.jsonPrimitive?.contentOrNull
                return if (signal == ALARM_STOPPED && alarm != null) StopRing(alarm) else Ignore
            }
            val payload =
                try {
                    ContractJson.decodeFromJsonElement(WebPushPayload.serializer(), json)
                } catch (_: SerializationException) {
                    return Show(unreadable())
                } catch (_: IllegalArgumentException) {
                    return Show(unreadable())
                }
            val alarm = payload.alarmId
            if (alarm != null && payload.channel == ALARM_KIND) {
                return Ring(
                    alarm,
                    payload.title
                        ?.removePrefix(ALARM_TITLE_SIGN)
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() },
                )
            }
            return Show(trayOf(payload))
        }

        private fun trayOf(payload: WebPushPayload): TrayNotification {
            val link = payload.url?.takeIf { DeepLink.parse(it) != null } ?: NOTIFICATIONS_LINK
            return TrayNotification(
                tag = payload.tag ?: payload.notificationId?.let { "pai-$it" } ?: link,
                title = payload.title,
                body = payload.body,
                kind = payload.channel?.takeIf { it.isNotBlank() } ?: DEFAULT_KIND,
                link = link,
                unread = payload.unread,
                notificationId = payload.notificationId,
                sessionId = payload.sessionId,
            )
        }

        private fun unreadable() =
            TrayNotification(
                tag = NOTIFICATIONS_LINK,
                title = null,
                body = null,
                kind = DEFAULT_KIND,
                link = NOTIFICATIONS_LINK,
                unread = null,
            )
    }
}
