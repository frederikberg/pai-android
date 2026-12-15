package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Where in the transcript a notification came from. */
@Serializable
data class NotificationAnchor(
    @SerialName("message_id") val messageId: Long,
)

/** The alert half of an alert notification. */
@Serializable
data class NotificationAlert(
    val id: String? = null,
    val key: String,
    val severity: String = "",
    val source: String = "",
    val transition: AlertTransition,
    val active: Boolean = false,
)

/** One row of the feed: an agent push or an alert transition, never both. */
@Serializable
data class PaiNotification(
    val id: String,
    val kind: NotificationKind,
    val title: String = "",
    val body: String = "",
    @SerialName("created_at") val createdAt: String,
    @SerialName("read_at") val readAt: String? = null,
    @SerialName("session_id") val sessionId: String? = null,
    @SerialName("session_title") val sessionTitle: String? = null,
    val anchor: NotificationAnchor? = null,
    val alert: NotificationAlert? = null,
    @SerialName("task_id") val taskId: String? = null,
    @SerialName("task_name") val taskName: String? = null,
    @SerialName("run_slug") val runSlug: String? = null,
    /** The reminder that raised a `reminder` row; [reminderId] is null once it is deleted while [reminderName] stays. */
    @SerialName("reminder_id") val reminderId: String? = null,
    @SerialName("reminder_name") val reminderName: String? = null,
    @SerialName("user_id") val userId: String? = null,
    @SerialName("report_id") val reportId: String? = null,
    @SerialName("todo_id") val todoId: String? = null,
    /** The id of the [NotificationKindInfo] the row belongs to. */
    val channel: String? = null,
    /** Where a todo or report row opens; null means its body is read in place. */
    val url: String? = null,
)

/** The unread count per notification kind id (`NotificationKindInfo.id`). */
typealias UnreadByChannel = Map<String, Int>

@Serializable
data class NotificationsResponse(
    val unread: Int = 0,
    @SerialName("unread_by_channel") val unreadByChannel: UnreadByChannel? = null,
    @SerialName("has_more") val hasMore: Boolean = false,
    val notifications: List<PaiNotification> = emptyList(),
)

@Serializable
data class NotificationSummary(
    val unread: Int = 0,
    @SerialName("unread_by_channel") val unreadByChannel: UnreadByChannel? = null,
)

/** The `notification` event of the account stream. */
@Serializable
data class SseNotificationEvent(
    val notification: PaiNotification,
    val unread: Int = 0,
    @SerialName("unread_by_channel") val unreadByChannel: UnreadByChannel? = null,
    @SerialName("in_use") val inUse: Boolean = false,
    /** Seconds the server holds the push of an arrival the person was away for; absent from older servers. */
    @SerialName("return_window_s") val returnWindowS: Double? = null,
)

/** `POST /api/notifications/read`'s answer: how many rows it marked and, for an all-rows read, which ones. */
@Serializable
data class NotificationsReadResponse(
    val marked: Int = 0,
    val ids: List<String>? = null,
)

/** The `read` event of the account stream: the counts after rows were read elsewhere. */
@Serializable
data class SseNotificationReadEvent(
    val unread: Int = 0,
    @SerialName("unread_by_channel") val unreadByChannel: UnreadByChannel? = null,
)

/**
 * One notification kind as `GET /api/settings` serves it, in the order every client draws them. A
 * device receives it when the kind is on everywhere ([everywhereKey]), the device's tick is on (the id
 * is not in its `muted_channels`), the device is neither paused nor asleep and, unless [pushedInUse],
 * the person is not using a PAI client.
 */
@Serializable
data class NotificationKindInfo(
    val id: String,
    val label: String = "",
    val help: String = "",
    /** The person's boolean key that turns the kind off everywhere, mail included. */
    @SerialName("everywhere_key") val everywhereKey: String,
    /** The person's boolean key for its mail; null for a kind that never mails. */
    @SerialName("mail_key") val mailKey: String? = null,
    @SerialName("pushed_in_use") val pushedInUse: Boolean = false,
    /** Its rows land in the inbox, which draws a filter for each such kind. */
    @SerialName("in_feed") val inFeed: Boolean = false,
    /** The [PaiNotification.kind] values its rows carry; empty when it has none. */
    val kinds: List<NotificationKind> = emptyList(),
    /** The device kinds it can reach; a device of another kind has no tick for it. */
    val reaches: List<PushDeviceKind> = emptyList(),
)

/** `POST /api/notifications/read`'s all-rows form, narrowed to what a filter shows. */
@Serializable
data class NotificationsReadAllBody(
    val all: Boolean = true,
    /** A [NotificationKindInfo.id]. */
    val channel: String? = null,
    /** `only` or `exclude`; valid for the `sessions` channel only. */
    val scheduled: String? = null,
)
