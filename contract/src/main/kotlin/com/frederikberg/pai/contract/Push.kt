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
