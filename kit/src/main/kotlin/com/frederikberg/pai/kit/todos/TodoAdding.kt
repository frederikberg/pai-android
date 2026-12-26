package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoBlob
import com.frederikberg.pai.contract.TodoDeadline
import com.frederikberg.pai.contract.TodoHorizon
import com.frederikberg.pai.contract.TodoNudge
import com.frederikberg.pai.contract.TodoParseAnswer
import com.frederikberg.pai.contract.TodoParseToken
import com.frederikberg.pai.contract.TodoRepeat
import com.frederikberg.pai.contract.TodoViewDefaults
import com.frederikberg.pai.contract.TodoWhen
import com.frederikberg.pai.contract.TodosMe
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate

/** The fields of a new todo that show as chips. */
enum class AddField { Day, Deadline, Horizon, Tag, Repeat, Reminder, Desk }

/** Where a todo is added, which decides what it gets when its line says nothing about it. */
data class AddPlace(
    val defaults: TodoViewDefaults = TodoViewDefaults(),
    val listId: String? = null,
    /** The page it is drawn on until the server shows it back. */
    val pageKey: String? = null,
    /** Goes on the desk behind this place of it. */
    val deskAfter: String? = null,
) {
    companion object {
        /** The place the page [key] is: a view's defaults, the list, the tag. */
        fun of(
            key: String?,
            me: TodosMe?,
        ): AddPlace {
            val list = key?.takeIf { it.startsWith("l/") }?.let { k -> me?.lists?.firstOrNull { "l/${it.id}" == k } }
            val view = key?.takeIf { it.startsWith("v/") }?.let { k -> me?.views?.firstOrNull { "v/${it.id}" == k } }
            val tag = key?.let(::tagOfPage)
            return when {
                list != null -> AddPlace(listId = list.id.takeIf { list.canWrite }, pageKey = key)
                view != null -> {
                    // Today is where a todo without a day would not show.
                    val own = view.defaults
                    val defaults = if (view.builtin == "today" && own.day == null) own.copy(day = "today") else own
                    AddPlace(defaults, pageKey = key)
                }
                tag != null -> AddPlace(TodoViewDefaults(tags = listOf(tag)), pageKey = key)
                else -> AddPlace()
            }
        }
    }
}

/** The tag a page `q/tag:<name>` shows, null for any other page. */
fun tagOfPage(key: String): String? =
    TAG_PAGE.matchEntire(key)?.groupValues?.let { (_, quoted, plain) -> quoted.ifEmpty { plain } }

private val TAG_PAGE = Regex("""q/tag:(?:"([^"]+)"|([^\s"]+))\s*""")

/** The page of the tag [name]. */
fun tagPage(name: String): String = if (name.any { it.isWhitespace() }) "q/tag:\"$name\"" else "q/tag:$name"

/** What was chosen with the buttons for a todo that is not added yet; it counts more than the line's words. */
@Serializable
data class AddPicks(
    val day: TodoWhen? = null,
    val someday: Boolean = false,
    val deadline: TodoDeadline? = null,
    val repeat: TodoRepeat? = null,
    val horizon: TodoHorizon? = null,
    val tags: List<String> = emptyList(),
    val list: String? = null,
    val desk: Boolean = false,
    /** Reminders as `todo.create` carries them. */
    val nudges: List<JsonObject> = emptyList(),
)

/**
 * A todo being added: the typed [line] with the server's [reading] of it, what was chosen, and what was taken off.
 * [op] lays them over the place's defaults, by the rules of the web app and the iPhone.
 */
