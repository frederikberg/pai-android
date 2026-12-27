package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoAttachment
import com.frederikberg.pai.contract.TodoBlob
import com.frederikberg.pai.contract.TodoDeadline
import com.frederikberg.pai.contract.TodoHorizon
import com.frederikberg.pai.contract.TodoLink
import com.frederikberg.pai.contract.TodoRepeat
import com.frederikberg.pai.contract.TodoViewDefaults
import com.frederikberg.pai.contract.TodoWhen
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate

/*
 * Everything the page of one todo changes. Each function is one change, drawn at once, and answers the id an Undo
 * takes back.
 */

/** Plans [todo] for [day], or takes the day away; with it go its repeat and the reminders that count from it. */
fun TodosStore.setDay(
    todo: Todo,
    day: TodoWhen?,
): String {
    val value =
        if (day == null) {
            JsonNull
        } else {
            buildJsonObject {
                put("date", day.date)
                // Said even when there is none: a length left out would keep the one the server has.
                day.time?.let {
                    put("time", it)
                    put("minutes", day.minutes?.let(::JsonPrimitive) ?: JsonNull)
                }
            }
        }
    return set(todo, "Day changed", "when" to value)
}

fun TodosStore.setSomeday(todo: Todo): String = set(todo, "Set to someday", "someday" to JsonPrimitive(true))

fun TodosStore.setDeadline(
    todo: Todo,
    deadline: TodoDeadline?,
): String = set(todo, "Deadline changed", "deadline" to TodoOps.json(deadline))

fun TodosStore.setHorizon(
    todo: Todo,
    horizon: TodoHorizon,
): String = set(todo, "How soon changed", "horizon" to JsonPrimitive(horizon.raw))

/** Repeats [todo] by [rule]. One without a day starts with the rule's first day from today on. */
fun TodosStore.setRepeat(
    todo: Todo,
    rule: TodoRepeat?,
): String {
    val start = if (rule != null && todo.whenDay == null) TodoRepeats.firstDay(rule, LocalDate.parse(today())) else null
    return set(
        todo,
        if (rule == null) "Repeat stopped" else "Repeat changed",
        *listOfNotNull(
            start?.let { "when" to TodoOps.json(TodoWhen(it.toString())) },
            "repeat" to TodoRepeats.json(rule),
        ).toTypedArray(),
    )
}

fun TodosStore.setTags(
    todo: Todo,
    add: Set<String>,
    remove: Set<String>,
): String = submit(listOf(TodoOps.tags(todo.id, add, remove)), "Tags changed")

fun TodosStore.moveToList(
    todo: Todo,
    list: String,
): String = submit(listOf(TodoOps.moveToList(todo.id, list)), "Moved to another list")

/** Makes [todo] a subtask of [parent], in that one's list, or a todo of its own when [parent] is null. */
fun TodosStore.moveUnder(
    todo: Todo,
    parent: Todo?,
): String {
    val to = parent?.let { JsonPrimitive(it.id) } ?: JsonNull
    return submit(
        listOf(TodoOps.on("todo.move", todo.id, "parent" to to)),
        if (parent == null) "Made a todo of its own" else "Moved under another todo",
    )
}

/** Puts [todo] on top of the desk or takes it off. */
fun TodosStore.setOnDesk(
    todo: Todo,
    on: Boolean,
): String =
    submit(
        listOf(if (on) TodoOps.deskAdd(todo.id, TodoPosition.First) else TodoOps.deskRemove(todo.id)),
        if (on) "Put on the desk" else "Taken off the desk",
    )

fun TodosStore.delete(todo: Todo): String = submit(listOf(TodoOps.delete(todo.id)), "Deleted")

fun TodosStore.restore(todo: Todo): String = submit(listOf(TodoOps.on("todo.restore", todo.id)), "Restored")

/** Closes [todo] as not done. */
fun TodosStore.drop(todo: Todo): String =
    submit(
        listOf(TodoOps.on("todo.complete", todo.id, "as" to JsonPrimitive("dropped"))),
        "Won't do: ${loggedTitle(todo)}",
    )

/** Ticks [todo] as done on [day], a day gone by: midday, so the day holds in every time zone. */
fun TodosStore.doneOn(
    todo: Todo,
    day: LocalDate,
): String =
    submit(
        listOf(TodoOps.on("todo.complete", todo.id, "at" to JsonPrimitive("${day}T12:00:00+00:00"))),
        "Done on an earlier day",
    )

