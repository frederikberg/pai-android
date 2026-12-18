package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.ForkResponse
import com.frederikberg.pai.contract.ImageText
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.MultipartForm
import com.frederikberg.pai.kit.net.RawBody
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** `GET /api/session/{id}/attachment?path=`: the bytes of a file named by a path on the session's machine. */
suspend fun ApiClient.getSessionAttachment(
    sessionId: String,
    path: String,
): RawBody = sendRaw("/session/$sessionId/attachment", listOf("path" to path))

/** `GET /api/session/{id}/attachment/text?path=`: reads the text of a picture the session names, now. */
suspend fun ApiClient.getSessionAttachmentText(
    sessionId: String,
    path: String,
): ImageText = send(ImageText.serializer(), "/session/$sessionId/attachment/text", query = listOf("path" to path))

/**
 * Stores where the reader stopped. [atBottom] says the position was taken at the live edge, and then
 * [messageId] is the newest message seen there. Answers the server's time for the save.
 */
suspend fun ApiClient.putReadPosition(
    sessionId: String,
    messageId: Long?,
    offsetPx: Int?,
    atBottom: Boolean,
): String? {
    val body =
        buildJsonObject {
            if (messageId != null) put("message_id", messageId) else put("message_id", JsonNull)
            if (offsetPx != null) put("offset_px", offsetPx) else put("offset_px", JsonNull)
            put("at_bottom", atBottom)
        }
    val answer =
        send(
            JsonObject.serializer(),
            "/session/$sessionId/read-position",
            method = "PUT",
            body = encode(JsonObject.serializer(), body),
        )
    return (answer["saved_at"] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content
}

/** What happens to a session from one of its messages. */
enum class ForkAction(
    val wire: String,
) {
    /** A new session with the conversation up to and including the message; this one stays. */
    Clone("clone"),

    /** This session continues from the message; everything after it is removed. */
    Reset("reset"),
}

/** `POST /api/session/{id}/clone` or `/reset` from [messageId]. A refusal is an `ApiError` carrying the server's words. */
suspend fun ApiClient.forkSession(
    sessionId: String,
    messageId: Long,
    action: ForkAction,
): ForkResponse =
    send(
        ForkResponse.serializer(),
        "/session/$sessionId/${action.wire}",
        method = "POST",
        body = encode(JsonObject.serializer(), buildJsonObject { put("message_id", messageId) }),
    )

/**
 * Files a report about a session (`POST /api/feedback`, multipart). [clientMessageId] makes it
 * idempotent: a retry reuses the id and lands on the same report. Answers whether the server had
 * already taken it.
 */
suspend fun ApiClient.postFeedback(
    sessionId: String,
    text: String,
    clientMessageId: String,
): Boolean {
    val form =
        MultipartForm
            .Builder()
            .field("text", text)
            .field("session_id", sessionId)
            .field("client_message_id", clientMessageId)
            .build()
    val answer =
        send(JsonObject.serializer(), "/feedback", method = "POST", body = form.bytes, contentType = form.contentType)
    return answer["duplicate"]?.jsonPrimitive?.content == "true"
}

/** `GET /api/session/{id}/export`: the transcript as one JSON file, named by the server. */
suspend fun ApiClient.exportSession(sessionId: String): RawBody = sendRaw("/session/$sessionId/export")