data class NewTodo(
    val line: String,
    val reading: TodoParseAnswer? = null,
    val place: AddPlace = AddPlace(),
    val picks: AddPicks = AddPicks(),
    val body: String = "",
    /** The place's defaults taken off this todo: a field's name, `Tag:<name>` for a tag. */
    val left: Set<String> = emptySet(),
    /** Words the server read that the person wants as plain words ([wordKey]). */
    val plain: Set<String> = emptySet(),
    val files: List<NewFile> = emptyList(),
    val encrypt: Boolean = false,
) {
    /** The words of the line that count as a field. */
    val tokens: List<TodoParseToken> get() = reading?.tokens.orEmpty().filter { wordKey(it) !in plain }

    private fun says(field: AddField): Boolean = tokens.any { fieldOf(it) == field }

    /** The line without the words that became fields. */
    val title: String
        get() {
            val answer = reading ?: return line.trim()
            if (tokens.size == answer.tokens.size) return answer.createOp.text("title") ?: answer.title
            return tokens
                .sortedByDescending { it.start }
                .fold(line) { text, token -> text.removeRange(token.start, token.end) }
                .replace(Regex("\\s+"), " ")
                .trim()
        }

    /** What the server is asked to make; [today] is the person's day. */
    fun op(
        id: String,
        today: String,
    ): JsonObject {
        val read = reading?.fields
        val defaults = place.defaults
        val fields = LinkedHashMap<String, JsonElement>()

        fun stands(field: AddField) = field.name !in left
        val list = picks.list ?: reading?.takeIf { it.fields.list != null }?.createOp?.text("list")
        (list ?: defaults.list ?: place.listId)?.let { fields["list"] = JsonPrimitive(it) }
        defaults.parent?.let { fields["parent"] = JsonPrimitive(it) }

        val typedTags =
            read?.tags.orEmpty().filter { tag ->
                reading!!.tokens.none {
                    fieldOf(it) == AddField.Tag &&
                        nameOf(it).equals(tag, true) &&
                        wordKey(it) in plain
                }
            }
        val tags =
            (defaults.tags.orEmpty().filter { "${AddField.Tag}:$it" !in left } + typedTags + picks.tags)
                .distinctBy { it.lowercase() }
        if (tags.isNotEmpty()) fields["tags"] = TodoOps.strings(tags)

        val horizon =
            picks.horizon ?: read?.horizon?.takeIf { says(AddField.Horizon) }
                ?: defaults.horizon?.takeIf { stands(AddField.Horizon) }
        horizon?.let { fields["horizon"] = JsonPrimitive(it.raw) }

        val typedDay = says(AddField.Day)
        val day =
            when {
                picks.day != null -> picks.day
                picks.someday -> null
                typedDay -> read?.day
                defaults.day == "today" && stands(AddField.Day) -> TodoWhen(today)
                else -> null
            }
        if (day != null) fields["when"] = TodoOps.json(day)
        if (picks.someday || (picks.day == null && typedDay && read?.someday == true)) {
            fields["someday"] = JsonPrimitive(true)
        }
        val deadline = picks.deadline ?: read?.deadline?.takeIf { says(AddField.Deadline) }
        if (deadline != null) fields["deadline"] = TodoOps.json(deadline)
        if (picks.repeat != null) {
            fields["repeat"] = TodoRepeats.json(picks.repeat)
            if (day == null && !picks.someday) {
                fields["when"] =
                    TodoOps.json(TodoWhen(TodoRepeats.firstDay(picks.repeat, LocalDate.parse(today)).toString()))
            }
        } else if (says(AddField.Repeat)) {
            reading
                ?.createOp
                ?.get("repeat")
                ?.takeIf { it != JsonNull }
                ?.let { fields["repeat"] = it }
            // A repeat brings its first day along when the line names none.
            if (day == null && !picks.someday) read?.day?.let { fields["when"] = TodoOps.json(it) }
        }
        val nudges = (if (says(AddField.Reminder)) read?.nudges.orEmpty() else emptyList()) + picks.nudges
        val kept = nudges.filter { basisOf(it) != "when" || "when" in fields }
        if (kept.isNotEmpty()) fields["nudges"] = JsonArray(kept)
        val desk = picks.desk || says(AddField.Desk) || (defaults.desk == true && stands(AddField.Desk))
        if (desk && place.deskAfter == null) fields["desk"] = JsonPrimitive(true)

        val text = listOf(reading?.createOp?.text("body").orEmpty(), body.trim()).filter { it.isNotBlank() }
        if (text.isNotEmpty()) fields["body"] = JsonPrimitive(text.joinToString("\n\n"))
        return JsonObject(
            mapOf("op" to JsonPrimitive("todo.create"), "id" to JsonPrimitive(id), "title" to JsonPrimitive(title)) +
                fields,
        )
    }

    /** The reminders it would be made with. */
    fun reminders(today: String): List<TodoNudge> =
        (op("new", today)["nudges"] as? JsonArray).orEmpty().map { TodoReminders.nudgeOf(it.jsonObject) }

    /** The todo as it would be made now, for the chips that say so before it is sent. */
    fun preview(
        today: String,
        defaultList: String?,
    ): Todo = createdTodo(op("new", today), defaultList)

    /** Without its [field]; of tags only [tag]. Typed words stay in the line as words. */
    fun without(
        field: AddField,
        tag: String? = null,
    ): NewTodo {
        val words =
            reading?.tokens.orEmpty().filter { token ->
                fieldOf(token) == field && (tag == null || nameOf(token).equals(tag, ignoreCase = true))
            }
        return copy(
            plain = plain + words.map(::wordKey),
            left = left + if (field == AddField.Tag) "$field:$tag" else field.name,
            picks =
                when (field) {
                    AddField.Day ->
                        picks.copy(day = null, someday = false, nudges = picks.nudges.filter { basisOf(it) != "when" })
                    AddField.Deadline ->
                        picks.copy(deadline = null, nudges = picks.nudges.filter { basisOf(it) != "deadline" })
                    AddField.Horizon -> picks.copy(horizon = null)
                    AddField.Tag -> picks.copy(tags = picks.tags.filterNot { it.equals(tag, ignoreCase = true) })
                    AddField.Reminder -> picks.copy(nudges = emptyList())
                    AddField.Desk -> picks.copy(desk = false)
                    AddField.Repeat -> picks.copy(repeat = null)
                },
        )
    }

    /** Whether the page it is added on would show it: it has what the page's defaults give. */
    internal fun belongs(
        op: JsonObject,
        today: String,
    ): Boolean {
        val defaults = place.defaults
        val made = createdTodo(op, null)
        return (defaults.day != "today" || made.whenDay?.date.let { it != null && it <= today }) &&
            defaults.tags.orEmpty().all { tag -> made.tags.any { it.equals(tag, ignoreCase = true) } } &&
            (defaults.horizon == null || made.horizon == defaults.horizon) &&
            (place.listId == null || made.listId == place.listId)
    }

    companion object {
        /** A title is at most this long; the server moves the words after it into the description. */
        const val TITLE_LIMIT = 500

        fun fieldOf(token: TodoParseToken): AddField? =
            when (token.kind) {
                "when", "duration", "clear" -> AddField.Day
                "deadline" -> AddField.Deadline
                "horizon" -> AddField.Horizon
                "tag" -> AddField.Tag
                "repeat" -> AddField.Repeat
                "nudge" -> AddField.Reminder
                "desk" -> AddField.Desk
                else -> null
            }

        /** The tag a token names: its words without the sign in front. */
        fun nameOf(token: TodoParseToken) = token.display.trimStart('#', '@')

        fun wordKey(token: TodoParseToken) = "${token.kind}:${token.display.lowercase()}"

        private fun basisOf(nudge: JsonObject): String? = (nudge["before"] as? JsonObject)?.text("basis")
    }
}

