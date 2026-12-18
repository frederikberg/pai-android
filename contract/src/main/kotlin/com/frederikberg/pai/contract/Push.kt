package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One subscribed browser or distributor endpoint; the endpoint and its keys never travel back. */
@Serializable
data class WebPushSubscriptionSummary(
    val id: String,
    @SerialName("user_agent") val userAgent: String = "",
    @SerialName("created_at") val createdAt: String,
    @SerialName("last_seen_at") val lastSeenAt: String,
    @SerialName("last_success_at") val lastSuccessAt: String? = null,
)

/** What `POST /api/push/subscriptions` answers. */
@Serializable
data class WebPushSubscriptionCreated(
    val id: String,
)

@Serializable
data class WebPushTestResult(
    val delivered: Int = 0,
    val failed: Int = 0,
    val removed: Int = 0,
)

/**
 * What a push carries, the same JSON whether it arrives by Web Push through a helper app or sealed
 * through Google's push service. [channel] is a `NotificationKindInfo.id`; [url] is the path a tap
 * opens. An alarm's ring adds [alarmId]. Every field has a default so a payload that lacks one still
 * reads.
 */
@Serializable
data class WebPushPayload(
    val title: String? = null,
    val body: String? = null,
    val url: String? = null,
    val tag: String? = null,
    val channel: String? = null,
    /** The kind's `pushed_in_use`: the server sends it even while one of the person's devices is in use. */
    @SerialName("pushed_in_use") val pushedInUse: Boolean = false,
    @SerialName("notification_id") val notificationId: String? = null,
    @SerialName("session_id") val sessionId: String? = null,
    val unread: Int? = null,
    @SerialName("alarm_id") val alarmId: String? = null,
)
