package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.kit.drafts.PickedFile
import com.frederikberg.pai.kit.net.ApiClient
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.security.MessageDigest
import java.util.UUID

/** Hands [file]'s bytes to the server for a todo to refer to and answers their name there; sending them again changes nothing. */
suspend fun ApiClient.putTodoBlob(file: PickedFile): String {
    val sha = MessageDigest.getInstance("SHA-256").digest(file.bytes).joinToString("") { "%02x".format(it) }
    sendNoContent("/todos/blobs/$sha", "PUT", body = file.bytes, contentType = file.contentType)
    return sha
}

/** Longer than this and the title is no title: the whole text goes into the description. */
private const val TITLE_CHARS = 200

/** The title a shared text gives a todo: its first line with something on it. */
fun sharedTodoTitle(text: String?): String =
    text
        ?.lineSequence()
        ?.map { it.trim() }
        ?.firstOrNull { it.isNotEmpty() }
        .orEmpty()
        .take(TITLE_CHARS)

/**
 * Creates one todo from what another app shared, and answers its id. The files go up first, so a todo never stands
 * there without them; what the title does not say of [text] is the description.
 */
suspend fun TodosStore.createShared(
    api: ApiClient,
    title: String,
    text: String?,
    listId: String?,
    files: List<PickedFile>,
): String {
    val blobs = files.map { it to api.putTodoBlob(it) }
    val id = UUID.randomUUID().toString()
    val body = text?.trim()?.takeIf { it.isNotEmpty() && it != title.trim() }
    val create: JsonObject =
        buildJsonObject {
            put("op", "todo.create")
            put("id", id)
            put("title", title.trim())
            listId?.let { put("list", it) }
            body?.let { put("body", it) }
        }
    val attach =
        blobs.map { (file, blob) ->
            buildJsonObject {
                put("op", "attachment.add")
                put("id", UUID.randomUUID().toString())
                put("todo", id)
                put("blob", blob)
                put("name", file.filename.take(255).ifBlank { "file" })
            }
        }
    submit(listOf(create) + attach, "Shared from another app")
    return id
}
