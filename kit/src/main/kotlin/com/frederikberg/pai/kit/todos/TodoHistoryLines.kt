package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.TodoActor
import com.frederikberg.pai.contract.TodoChange
import com.frederikberg.pai.contract.TodoRowEvent
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** One thing a change did to a todo; the app puts it into words. */
sealed interface HistoryLine {
    data object Added : HistoryLine

    /** [from] and [to] are the titles; both null for an encrypted todo. */
    data class Title(
        val from: String? = null,
        val to: String? = null,
    ) : HistoryLine

    data class Description(
        val how: Edit,
    ) : HistoryLine

    data class Status(
        val how: Turn,
    ) : HistoryLine

    /** A field that has a value or none: [from] and [to] are the server's stored forms. */
    data class Value(
        val field: Field,
        val from: String?,
        val to: String?,
    ) : HistoryLine

    data class Someday(
        val on: Boolean,
    ) : HistoryLine

    data class Repeat(
        val how: Edit,
    ) : HistoryLine

    /** [listId] is where it went. */
    data class Moved(
        val listId: String,
    ) : HistoryLine

    data class Parent(
        val under: Boolean,
    ) : HistoryLine

    data object Reordered : HistoryLine

    data class Encryption(
        val on: Boolean,
    ) : HistoryLine

    data class Tag(
        val tagId: String,
        val added: Boolean,
    ) : HistoryLine

    /** A file, link or reminder; [name] is what it is called, when it has a name. */
    data class Part(
        val what: Kind,
        val how: Edit,
        val name: String? = null,
    ) : HistoryLine

    data class Desk(
        val on: Boolean,
    ) : HistoryLine

    enum class Field { Day, Time, Length, Deadline, Lead, Horizon }

    enum class Turn { Ticked, TickedAgain, Dropped, Deleted, Restored, Reopened }

    enum class Edit { Set, Changed, Removed }

    enum class Kind { File, Link, Reminder }
}

/** Who made a change, as far as the reader cares. */
sealed interface HistoryWho {
    data object You : HistoryWho

    data class Person(
        val name: String,
    ) : HistoryWho

    data class Agent(
        val name: String,
    ) : HistoryWho

    data class Calendar(
        val name: String,
    ) : HistoryWho

    data class Automation(
        val name: String,
    ) : HistoryWho

    data object Import : HistoryWho

    /** PAI itself, on its own: closing a day, for one. */
    data object Server : HistoryWho
}

object TodoHistoryLines {
    /** `source` of a change the calendar sync made. */
    private const val CALENDAR = "connector"

    fun who(
        change: TodoChange,
        me: String?,
    ): HistoryWho {
        val actor: TodoActor = change.actor
        return when {
            change.source == CALENDAR -> HistoryWho.Calendar(actor.label)
            actor.kind == "agent" -> HistoryWho.Agent(actor.label)
            actor.kind == "automation" -> HistoryWho.Automation(actor.label)
            actor.kind == "import" -> HistoryWho.Import
            actor.kind == "system" -> HistoryWho.Server
            actor.principal == me -> HistoryWho.You
            else -> HistoryWho.Person(actor.label)
        }
    }

    /** What [change] did to the todo [todoId], each thing once; empty when its events say nothing to a reader. */
    fun of(
        change: TodoChange,
        todoId: String,
    ): List<HistoryLine> = eventsOf(change, todoId).flatMap(::lines).distinct()

    /** Whether [change] is the one that made the todo. */
    fun creates(
        change: TodoChange,
        todoId: String,
    ): Boolean = eventsOf(change, todoId).any { it.entity == "todo" && it.entityId == todoId && it.op == "create" }

    /** How many other todos the same change wrote; undoing it takes those back too. */
    fun others(
        change: TodoChange,
        todoId: String,
    ): Int =
        change.events
            .orEmpty()
            .mapNotNull { it.todoId ?: it.entityId.takeIf { _ -> it.entity == "todo" } }
            .filter { it != todoId }
            .toSet()
            .size

    private fun eventsOf(
        change: TodoChange,
        todoId: String,
    ) = change.events.orEmpty().filter { it.todoId == todoId || (it.entity == "todo" && it.entityId == todoId) }

