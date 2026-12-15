package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.SettingsResponse
import com.frederikberg.pai.kit.net.ApiClient
import kotlinx.serialization.json.JsonObject

/** The settings registry: every key the caller may see with its schema, and the caller's own values. */
suspend fun ApiClient.getSettings(): SettingsResponse = send(SettingsResponse.serializer(), "/settings")

/**
 * Writes any subset of the caller's own keys, every one landing or none; a `null` resets a key that
 * is not nullable to its default. Answers the caller's values after the write. A refused write is a
 * 422 naming the key and the rule it broke.
 */
suspend fun ApiClient.patchPersonSettings(patch: JsonObject): JsonObject {
    val answer =
        send(
            JsonObject.serializer(),
            "/settings/person",
            method = "PATCH",
            body = encode(JsonObject.serializer(), patch),
        )
    return answer["person"] as? JsonObject ?: JsonObject(emptyMap())
}