/** A file picked for a todo that is not there yet; its bytes are on the server already. */
data class NewFile(
    val name: String,
    val blob: TodoBlob,
)

/** What an add made: the change an Undo takes back, and how many todos. */
data class Added(
    val changeId: String,
    val title: String,
    val count: Int = 1,
)

/** A reminder at a moment, as an op carries it. */
fun reminderAt(
    id: String,
    date: String,
    time: String,
): JsonObject =
    buildJsonObject {
        put("id", id)
        put(
            "at",
            buildJsonObject {
                put("date", date)
                put("time", time)
            },
        )
    }

/** A reminder [minutes] before the time the todo is planned for. */
fun reminderBefore(
    id: String,
    minutes: Int,
): JsonObject =
    buildJsonObject {
        put("id", id)
        put(
            "before",
            buildJsonObject {
                put("basis", "when")
                put("minutes", minutes)
            },
        )
    }

/** Adds [todo]; null when it holds no words or cannot be encrypted. Nothing is waited for: it is drawn and queued. */
fun TodosStore.add(todo: NewTodo): Added? {
    val title = todo.title.ifBlank { return null }
    val today = today()
    val id = newId()
    var op = todo.op(id, today)
    val words = HashMap<String, String>()
    if (todo.encrypt) {
        val sealed = seal("title", title) ?: return null
        words[sealed] = title
        op = JsonObject(op - "title" - "body" + ("sealed_title" to JsonPrimitive(sealed)))
        todo.body.trim().takeIf { it.isNotEmpty() }?.let { text ->
            val sealedBody = seal("body", text) ?: return null
            words[sealedBody] = text
            op = JsonObject(op + ("sealed_body" to JsonPrimitive(sealedBody)))
        }
        op = JsonObject(op + ("title" to JsonPrimitive(TodosStore.ENCRYPTED_TITLE)))
    }
    val ops =
        listOf(op) +
            listOfNotNull(todo.place.deskAfter?.let { TodoOps.deskAdd(id, TodoPosition.After(it)) }) +
            todo.files.map { TodoOps.attach(id, newId(), it.blob.sha256, it.name) }
    val shown = if (todo.encrypt) TodosStore.ENCRYPTED_TITLE else title
    val page = todo.place.pageKey?.takeIf { todo.belongs(op, today) }
    return Added(submit(ops, "Added: $shown", page, words), title)
}

