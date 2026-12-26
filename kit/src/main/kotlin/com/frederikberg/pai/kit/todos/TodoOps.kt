package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoDeadline
import com.frederikberg.pai.contract.TodoHorizon
import com.frederikberg.pai.contract.TodoStatus
import com.frederikberg.pai.contract.TodoWhen
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** Where a moved thing goes: an end of its order, or beside another ([anchor] is that one's id). */
sealed interface TodoPosition {
    data object First : TodoPosition

    data object Last : TodoPosition

    data class Before(
        val anchor: String,
    ) : TodoPosition

    data class After(
        val anchor: String,
    ) : TodoPosition
}

/** The ops of `POST /todos/apply` as the server defines them. */
object TodoOps {
    fun on(
        op: String,
        todo: String,
        vararg fields: Pair<String, JsonElement>,
    ) = JsonObject(mapOf("op" to JsonPrimitive(op), "todo" to JsonPrimitive(todo)) + fields)

    fun complete(todo: String) = on("todo.complete", todo)

    fun reopen(todo: String) = on("todo.reopen", todo)

    fun delete(todo: String) = on("todo.delete", todo)

    /** Sets fields of a todo; a field that is null in [set] is cleared. */
    fun update(
        todo: String,
        set: JsonObject,
    ) = on("todo.update", todo, "set" to set)

    fun day(
        todo: String,
        day: TodoWhen?,
    ) = update(todo, JsonObject(mapOf("when" to json(day))))

    fun someday(todo: String) = update(todo, buildJsonObject { put("someday", true) })

    fun tags(
        todo: String,
        add: Collection<String> = emptyList(),
        remove: Collection<String> = emptyList(),
    ) = on("todo.tag", todo, "add" to strings(add), "remove" to strings(remove))

    fun moveToList(
        todo: String,
        list: String,
    ) = on("todo.move", todo, "list" to JsonPrimitive(list), "parent" to JsonNull)

    fun deskAdd(
        todo: String,
        at: TodoPosition,
    ) = on("desk.add", todo, "position" to json(at))

    /** [item] is the place on the desk or the todo that has it. */
    fun deskRemove(item: String) = named("desk.remove", "item" to JsonPrimitive(item))

    fun deskMove(
        item: String,
        to: TodoPosition,
    ) = named("desk.move", "item" to JsonPrimitive(item), "position" to json(to))

    fun deskSection(
        id: String,
        title: String,
        at: TodoPosition,
    ) = named("desk.divider", "id" to JsonPrimitive(id), "title" to JsonPrimitive(title), "position" to json(at))

    fun deskClearDone() = named("desk.clear", "what" to JsonPrimitive("done"))

    fun attach(
        todo: String,
        id: String,
        blob: String,
        name: String,
    ) = on(
        "attachment.add",
        todo,
        "id" to JsonPrimitive(id),
        "blob" to JsonPrimitive(blob),
        "name" to JsonPrimitive(name),
    )

    private fun named(
        op: String,
        vararg fields: Pair<String, JsonElement>,
    ) = JsonObject(mapOf("op" to JsonPrimitive(op)) + fields)

    fun json(day: TodoWhen?): JsonElement =
        if (day == null) JsonNull else ContractJson.encodeToJsonElement(TodoWhen.serializer(), day)

    fun json(deadline: TodoDeadline?): JsonElement =
        if (deadline == null) JsonNull else ContractJson.encodeToJsonElement(TodoDeadline.serializer(), deadline)

    fun json(at: TodoPosition): JsonElement =
        when (at) {
            TodoPosition.First -> JsonPrimitive("first")
            TodoPosition.Last -> JsonPrimitive("last")
            is TodoPosition.Before -> buildJsonObject { put("before", at.anchor) }
            is TodoPosition.After -> buildJsonObject { put("after", at.anchor) }
        }

    fun strings(values: Collection<String>): JsonArray = buildJsonArray { values.forEach { add(JsonPrimitive(it)) } }
}

internal fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.flag(key: String): Boolean = (this[key] as? JsonPrimitive)?.booleanOrNull == true

internal fun JsonObject.texts(key: String): List<String> =
    (this[key] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

internal fun <T> JsonObject.read(
    key: String,
    strategy: DeserializationStrategy<T>,
): T? {
    val value = this[key] as? JsonObject ?: return null
    return try {
        ContractJson.decodeFromJsonElement(strategy, value)
    } catch (e: SerializationException) {
        null
    }
}

internal fun JsonObject.position(): TodoPosition? =
    when (val at = this["position"]) {
        is JsonObject ->
            at.text("before")?.let(TodoPosition::Before) ?: at.text("after")?.let(TodoPosition::After)
        is JsonPrimitive ->
            when (at.contentOrNull) {
                "first" -> TodoPosition.First
                "last" -> TodoPosition.Last
                else -> null
            }
        else -> null
    }

/** This todo as it is once [op] is applied, as far as a row shows it. An op on another todo changes nothing. */
internal fun Todo.with(op: JsonObject): Todo {
    val kind = op.text("op")
    if (kind == "desk.remove" && op.text("item") == id) return copy(onDesk = false)
    if (op.text("todo") != id) return this
    return when (kind) {
        "todo.complete" -> copy(status = if (op.text("as") == "dropped") TodoStatus.Dropped else TodoStatus.Done)
        "todo.reopen", "todo.restore" -> copy(status = TodoStatus.Open)
        "todo.delete" -> copy(status = TodoStatus.Deleted)
        "todo.tag" -> copy(tags = (tags + op.texts("add")).distinctBy { it.lowercase() } - op.texts("remove").toSet())
        "todo.move" ->
            copy(
                listId = op.text("list") ?: listId,
                parentId = if ("parent" in op) op.text("parent") else parentId,
                parent = if ("parent" in op && op.text("parent") != parentId) null else parent,
            )
        "todo.update" -> (op["set"] as? JsonObject)?.let(::withFields) ?: this
        "todo.encrypt" ->
            copy(
                title = TodosStore.ENCRYPTED_TITLE,
                body = "",
                bodyPreview = "",
                sealedTitle = op.text("sealed_title"),
                sealedBody = op.text("sealed_body"),
            )
        "todo.decrypt" ->
            copy(
                title = op.text("title").orEmpty(),
                body = op.text("body").orEmpty(),
                bodyPreview = preview(op.text("body")),
                sealedTitle = null,
                sealedBody = null,
            )
        "nudge.set", "nudge.defaults" -> copy(hasNudge = true)
        "todo.body" ->
            copy(
                body = op.text("set").orEmpty(),
                bodyPreview = preview(op.text("set")),
                sealedBody = op.text("sealed"),
            )
        "desk.add" -> copy(onDesk = true)
        else -> this
    }
}

/** The fields of a `todo.update` or a `todo.create`; one that is there and null is cleared. */
private fun Todo.withFields(set: JsonObject): Todo {
    var next = this
    set.text("title")?.let { next = next.copy(title = it) }
    set.text("sealed_title")?.let { next = next.copy(sealedTitle = it) }
    set.text("horizon")?.let { next = next.copy(horizon = TodoHorizon(it)) }
    if ("someday" in set) {
        val someday = set.flag("someday")
        next = next.copy(someday = someday, whenDay = if (someday) null else next.whenDay)
    }
    if ("when" in set) {
        val day = set.read("when", TodoWhen.serializer())
        next = next.copy(whenDay = day, someday = if (day != null) false else next.someday)
    }
    if ("deadline" in set) next = next.copy(deadline = set.read("deadline", TodoDeadline.serializer()))
    if ("repeat" in set) next = next.copy(repeat = set["repeat"].takeIf { it is JsonObject })
    // Without a day there is nothing left to repeat.
    if (("when" in set || "someday" in set) && next.whenDay == null) next = next.copy(repeat = null)
    return next
}

/** The todo a `todo.create` makes, before the server has numbered it. */
internal fun createdTodo(
    op: JsonObject,
    defaultList: String?,
): Todo =
    Todo(
        id = op.text("id").orEmpty(),
        title = op.text("title") ?: TodosStore.ENCRYPTED_TITLE,
        listId = op.text("list") ?: defaultList.orEmpty(),
        parentId = op.text("parent"),
        tags = op.texts("tags"),
        body = op.text("body").orEmpty(),
        bodyPreview = preview(op.text("body")),
        sealedTitle = op.text("sealed_title"),
        hasNudge = (op["nudges"] as? JsonArray)?.isNotEmpty() == true,
        onDesk = op.flag("desk"),
    ).withFields(JsonObject(op - "title" - "sealed_title"))

private fun preview(body: String?): String =
    body
        .orEmpty()
        .lineSequence()
        .firstOrNull { it.isNotBlank() }
        .orEmpty()
        .trim()
