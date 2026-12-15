package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.NotificationSummary
import com.frederikberg.pai.contract.NotificationsReadResponse
import com.frederikberg.pai.contract.NotificationsResponse
import com.frederikberg.pai.contract.PaiNotification
import com.frederikberg.pai.kit.net.ApiClient
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** The row kinds beyond `agent` and `alert` this client draws; without it the server serves them as plain agent rows. */
const val ACCEPT_KINDS = "reminder,todo,report"

/** How a feed read or a mark-read treats rows raised by scheduled runs; valid under the `sessions` channel only. */
enum class ScheduledChoice(
    val wire: String,
) {
    Only("only"),
    Exclude("exclude"),
}

/**
 * The feed, newest first. [beforeId] pages backwards by id; [unreadOnly] keeps rows not yet read;
 * [channel] narrows to one notification kind (a `NotificationKindInfo.id`), [scheduled] to scheduled
 * runs or the rest, which only the `sessions` channel takes.
 */
suspend fun ApiClient.listNotifications(
    limit: Int? = null,
    beforeId: String? = null,
    channel: String? = null,
    scheduled: ScheduledChoice? = null,
    unreadOnly: Boolean = false,
): NotificationsResponse =
    send(
        NotificationsResponse.serializer(),
        "/notifications",
        query =
            query(
                "limit" to limit,
                "before_id" to beforeId,
                "channel" to channel,
                "scheduled" to scheduled?.wire,
                "accept_kinds" to ACCEPT_KINDS,
                "unread" to (if (unreadOnly) "only" else null),
            ),
    )

/** The cheap poll that heals a missed stream event. */
suspend fun ApiClient.getNotificationSummary(): NotificationSummary =
    send(NotificationSummary.serializer(), "/notifications/summary")

suspend fun ApiClient.getNotification(id: String): PaiNotification =
    send(PaiNotification.serializer(), "/notifications/$id")

/**
 * What marking read names: specific rows, every unread row (narrowed to one [channel] and, under
 * `sessions`, to a [scheduled] choice), or every unread row of one session.
 */
sealed interface ReadTarget {
    data class Ids(
        val ids: List<String>,
    ) : ReadTarget

    data class All(
        val channel: String? = null,
        val scheduled: ScheduledChoice? = null,
    ) : ReadTarget

    data class OfSession(
        val sessionId: String,
    ) : ReadTarget
}

/** Marks notifications read; answers how many rows changed and which, so an undo can name them. */
suspend fun ApiClient.markNotificationsRead(target: ReadTarget): NotificationsReadResponse {
    val body: JsonObject =
        when (target) {
            is ReadTarget.Ids -> buildJsonObject { put("ids", JsonArray(target.ids.map(::JsonPrimitive))) }
            is ReadTarget.All ->
                buildJsonObject {
                    put("all", true)
                    target.channel?.let { put("channel", it) }
                    target.scheduled?.let { put("scheduled", it.wire) }
                }
            is ReadTarget.OfSession -> buildJsonObject { put("session_id", target.sessionId) }
        }
    return send(
        NotificationsReadResponse.serializer(),
        "/notifications/read",
        method = "POST",
        body = encode(JsonObject.serializer(), body),
    )
}

/** Marks specific read notifications unread again; answers how many rows changed. */
suspend fun ApiClient.markNotificationsUnread(ids: List<String>): Int =
    markedCount(
        send(
            JsonObject.serializer(),
            "/notifications/unread",
            method = "POST",
            body = encode(JsonObject.serializer(), buildJsonObject { put("ids", JsonArray(ids.map(::JsonPrimitive))) }),
        ),
    )

private fun markedCount(answer: JsonObject): Int = answer["marked"]?.jsonPrimitive?.intOrNull ?: 0
