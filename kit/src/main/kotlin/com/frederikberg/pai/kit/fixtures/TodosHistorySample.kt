package com.frederikberg.pai.kit.fixtures

import kotlinx.serialization.json.JsonObject

/** Who a change of the sample server is by. */
internal data class SampleActor(
    val principal: String = TodosSample.PRINCIPAL,
    val label: String = TodosSample.ME_NAME,
    val kind: String = "human",
    val source: String = "ios",
)

/** One change as the sample server's history keeps it. */
internal data class SampleChange(
    val id: String,
    val seq: Long,
    val at: String,
    val events: List<JsonObject>,
    val actor: SampleActor = SampleActor(),
    val undoOf: String? = null,
    val undoneBy: String? = null,
) {
    fun about(todoId: String) = events.any { it.str("todo_id") == todoId }

    fun wire(): JsonObject =
        obj(
            "id" to id,
            "seq_first" to seq,
            "seq_last" to seq,
            "actor" to obj("principal" to actor.principal, "kind" to actor.kind, "label" to actor.label),
            "source" to actor.source,
            "session_id" to null,
            "summary" to "",
            "op_count" to 1,
            "undo_of" to undoOf,
            "undone_by" to undoneBy,
            "created_at" to at,
            "events" to events,
        )
}

/** A change that was already there when the run began: [before] is the todo as it was before it. */
internal data class SampleSeed(
    val change: SampleChange,
    val before: SampleTodo,
    /** Nothing was written over it since, so it can still be taken back. */
    val last: Boolean = false,
)

internal object TodosHistorySample {
    /** The columns of a todo the server's events carry. */
    private fun columns(todo: SampleTodo): Map<String, Any?> =
        linkedMapOf(
            "title" to todo.title,
            "body" to todo.body,
            "status" to todo.status,
            "horizon" to listOf("now", "week", "soon", "whenever").indexOf(todo.horizon) + 1,
            "when_date" to todo.date,
            "when_time" to todo.time,
            "when_minutes" to todo.minutes,
            "someday" to todo.someday,
            "deadline" to todo.deadline,
            "deadline_lead_days" to todo.leadDays,
            "repeat" to todo.repeat,
            "list_id" to todo.listId,
            "parent_id" to todo.parentId,
            "sealed_title" to todo.sealedTitle,
            "sealed_body" to todo.sealedBody,
            "completed_count" to todo.completedCount,
        )

    /** The events of one change to a todo: its own row, and what hangs off it. [tagId] names a tag of its list. */
    fun events(
        before: SampleTodo?,
        after: SampleTodo?,
        tagId: (SampleTodo, String) -> String,
    ): List<JsonObject> {
        val todo = after ?: before ?: return emptyList()

        fun event(
            entity: String,
            id: String?,
            op: String,
            was: JsonObject?,
            now: JsonObject?,
        ) = obj(
            "entity" to entity,
            "entity_id" to id,
            "todo_id" to todo.id,
            "list_id" to todo.listId,
            "op" to op,
            "before" to was,
            "after" to now,
        )
        if (before == null) return listOf(event("todo", todo.id, "create", null, obj("title" to todo.title)))
        if (after == null) return listOf(event("todo", todo.id, "delete", obj("title" to todo.title), null))
        val was = columns(before)
        val now = columns(after)
        val changed = was.keys.filter { was[it] != now[it] }
        val row =
            if (changed.isEmpty()) {
                emptyList()
            } else {
                listOf(
                    event(
                        "todo",
                        todo.id,
                        "update",
                        obj(*changed.map { it to was[it] }.toTypedArray()),
                        obj(*changed.map { it to now[it] }.toTypedArray()),
                    ),
                )
            }

        fun tag(
            name: String,
            op: String,
        ): JsonObject {
            val link = obj("tag_id" to tagId(todo, name))
            return event("tag_link", name, op, link.takeIf { op == "delete" }, link.takeIf { op == "create" })
        }

        fun parts(
            entity: String,
            old: List<JsonObject>,
            new: List<JsonObject>,
        ): List<JsonObject> =
            new.filter { it !in old }.map { event(entity, it.str("id"), "create", null, it) } +
                old.filter { it !in new }.map { event(entity, it.str("id"), "delete", it, null) }
        return row +
            (after.tags - before.tags.toSet()).map { tag(it, "create") } +
            (before.tags - after.tags.toSet()).map { tag(it, "delete") } +
            parts("attachment", before.attachments, after.attachments) +
            parts("link", before.links, after.links) +
            parts("nudge", before.nudges, after.nudges)
    }

    /**
     * What happened before the run to the letter about the property tax: the person, an assistant, the calendar
     * and the person they share a household with, newest first.
     */
    fun seeds(
        time: FixtureTime,
        todo: SampleTodo,
        tagId: (SampleTodo, String) -> String,
    ): List<SampleSeed> {
        fun seed(
            number: Int,
            at: String,
            before: SampleTodo,
            after: SampleTodo,
            actor: SampleActor = SampleActor(),
            last: Boolean = false,
        ) = SampleSeed(
            SampleChange(uuid(0xfd, number), number.toLong(), at, events(before, after, tagId), actor),
            before,
            last,
        )
        val untagged = todo.copy(tags = emptyList())
        val tomorrow = todo.copy(date = time.day(1))
        val today = todo.copy(date = time.day(0))
        val short = today.copy(title = "Widerspruch abschicken")
        val made =
            SampleSeed(
                SampleChange(uuid(0xfd, 1), 1, time.at(-9, "09:00"), events(null, short, tagId)),
                short,
            )
        return listOf(
            seed(5, time.ago(100), tomorrow, todo, last = true),
            seed(
                4,
                time.ago(160),
                untagged.copy(date = time.day(1)),
                tomorrow,
                SampleActor(label = "PAI", kind = "agent", source = "mcp"),
            ),
            seed(3, time.at(-1, "18:12"), today, tomorrow, SampleActor(label = "Familie", source = "connector")),
            seed(
                2,
                time.at(-1, "09:30"),
                short,
                today,
                SampleActor(TodosSample.PARTNER, TodosSample.PARTNER_NAME, source = "web"),
            ),
            made,
        )
    }
}
