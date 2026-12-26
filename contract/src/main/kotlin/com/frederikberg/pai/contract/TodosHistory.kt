package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/*
 * The history of a todo (`GET /todos/changes`), from the same OpenAPI document as `Todos.kt`.
 */

/** Who made a change; [kind] is `human`, `agent`, `automation`, `import` or `system`. */
@Serializable
data class TodoActor(
    val principal: String = "",
    val kind: String = "human",
    val label: String = "",
)

/**
 * One row a change wrote. [before] and [after] are the columns that differ, as the server stores them; [entity] is
 * `todo`, `tag_link`, `link`, `attachment`, `nudge`, `desk_item`, `completion`, ...
 */
@Serializable
data class TodoRowEvent(
    val entity: String,
    @SerialName("entity_id") val entityId: String = "",
    @SerialName("todo_id") val todoId: String? = null,
    val op: String = "update",
    val before: JsonObject? = null,
    val after: JsonObject? = null,
)

/** One operation, one Undo. [source] is where it was made: `web`, `ios`, `connector` (the calendar), `mcp`, ... */
@Serializable
data class TodoChange(
    val id: String,
    @SerialName("seq_last") val seqLast: Long = 0,
    val actor: TodoActor = TodoActor(),
    val source: String = "",
    val summary: String = "",
    @SerialName("undo_of") val undoOf: String? = null,
    @SerialName("undone_by") val undoneBy: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    val events: List<TodoRowEvent>? = null,
)

/** Newest first; [nextBeforeSeq] asks for the older ones, null when there are none. */
@Serializable
data class TodoChangesAnswer(
    val changes: List<TodoChange> = emptyList(),
    @SerialName("next_before_seq") val nextBeforeSeq: Long? = null,
)