/** Passes over this round of a repeating todo. */
fun TodosStore.skip(todo: Todo): String = submit(listOf(TodoOps.on("todo.skip", todo.id)), "Skipped this time")

/**
 * A second todo like [todo] with those of its [children] that were not dropped, all of them open. Files and reminders
 * are not taken along. An encrypted one is copied as the envelopes it consists of.
 */
fun TodosStore.duplicate(
    todo: Todo,
    children: List<Todo>,
): String {
    val id = newId()
    return submit(
        listOf(
            JsonObject(copyOf(todo, id, todo.parentId) + ("position" to TodoOps.json(TodoPosition.After(todo.id)))),
        ) +
            children.filter { it.status.raw in COPIED }.map { copyOf(it, newId(), id) },
        "Duplicated",
    )
}

private val COPIED = setOf("open", "done")

private fun copyOf(
    todo: Todo,
    id: String,
    parent: String?,
): JsonObject =
    buildJsonObject {
        put("op", "todo.create")
        put("id", id)
        put("title", todo.title)
        put("list", todo.listId)
        parent?.let { put("parent", it) }
        todo.sealedTitle?.let { put("sealed_title", it) }
        todo.sealedBody?.let { put("sealed_body", it) }
        if (todo.sealedTitle == null) todo.body?.takeIf { it.isNotBlank() }?.let { put("body", it) }
        todo.whenDay?.let { put("when", TodoOps.json(it)) }
        todo.deadline?.let { put("deadline", TodoOps.json(it)) }
        todo.repeat?.let { put("repeat", it) }
        put("horizon", todo.horizon.raw)
        if (todo.someday) put("someday", true)
        if (todo.tags.isNotEmpty()) put("tags", TodoOps.strings(todo.tags))
    }

/** Adds [title] under [todo], as the last of its subtasks. */
fun TodosStore.addSubtask(
    todo: Todo,
    line: NewTodo,
): Added? =
    add(
        line.copy(
            place =
                AddPlace(TodoViewDefaults(parent = todo.id), listId = todo.listId),
        ),
    )

/** Gives [todo] the file [name] whose bytes the server holds as [blob]. */
fun TodosStore.attach(
    todo: Todo,
    name: String,
    blob: TodoBlob,
): String {
    val named = name.trim().take(FILE_NAME_CHARS).ifEmpty { "file" }
    return submit(listOf(TodoOps.attach(todo.id, newId(), blob.sha256, named)), "Added a file")
}

fun TodosStore.removeFile(file: TodoAttachment): String =
    submit(listOf(part("attachment.remove", file.id)), "Removed a file")

/** Points [todo] at the session [sessionId]. */
fun TodosStore.linkSession(
    todo: Todo,
    sessionId: String,
    title: String?,
): String {
    val fields =
        listOfNotNull(
            "id" to JsonPrimitive(newId()),
            "kind" to JsonPrimitive("session"),
            "target" to JsonPrimitive(sessionId),
            title?.takeIf { it.isNotBlank() }?.let { "label" to JsonPrimitive(it.take(LABEL_CHARS)) },
        )
    return submit(listOf(TodoOps.on("link.add", todo.id, *fields.toTypedArray())), "Linked a session")
}

fun TodosStore.removeLink(link: TodoLink): String = submit(listOf(part("link.remove", link.id)), "Removed a link")

/** What became of [saveBody]. */
enum class BodySave {
    /** Queued, or nothing to do. */
    Taken,

    /** The save before it is with the server right now: ask again when that has ended. */
    Later,

    /** An encrypted todo this phone holds no key for. */
    Impossible,
}

/**
 * Keeps [text] as the description of [todo]. It names the text it was written over, so one changed elsewhere is not
 * overwritten unseen: the server refuses, and the words wait in [TodosState.unsaved]. [over]: the person said that
 * theirs counts. A save that still waits on this phone is replaced by the newer one.
 */
