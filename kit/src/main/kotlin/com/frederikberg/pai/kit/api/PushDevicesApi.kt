package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.PushDevice
import com.frederikberg.pai.kit.net.ApiClient
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/** The caller's own phones and browsers and what each chose: on or off, paused until a time, a sleep window. */
suspend fun ApiClient.listPushDevices(): List<PushDevice> {
    val answer = send(JsonObject.serializer(), "/push/devices")
    val devices: JsonElement = answer["devices"] ?: return emptyList()
    return ContractJson.decodeFromJsonElement(ListSerializer(PushDevice.serializer()), devices)
}

/** Changes what one of the caller's own devices chose; fields [patch] leaves out stay as they are. */
suspend fun ApiClient.patchPushDevice(
    deviceId: String,
    patch: JsonObject,
) = sendNoContent("/push/devices/$deviceId", "PATCH", body = encode(JsonObject.serializer(), patch))

/**
 * A device's pause as a write: no push until [untilIso] (an ISO 8601 time with its offset), or, with
 * null, the pause ended. Built as an object because a data class would leave the explicit `null` out.
 */
fun pausePatch(untilIso: String?): JsonObject =
    buildJsonObject { put("paused_until", untilIso?.let { JsonPrimitive(it) } ?: JsonNull) }
