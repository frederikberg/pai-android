package com.frederikberg.pai.kit.api

import com.frederikberg.pai.kit.net.ApiClient
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Says whether this app, named by [clientId], is in use right now; while any client is, nothing is pushed. */
suspend fun ApiClient.reportPresence(
    clientId: String,
    active: Boolean,
) = sendNoContent(
    "/presence",
    "POST",
    body =
        encode(
            JsonObject.serializer(),
            buildJsonObject {
                put("client_id", clientId)
                put("active", active)
            },
        ),
)