fun TodosStore.saveBody(
    todo: Todo,
    text: String,
    over: Boolean = false,
): BodySave {
    val now = state.value
    if (TodoRows.bodyOf(todo, now) == text && !over) return BodySave.Taken
    val sealed = if (now.latest(todo).sealedTitle != null) seal("body", text) ?: return BodySave.Impossible else null
    val base =
        when (val waiting = makeRoomForBody(todo.id)) {
            TodosStore.WaitingBody.Sending -> return BodySave.Later
            TodosStore.WaitingBody.None -> todo.bodyHash.takeIf { it.length == HASH_CHARS }
            is TodosStore.WaitingBody.Taken -> waiting.op.text("if_body_hash")
        }
    val fields =
        listOfNotNull(
            if (sealed != null) "sealed" to JsonPrimitive(sealed) else "set" to JsonPrimitive(text),
            base?.takeIf { !over }?.let { "if_body_hash" to JsonPrimitive(it) },
        )
    submit(
        listOf(TodoOps.on("todo.body", todo.id, *fields.toTypedArray())),
        "Description changed",
        words = if (sealed != null) mapOf(sealed to text) else emptyMap(),
    )
    return BodySave.Taken
}

/** The words of the refused description of [todo] as this phone reads them; null when none waits. */
fun TodosState.unsavedBodyOf(todo: String): String? {
    val op = unsaved[todo]?.op ?: return null
    return op.text("sealed")?.let { opened[it] } ?: op.text("set")
}

/** Puts the refused description of [todo] over the one from elsewhere. */
fun TodosStore.keepMyBody(todo: Todo) {
    val mine = state.value.unsavedBodyOf(todo.id) ?: return
    forgetUnsaved(todo.id)
    saveBody(todo, mine, over = true)
}

/** Lets the description from elsewhere stand. */
fun TodosStore.takeTheirBody(todo: Todo) = forgetUnsaved(todo.id)

/** [todo]'s files without the ones the person removed since they were read. */
fun TodosState.filesOf(todo: Todo): List<TodoAttachment> = latest(todo).attachments.filterNot { it.id in removed }

fun TodosState.linksOf(todo: Todo): List<TodoLink> {
    val added =
        drawn.flatMap { it.ops }.filter { it.text("op") == "link.add" && it.text("todo") == todo.id }.map {
            TodoLink(it.text("id").orEmpty(), "session", it.text("target").orEmpty(), it.text("label"))
        }
    return (todo.links + added).distinctBy { it.id }.filterNot { it.id in removed }
}

private val TodosState.removed: Set<String>
    get() =
        drawn
            .flatMap { it.ops }
            .filter { it.text("op") == "attachment.remove" || it.text("op") == "link.remove" }
            .mapNotNull { it.text("id") }
            .toSet()

/** The subtasks of [todo] as they stand, those added here and not yet on the server at the end. */
fun TodosState.childrenOf(
    todo: Todo,
    read: List<Todo>,
): List<TodoRow> {
    val known = read.map { it.id }.toSet()
    val added = pending.filter { it.todo.parentId == todo.id && it.todo.id !in known }
    return read
        .map { TodoRows.rowOf(it, this) }
        .filter { it.todo.status.raw != "deleted" && it.todo.parentId == todo.id } +
        added.map { TodoRows.rowOf(it.todo, this).copy(pending = true) }
}

/** The copy of the todo [ref] (its number or id) that any page shows, for a sheet to draw before its own read ends. */
fun TodosState.find(ref: String): Todo? {
    fun List<Todo>.pick() = firstOrNull { it.id == ref || it.number?.toString() == ref }
    return details[ref]?.todo
        ?: details.values.firstNotNullOfOrNull { it.children?.pick() }
        ?: pages.values.firstNotNullOfOrNull { it.todos.pick() }
        ?: desk
            ?.todos
            ?.values
            ?.toList()
            ?.pick()
}

private fun TodosStore.set(
    todo: Todo,
    summary: String,
    vararg fields: Pair<String, JsonElement>,
) = submit(listOf(TodoOps.update(todo.id, JsonObject(mapOf(*fields)))), summary)

internal fun part(
    op: String,
    id: String,
    vararg fields: Pair<String, JsonElement>,
) = JsonObject(mapOf("op" to JsonPrimitive(op), "id" to JsonPrimitive(id)) + fields)

private const val HASH_CHARS = 64
private const val FILE_NAME_CHARS = 255
private const val LABEL_CHARS = 200
