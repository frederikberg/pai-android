package com.frederikberg.pai.kit.api

import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.MultipartForm
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A file that goes with a report. */
class FeedbackFile(
    val filename: String,
    val contentType: String,
    val bytes: ByteArray,
)

/**
 * Files a report (`POST /api/feedback`, multipart), about the session [sessionId] or about none. [namespace] says
 * which of a guest's spaces a report without a session belongs to. [clientMessageId] makes it idempotent: a retry
 * reuses the id and lands on the same report. Answers whether the server had already taken it.
 */
suspend fun ApiClient.postFeedback(
    sessionId: String?,
    text: String,
    clientMessageId: String,
    namespace: String? = null,
    files: List<FeedbackFile> = emptyList(),
): Boolean {
    val builder =
        MultipartForm
            .Builder()
            .field("text", text)
            .field("client_message_id", clientMessageId)
    sessionId?.let { builder.field("session_id", it) }
    namespace?.let { builder.field("namespace", it) }
    files.forEach { builder.file("files", it.filename, it.contentType, it.bytes) }
    val form = builder.build()
    val answer =
        send(
            JsonObject.serializer(),
            "/feedback",
            method = "POST",
            body = form.bytes,
            contentType = form.contentType,
            timeoutMs = if (files.isEmpty()) null else UPLOAD_TIMEOUT_MS,
        )
    return answer["duplicate"]?.jsonPrimitive?.content == "true"
}

private const val UPLOAD_TIMEOUT_MS = 120_000L
