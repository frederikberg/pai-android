package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/*
 * What the page of todos, the desk and adding read of the Todos wire, from the same OpenAPI document as `Todos.kt`.
 */

/** A file of a todo; its bytes are at [url]. */
@Serializable
data class TodoAttachment(
    val id: String,
    val name: String = "",
    @SerialName("content_type") val contentType: String = "",
    val size: Long = 0,
    val url: String = "",
    val width: Int? = null,
    val height: Int? = null,
)

/** How a todo comes back. [unit] is `day`, `week`, `month` or `year`; [on] the weekdays or the day of the month. */
@Serializable
data class TodoRepeat(
    val every: Int = 1,
    val unit: String = "day",
    val mode: String = "schedule",
    val on: JsonElement? = null,
    val until: String? = null,
    @SerialName("anchor_day") val anchorDay: Int? = null,
    /** A round nobody ticked is passed over at the end of its day. */
    @SerialName("skip_missed") val skipMissed: Boolean = false,
)

/** [day] is `today` or `none`. */
@Serializable
data class TodoViewDefaults(
    val tags: List<String>? = null,
    val horizon: TodoHorizon? = null,
    val list: String? = null,
    @SerialName("when") val day: String? = null,
    val desk: Boolean? = null,
    val parent: String? = null,
)

/** One place on the desk: a todo, or the heading of a section (`divider`). */
@Serializable
data class TodoDeskItem(
    val id: String,
    val kind: String = "todo",
    @SerialName("todo_id") val todoId: String? = null,
    val title: String? = null,
) {
    val isSection: Boolean get() = kind == "divider"
}

/** The desk in its order with its todos by id. */
@Serializable
data class TodayAnswer(
    val day: String = "",
    val desk: List<TodoDeskItem> = emptyList(),
    val todos: Map<String, Todo> = emptyMap(),
    val seq: Long = 0,
)

/** What the server read from a typed line, field by field; null or empty where the line said nothing. */
@Serializable
data class TodoParseFields(
    @SerialName("when") val day: TodoWhen? = null,
    val deadline: TodoDeadline? = null,
    val horizon: TodoHorizon? = null,
    val someday: Boolean = false,
    val tags: List<String> = emptyList(),
    val list: String? = null,
    val parent: String? = null,
    val desk: Boolean = false,
    val repeat: TodoRepeat? = null,
    val nudges: List<JsonObject> = emptyList(),
)

@Serializable
data class TodoComposeRequest(
    val text: String,
    val list: String? = null,
)

/** The todos a model read out of plain words, as `todo.create` ops nobody has sent yet. */
@Serializable
data class TodoComposeAnswer(
    val ops: List<JsonObject> = emptyList(),
)

/** Bytes the server holds, named by their hash, for an `attachment.add` to refer to. */
@Serializable
data class TodoBlob(
    val sha256: String,
    val size: Long = 0,
    @SerialName("content_type") val contentType: String = "",
)
