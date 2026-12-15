package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.NotificationKindInfo
import com.frederikberg.pai.contract.PushDevice
import com.frederikberg.pai.contract.PushDevicePatch
import com.frederikberg.pai.contract.SettingsResponse
import com.frederikberg.pai.contract.WebPushSubscriptionCreated
import com.frederikberg.pai.contract.WebPushSubscriptionSummary
import com.frederikberg.pai.contract.WebPushTestResult
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** The server's public VAPID key, or null while none has been generated (a 404). */
suspend fun ApiClient.getVapidKey(): String? =
    try {
        send(JsonObject.serializer(), "/push/vapid-key")["key"]?.jsonPrimitive?.contentOrNull
    } catch (e: ApiError) {
        if (e.statusCode == 404) null else throw e
    }

/** Makes sure a key exists and answers it; the same key on every later call. */
suspend fun ApiClient.ensureVapidKey(): String =
    checkNotNull(
        send(JsonObject.serializer(), "/push/vapid-key", method = "POST")["key"]?.jsonPrimitive?.contentOrNull,
    ) {
        "the answer carries no key"
    }

/**
 * Registers (or updates, by endpoint) a Web Push endpoint for the caller's own feed. [platform]
 * `android` ties the subscription to this sign-in, so the server deletes it when the sign-in ends,
 * and lets alarms reach it.
 */
suspend fun ApiClient.createPushSubscription(
    endpoint: String,
    p256dh: String,
    auth: String,
    userAgent: String? = null,
    platform: String? = null,
): WebPushSubscriptionCreated {
    val body: JsonObject =
        buildJsonObject {
            put("endpoint", endpoint)
            put(
                "keys",
                buildJsonObject {
                    put("p256dh", p256dh)
                    put("auth", auth)
                },
            )
            userAgent?.let { put("user_agent", it) }
            platform?.let { put("platform", it) }
        }
    return send(
        WebPushSubscriptionCreated.serializer(),
        "/push/subscriptions",
        method = "POST",
        body = encode(JsonObject.serializer(), body),
    )
}

suspend fun ApiClient.listPushSubscriptions(): List<WebPushSubscriptionSummary> =
    send(ListSerializer(WebPushSubscriptionSummary.serializer()), "/push/subscriptions")

suspend fun ApiClient.deletePushSubscription(subscriptionId: String) =
    sendNoContent("/push/subscriptions/$subscriptionId", "DELETE")

/** Sends a test push to the caller's own subscriptions. */
suspend fun ApiClient.sendTestPush(): WebPushTestResult =
    send(WebPushTestResult.serializer(), "/push/test", method = "POST")

/** Where a phone with Google Play services registers its push token, and the app name it registers under. */
data class PushRelay(
    val url: String,
    val app: String,
)

suspend fun ApiClient.getPushRelay(): PushRelay {
    val body = send(JsonObject.serializer(), "/push/relay")
    val url = checkNotNull(body["url"]?.jsonPrimitive?.contentOrNull) { "the answer carries no url" }
    val app = checkNotNull(body["app"]?.jsonPrimitive?.contentOrNull) { "the answer carries no app" }
    return PushRelay(url, app)
}

/**
 * Registers, or renews by [installationId], a phone that takes push through Google's service and the
 * relay: the relay's [ticket] for its token and the base64 [contentKey] every push is sealed with.
 */
suspend fun ApiClient.registerNativePush(
    installationId: String,
    ticket: String,
    contentKey: String,
    userAgent: String? = null,
): WebPushSubscriptionCreated {
    val body: JsonObject =
        buildJsonObject {
            put("installation_id", installationId)
            put("ticket", ticket)
            put("content_key", contentKey)
            userAgent?.let { put("user_agent", it) }
        }
    return send(
        WebPushSubscriptionCreated.serializer(),
        "/push/native",
        method = "POST",
        body = encode(JsonObject.serializer(), body),
    )
}

@Serializable
private class PushDevices(
    val devices: List<PushDevice> = emptyList(),
)

/** The caller's own phones and browsers, this phone marked `this_device`. */
suspend fun ApiClient.listPushDevices(): List<PushDevice> = send(PushDevices.serializer(), "/push/devices").devices

/** Changes what one of the caller's own devices chose; a field left null stays as it is. */
suspend fun ApiClient.updatePushDevice(
    deviceId: String,
    patch: PushDevicePatch,
) {
    send(
        JsonObject.serializer(),
        "/push/devices/$deviceId",
        method = "PATCH",
        body = encode(PushDevicePatch.serializer(), patch),
    )
}

/** The notification kinds the caller has, in the order they are drawn. */
suspend fun ApiClient.getNotificationKinds(): List<NotificationKindInfo> =
    send(SettingsResponse.serializer(), "/settings").notificationKinds