/** Several todos at once, one per line, in one change. */
fun TodosStore.addLines(
    lines: List<String>,
    place: AddPlace,
): Added? {
    val today = today()
    val todos = lines.filter { it.isNotBlank() }.map { NewTodo(it, place = place) }
    val ops = todos.map { it.op(newId(), today) }.ifEmpty { return null }
    val page = place.pageKey?.takeIf { todos.first().belongs(ops.first(), today) }
    return Added(submit(ops, "Added ${ops.size} todos", page), todos.first().title, ops.size)
}

/**
 * Has the server's model read plain words into todos and adds them as one change, each with the place's defaults
 * where the model said nothing. Null when no model answered or it found nothing to do: the words are still the
 * person's to add as they are.
 */
suspend fun TodosStore.addDescribed(
    text: String,
    place: AddPlace,
): Added? {
    val answer =
        try {
            compose(text, place.defaults.list ?: place.listId)
        } catch (e: ApiError) {
            return null
        }
    val today = today()
    val ops =
        answer.ops.map { read ->
            val own = read.filterValues { it != JsonNull && it != JsonArray(emptyList()) && it != JsonPrimitive(false) }
            // A subtask lives where its parent does.
            if ("parent" in own) return@map JsonObject(own)
            val base = NewTodo(read.text("title").orEmpty(), place = place).op(read.text("id") ?: newId(), today)
            val tags = (base.texts("tags") + read.texts("tags")).distinctBy { it.lowercase() }
            val day = if ("someday" in own) base - "when" else base
            JsonObject(day + own + if (tags.isEmpty()) emptyMap() else mapOf("tags" to TodoOps.strings(tags)))
        }
    if (ops.isEmpty()) return null
    val title = ops.first().text("title").orEmpty()
    return Added(
        submit(
            ops,
            if (ops.size ==
                1
            ) {
                "Added: $title"
            } else {
                "Added ${ops.size} todos"
            },
            place.pageKey,
        ),
        title,
        ops.size,
    )
}

/** The day the person's lists are read for now. */
fun TodosStore.today(): String =
    TodoDates
        .today(
            state.value.me
                ?.prefs,
        ).toString()

/** How [repeat] is said, as values; the words are the app's. Null when the wire holds something else. */
fun repeatOf(todo: Todo): TodoRepeat? =
    (todo.repeat as? JsonObject)?.let { JsonObject(mapOf("r" to it)).read("r", TodoRepeat.serializer()) }

/**
 * The lit words of [old] where they now stand in [new], while the server reads the new line: what stands before and
 * behind the edit keeps its light, a word that was typed into loses it.
 */
fun carriedTokens(
    tokens: List<TodoParseToken>,
    old: String,
    new: String,
): List<TodoParseToken> {
    val before = old.commonPrefixWith(new).length
    val after = old.commonSuffixWith(new).length.coerceAtMost(minOf(old.length, new.length) - before)
    return tokens.mapNotNull { token ->
        val shift = new.length - old.length
        when {
            token.end < before || (token.end == before && new.getOrNull(before)?.isWhitespace() != false) -> token
            token.start >= old.length - after -> token.copy(start = token.start + shift, end = token.end + shift)
            else -> null
        }
    }
}

/** Adds a todo whose title is [words] as they are, in the person's own list or the one they chose for new todos. */
fun TodosStore.addAsTyped(words: String): String {
    val op =
        buildJsonObject {
            put("op", "todo.create")
            put("id", newId())
            put("title", words.trim())
        }
    return submit(listOf(op), "Added: ${words.trim()}")
}
