package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.WatchKey
import com.frederikberg.pai.contract.WatchKeyCreated
import com.frederikberg.pai.kit.net.ApiClient
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The caller's own active watch keys; the secret of a key is never part of the list. */
suspend fun ApiClient.listWatchKeys(): List<WatchKey> = send(ListSerializer(WatchKey.serializer()), "/watch-keys")

/** Mints a key for a watch; the answer is the only time its plain text is served. */
suspend fun ApiClient.createWatchKey(name: String): WatchKeyCreated =
    send(
        WatchKeyCreated.serializer(),
        "/watch-keys",
        method = "POST",
        body = encode(JsonObject.serializer(), buildJsonObject { put("name", name) }),
    )

/** Revokes one of the caller's own keys; the watch holding it stops working. */
suspend fun ApiClient.revokeWatchKey(keyId: String) = sendNoContent("/watch-keys/$keyId", "DELETE")
