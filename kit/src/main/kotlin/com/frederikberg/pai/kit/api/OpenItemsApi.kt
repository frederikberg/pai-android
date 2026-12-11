package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemResponse
import com.frederikberg.pai.contract.OpenItemsResponse
import com.frederikberg.pai.kit.net.ApiClient
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Every open, non-expired decision and suggestion of the caller's namespaces, with the open counts of both kinds. */
suspend fun ApiClient.getOpenItems(): OpenItemsResponse = send(OpenItemsResponse.serializer(), "/open-items")

/** One session's items in every state, closed ones included: what the cards inside its replies draw. */
suspend fun ApiClient.getSessionOpenItems(sessionId: String): OpenItemsResponse =
    send(OpenItemsResponse.serializer(), "/open-items", query = query("state" to "all", "owner" to sessionId))

/**
 * Stores [pick] on the item, or clears it with null; refused with 409 once the item is closed. The
 * body always names `pick`, null included: an omitted key is refused.
 */
suspend fun ApiClient.pickOpenItem(
    id: String,
    pick: String?,
): OpenItem =
    send(
        OpenItemResponse.serializer(),
        "/open-items/$id/pick",
        method = "PUT",
        body = encode(JsonObject.serializer(), JsonObject(mapOf("pick" to (pick?.let(::JsonPrimitive) ?: JsonNull)))),
    ).item

/** Closes the item as `dismissed`. */
suspend fun ApiClient.dismissOpenItem(id: String): OpenItem = writeOpenItem(id, "dismiss")

/** Makes a todo of the item (the server writes it) and closes the item as `todo`. */
suspend fun ApiClient.todoOpenItem(id: String): OpenItem = writeOpenItem(id, "todo")

/** Brings a dismissed or todo'd item back to open. */
suspend fun ApiClient.reopenOpenItem(id: String): OpenItem = writeOpenItem(id, "reopen")

private suspend fun ApiClient.writeOpenItem(
    id: String,
    action: String,
): OpenItem = send(OpenItemResponse.serializer(), "/open-items/$id/$action", method = "POST").item
