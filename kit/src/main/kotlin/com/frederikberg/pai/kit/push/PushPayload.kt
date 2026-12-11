package com.frederikberg.pai.kit.push

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.kit.nav.DeepLink
import com.frederikberg.pai.kit.notifications.Arrival
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/**
 * What the server sends by Web Push. Every notification carries [title], [body], [url] and [tag]; a
 * newer server adds [channel], [notificationId], [sessionId] and the badge ([unread]), which are used
 * when present and never required. A payload with a [kind] and no title is a signal, not something to
 * show: today only `alarm_stopped`, naming the alarm whose ring to withdraw.
 */
@Serializable
data class PushPayload(
    val title: String? = null,
    val body: String? = null,
    val url: String? = null,
    val tag: String? = null,
    val channel: String? = null,
    @SerialName("notification_id") val notificationId: String? = null,
    @SerialName("session_id") val sessionId: String? = null,
    val unread: Int? = null,
    val kind: String? = null,
    @SerialName("alarm_id") val alarmId: String? = null,
) {
    companion object {
        /** The payload, or null for content that is not the expected JSON. */
        fun parse(content: ByteArray): PushPayload? =
            try {
                ContractJson.decodeFromString(serializer(), content.decodeToString())
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
    }
}

/** The system channels a notification is filed under, by the server's channel id; anything else is [DEFAULT]. */
object PushChannels {
    const val DEFAULT = "default"
    const val ALERTS = "alerts"
    const val REMINDERS = "reminders"
    const val ALARM = "alarm"

    val known = setOf(DEFAULT, ALERTS, REMINDERS, ALARM)

    fun of(channel: String?): String = channel?.takeIf { it in known } ?: DEFAULT
}

/** One notification for the system tray, decided in full before Android is asked to draw it. */
data class TrayNotification(
    /** Replaces an earlier notification with the same tag: one per feed row, one per alarm. */
    val tag: String,
    /** Null shows the app's name. */
    val title: String?,
    val body: String?,
    val channel: String,
    /** What a tap opens, in a form [DeepLink.parse] reads. */
    val link: String,
    /** The feed row, when known: what Mark read marks. */
    val notificationId: String?,
    /** The session, when known: where Reply sends. */
    val sessionId: String?,
    /** The person's unread count, for the launcher badge, when the server sent it. */
    val unread: Int?,
)

/** What one push comes to on this phone. */
sealed interface PushAction {
    data class Show(
        val notification: TrayNotification,
    ) : PushAction

    /** The app is on screen: the banner shows it instead of the tray. */
    data class Banner(
        val arrival: Arrival,
    ) : PushAction

    /** Takes back the tray notification with this tag. */
    data class Withdraw(
        val tag: String,
    ) : PushAction

    /** Nothing to show: signed out, or a signal this build does not act on. */
    data object Ignore : PushAction

    companion object {
        /**
         * Decides what [payload] (null: content that did not decrypt or decode) does. Nothing reaches a
         * phone that is signed out. While the app is on screen the banner takes a notification's place,
         * except an alarm's, which must ring wherever the person is.
         */
        fun of(
            payload: PushPayload?,
            signedIn: Boolean,
            inFront: Boolean,
        ): PushAction {
            if (!signedIn) return Ignore
            if (payload == null) return Show(unreadable())
            if (payload.kind != null || payload.title == null) {
                val alarm = payload.alarmId
                return if (payload.kind == ALARM_STOPPED && alarm != null) Withdraw(alarmTag(alarm)) else Ignore
            }
            val tray = trayOf(payload)
            if (inFront && tray.channel != PushChannels.ALARM) {
                return Banner(Arrival(tray.notificationId ?: tray.tag, payload.title))
            }
            return Show(tray)
        }

        private fun trayOf(payload: PushPayload): TrayNotification {
            val url = payload.url
            val parsed = url?.let(DeepLink::parse)
            val notificationId = payload.notificationId ?: (parsed as? DeepLink.Notification)?.id
            val sessionId =
                payload.sessionId
                    ?: (parsed as? DeepLink.Notification)?.sessionId
                    ?: (parsed as? DeepLink.Session)?.id
            val link =
                when {
                    url != null && parsed != null -> url
                    notificationId != null && sessionId != null -> "/session/$sessionId?n=$notificationId"
                    notificationId != null -> "/apps/notifications?a=$notificationId"
                    else -> NOTIFICATIONS_LINK
                }
            return TrayNotification(
                tag = payload.tag ?: notificationId?.let { "pai-$it" } ?: link,
                title = payload.title,
                body = payload.body,
                channel = PushChannels.of(payload.channel),
                link = link,
                notificationId = notificationId,
                sessionId = sessionId,
                unread = payload.unread,
            )
        }

        /** Content that could not be read still says something arrived, and opens the feed. */
        private fun unreadable() =
            TrayNotification(
                tag = NOTIFICATIONS_LINK,
                title = null,
                body = null,
                channel = PushChannels.DEFAULT,
                link = NOTIFICATIONS_LINK,
                notificationId = null,
                sessionId = null,
                unread = null,
            )

        /** The tag the server gives an alarm's ring, so its stop finds it. */
        fun alarmTag(alarmId: String) = "pai-alarm-$alarmId"

        const val NOTIFICATIONS_LINK = "pai://notifications"
        private const val ALARM_STOPPED = "alarm_stopped"
    }
}