    private fun lines(event: TodoRowEvent): List<HistoryLine> {
        val row = if (event.op == "delete") event.before else event.after
        val how =
            when (event.op) {
                "create" -> HistoryLine.Edit.Set
                "delete" -> HistoryLine.Edit.Removed
                else -> HistoryLine.Edit.Changed
            }
        return when (event.entity) {
            "todo" -> if (event.op == "create") listOf(HistoryLine.Added) else updates(event)
            "tag_link" ->
                listOfNotNull(row.text("tag_id")?.let { HistoryLine.Tag(it, event.op != "delete") })
            "attachment" -> listOf(HistoryLine.Part(HistoryLine.Kind.File, how, row.text("name")))
            "link" ->
                listOf(
                    HistoryLine.Part(
                        HistoryLine.Kind.Link,
                        how,
                        row.text("label") ?: row.text("target").takeIf { row.text("kind") == "url" },
                    ),
                )
            "nudge" -> listOf(HistoryLine.Part(HistoryLine.Kind.Reminder, how))
            "desk_item" ->
                if (event.op == "update") emptyList() else listOf(HistoryLine.Desk(event.op == "create"))
            else -> emptyList()
        }
    }

    private fun updates(event: TodoRowEvent): List<HistoryLine> {
        val was = event.before ?: JsonObject(emptyMap())
        val now = event.after ?: JsonObject(emptyMap())
        val keys = was.keys + now.keys
        val lines = ArrayList<HistoryLine>()

        fun value(
            field: HistoryLine.Field,
            key: String,
        ) {
            if (key in keys) lines.add(HistoryLine.Value(field, was.text(key), now.text(key)))
        }
        // An encrypted todo's words are envelopes, and its clear columns hold placeholders.
        val encrypting =
            "sealed_title" in keys && (was.text("sealed_title") == null) != (now.text("sealed_title") == null)
        if (encrypting) {
            lines.add(HistoryLine.Encryption(now.text("sealed_title") != null))
        } else {
            if ("sealed_title" in keys) lines.add(HistoryLine.Title())
            if ("title" in keys) lines.add(HistoryLine.Title(was.text("title"), now.text("title")))
            if ("body" in keys) lines.add(HistoryLine.Description(edit(was.text("body"), now.text("body"))))
            if ("sealed_body" in keys && "body" !in keys) {
                lines.add(HistoryLine.Description(HistoryLine.Edit.Changed))
            }
        }
        val turn =
            when (now.text("status")) {
                "done" -> HistoryLine.Turn.Ticked
                "dropped" -> HistoryLine.Turn.Dropped
                "deleted" -> HistoryLine.Turn.Deleted
                "open" -> if (was.text("status") == "deleted") HistoryLine.Turn.Restored else HistoryLine.Turn.Reopened
                else ->
                    HistoryLine.Turn.TickedAgain.takeIf {
                        (now.text("completed_count")?.toIntOrNull() ?: 0) >
                            (was.text("completed_count")?.toIntOrNull() ?: 0)
                    }
            }
        turn?.let { lines.add(HistoryLine.Status(it)) }
        value(HistoryLine.Field.Horizon, "horizon")
        value(HistoryLine.Field.Day, "when_date")
        value(HistoryLine.Field.Time, "when_time")
        value(HistoryLine.Field.Length, "when_minutes")
        if ("someday" in keys) lines.add(HistoryLine.Someday(now.text("someday") == "true"))
        value(HistoryLine.Field.Deadline, "deadline")
        if ("deadline" !in keys) value(HistoryLine.Field.Lead, "deadline_lead_days")
        if ("repeat" in keys) lines.add(HistoryLine.Repeat(edit(was.text("repeat"), now.text("repeat"))))
        if ("list_id" in keys) now.text("list_id")?.let { lines.add(HistoryLine.Moved(it)) }
        if ("parent_id" in keys) lines.add(HistoryLine.Parent(now.text("parent_id") != null))
        if (lines.isEmpty() && "rank" in keys) lines.add(HistoryLine.Reordered)
        return lines
    }

    private fun edit(
        from: String?,
        to: String?,
    ) = when {
        from.isNullOrEmpty() -> HistoryLine.Edit.Set
        to.isNullOrEmpty() -> HistoryLine.Edit.Removed
        else -> HistoryLine.Edit.Changed
    }

    /** A column as text: null for an absent or null one, the JSON of an object. */
    private fun JsonObject?.text(key: String): String? =
        when (val found = this?.get(key)) {
            null, JsonNull -> null
            is JsonPrimitive -> found.contentOrNull
            else -> found.toString()
        }
}
