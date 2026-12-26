package com.frederikberg.pai.kit.fixtures

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * The Todos server of a run: every read the phones make, the writes `POST /todos/apply` takes, undo,
 * and the feed. The calendar sync's routes are canned ([TodosFixtures]).
 */
internal class TodosWorld(
    private val world: FixtureWorld,
) {
    private val time = world.time
    private var todos: Map<String, SampleTodo> =
        if (world.empty) emptyMap() else TodosSample.todos(time).associateBy { it.id }
    private var desk: List<SampleDeskItem> = if (world.empty) emptyList() else TodosSample.desk()
    private var completions: List<SampleCompletion> =
        if (world.empty) emptyList() else TodosSample.completions(time)
    private var arranged = TodosArranged()
    private val events = mutableListOf<JsonObject>()
    private var seq = 7L
    private var nextNumber = 100

    private class Undoable(
        val before: Map<String, SampleTodo?>,
        val after: Map<String, Int>,
        /** What else stood then; null where the change touched only todos. */
        val desk: List<SampleDeskItem>? = null,
        val completions: List<SampleCompletion>? = null,
        val arranged: TodosArranged? = null,
    )

    private val changes = HashMap<String, Undoable>()

    /** The history, oldest first. */
    private val log = mutableListOf<SampleChange>()

    init {
        todos.values.firstOrNull { it.number == TAX_LETTER }?.let { letter ->
            TodosHistorySample.seeds(time, letter, ::tagId).asReversed().forEach { seed ->
                log += seed.change
                val version = if (seed.last) letter.version else -1
                changes[seed.change.id] = Undoable(mapOf(letter.id to seed.before), mapOf(letter.id to version))
            }
        }
    }

    private val results = HashMap<String, JsonObject>()
    private val blobs = HashMap<String, Pair<String, Int>>()
    private var recents: List<JsonObject> =
        listOf("list" to TodosSample.SHOPPING, "query" to "Rezept").map { (kind, target) ->
            obj("kind" to kind, "target" to target, "hits" to 1, "last_at" to time.now())
        }

    fun handle(call: FixtureCall): FixtureAnswer? {
        if (call.segments.firstOrNull() != "todos" || call.segments.getOrNull(1) == "calendar") return null
        call.match("GET", "todos/me")?.let { return answer(me()) }
        call.match("GET", "todos/today")?.let { return answer(today()) }
        call.match("GET", "todos/upcoming")?.let {
            return answer(upcoming(call.query("days")?.toIntOrNull() ?: 14, call.query("before")?.toIntOrNull() ?: 0))
        }
        call.match("GET", "todos/logbook")?.let { return answer(logbook(call.query("q"))) }
        call.match("POST", "todos/query")?.let {
            val body = call.body()
            return answer(query(body.str("q").orEmpty(), body.str("group"), body.str("sort")))
        }
        call.match("GET", "todos/query")?.let {
            return answer(query(call.query("q").orEmpty(), call.query("group"), call.query("sort")))
        }
        call.match("GET", "todos/views")?.let { return answer(views()) }
        call.match("GET", "todos/views/counts")?.let { return answer(viewCounts()) }
        call.match("GET", "todos/views/*/run")?.let { (id) ->
            val view =
                arranged.views.firstOrNull { it.id == id } ?: return todosRefusal(404, "not_found", "No such view.")
            return answer(query(view.query, view.group, view.sort))
        }
        call.match("GET", "todos/lists")?.let { return answer(lists()) }
        call.match("GET", "todos/lists/*")?.let { (id) ->
            return lists().firstOrNull { it.str("id") == id }?.let(::answer)
                ?: todosRefusal(404, "not_found", "No such list.")
        }
        call.match("GET", "todos/tags")?.let { return answer(tags()) }
        call.match("GET", "todos/prefs")?.let { return answer(prefs()) }
        call.match("GET", "todos/people")?.let {
            return answer(
                obj(
                    "people" to
                        listOf(
                            obj(
                                "principal" to TodosSample.PARTNER,
                                "user_id" to uuid(0xe, 2),
                                "display_name" to TodosSample.PARTNER_NAME,
                            ),
                        ),
                ),
            )
        }
        call.match("GET", "todos/todos/*")?.let { (ref) ->
            return detail(ref, closed = call.query("closed") == "1", body = call.query("body") != "0")
        }
        call.match("GET", "todos/changes")?.let { return answer(history(call.query("todo").orEmpty())) }
        call.match("GET", "todos/events")?.let { return answer(eventsAfter(call.query("after")?.toLongOrNull() ?: 0)) }
        call.match("POST", "todos/apply")?.let { return apply(call.body()) }
        call.match("POST", "todos/changes/*/undo")?.let { (id) -> return undo(id, call.body().str("change_id")) }
        call.match("POST", "todos/parse")?.let {
            val body = call.body()
            return answer(parse(body.str("text").orEmpty(), body.str("list")))
        }
        call.match("POST", "todos/compose")?.let {
            val body = call.body()
            return answer(compose(body.str("text").orEmpty(), body.str("list")))
        }
        call.match("POST", "todos/search")?.let { return answer(search(call.body().str("q").orEmpty())) }
        call.match("POST", "todos/recents")?.let {
            val body = call.body()
            val recent =
                obj(
                    "kind" to body.str("kind"),
                    "target" to body.str("target"),
                    "hits" to 1,
                    "last_at" to time.now(),
                )
            recents = (listOf(recent) + recents.filterNot { it.str("target") == body.str("target") }).take(8)
            return answer(obj(), 204)
        }
        call.match("POST", "todos/explain")?.let {
            val q = call.body().str("q").orEmpty()
            val unknown = Regex("(\\w+):").findAll(q).firstOrNull { it.groupValues[1] !in FIELDS }
            return if (unknown == null) {
                answer(obj("normalized" to q, "defaults" to emptyList<Any>()))
            } else {
                todosRefusal(422, "query", "There is no field ${unknown.groupValues[1]}.")
            }
        }
        call.match("PUT", "todos/blobs/*")?.let { (sha) ->
            blobs[sha] = "image/png" to 2048
            return answer(
                obj("sha256" to sha, "size" to 2048, "content_type" to "image/png", "width" to 640, "height" to 420),
            )
        }
        call.match("GET", "todos/attachments/*")?.let { (id) -> return attachmentBytes(id) }
        return null
    }

    /** A todo made out of a question of an agent's, in the personal list. */
    fun addFromItem(title: String): String {
        val id = uuid(0xf6, nextNumber)
        change("open-item-$id", listOf(id)) {
            todos = todos + (id to newTodo(id, title, TodosFixtures.PERSONAL))
        }
        return id
    }

    // ---- reading

    /** A query's answer holding just the todos [ids], as text. */
    fun sample(vararg ids: String): String =
        query("", group = null, sort = null)
            .with("todos" to ids.mapNotNull { todos[it] }.map { out(it, body = false) }, "total" to ids.size)
            .toString()

    private fun me() =
        obj(
            "principal" to TodosSample.PRINCIPAL,
            "display_name" to TodosSample.ME_NAME,
            "actor_kind" to "human",
            "user_id" to uuid(0xe, 1),
            "seq" to seq,
            "lists" to lists(),
            "views" to views(),
            "tags" to tags(),
            "prefs" to prefs(),
            "calendar_attention" to false,
            "nudge_devices" to 2,
        )

    private fun lists(): List<JsonObject> =
        arranged.lists.filter { TodosSample.PRINCIPAL in it.members }.map { list ->
            obj(
                "id" to list.id,
                "name" to list.name,
                "kind" to list.kind,
                "role" to list.members[TodosSample.PRINCIPAL],
                "layout" to list.layout,
                "color" to list.color,
                "icon" to list.icon,
                "locked" to list.locked,
                "archived" to list.archived,
                "counts" to obj("open" to todos.values.count { it.listId == list.id && it.status == "open" }),
                "members" to
                    list.members.map { (who, role) ->
                        obj("principal" to who, "display_name" to TodosArranged.nameOf(who), "role" to role)
                    },
            )
        }

    private fun tags(): List<JsonObject> =
        arranged.tags.map { tag ->
            obj(
                "id" to tag.id,
                "list_id" to tag.list,
                "name" to tag.name,
                "color" to tag.color,
                "icon" to tag.icon,
                "quiet" to tag.quiet,
                "open_count" to
                    todos.values.count { it.listId == tag.list && it.status == "open" && tag.name in it.tags },
            )
        }

    private fun views(): List<JsonObject> =
        arranged.views.mapIndexed { index, view ->
            obj(
                "id" to view.id,
                "name" to view.name,
                "builtin" to view.builtin,
                "query" to view.query,
                "layout" to view.layout,
                "group_by" to view.group,
                "sort" to view.sort,
                "tree" to view.tree,
                "pinned" to view.pinned,
                "rank" to "v%03d".format(index),
                "display" to (view.display ?: obj()),
                "defaults" to
                    when {
                        view.builtin == "today" -> obj("when" to "today")
                        view.query.startsWith("tag:") -> obj("tags" to listOf(view.query.removePrefix("tag:")))
                        else -> obj()
                    },
                "icon" to view.icon,
            )
        }

    private fun viewCounts() =
        obj(
            "seq" to seq,
            "views" to
                arranged.views.map { obj("id" to it.id, "count" to matches(it.query).size, "error" to null) },
        )

    private fun prefs() =
        obj(
            "timezone" to (arranged.prefs.str("timezone") ?: time.zone),
            // The sample week is laid out in calendar days.
            "day_rollover" to (arranged.prefs.str("day_rollover") ?: "00:00"),
            "default_list_id" to (arranged.prefs.str("default_list") ?: TodosFixtures.PERSONAL),
            "deadline_lead_days" to (arranged.prefs.int("deadline_lead_days") ?: 3),
            "seen_seq" to seq,
            "active_scope" to null,
            "scopes" to emptyList<Any>(),
            "default_nudges" to
                (
                    arranged.prefs.objectAt("default_nudges")
                        ?: obj(
                            "timed" to listOf(obj("minutes" to 15, "days" to null, "time" to null)),
                            "day" to emptyList<Any>(),
                            "deadline" to listOf(obj("minutes" to null, "days" to 2, "time" to "17:00")),
                        )
                ),
        )

    private fun dueDate(todo: SampleTodo): Boolean {
        val today = time.today
        if (todo.date != null && !LocalDate.parse(todo.date).isAfter(today)) return true
        val deadline = todo.deadline ?: return false
        return !LocalDate.parse(deadline).minusDays((todo.leadDays ?: 3).toLong()).isAfter(today)
    }

    /** The todos a query names. Without an `is:` word only the open ones. */
    private fun matches(q: String): List<SampleTodo> {
        val words = q.split(Regex("\\s+")).filter { it.isNotBlank() && it != "OR" }
        val closed = words.any { it == "is:done" || it == "is:dropped" }
        return todos.values.filter { todo ->
            if (todo.status == "deleted") return@filter false
            if (closed) return@filter todo.status == "done" || todo.status == "dropped"
            todo.status == "open" &&
                words.all { word ->
                    val day = (todo.date ?: "").ifEmpty { "9999" }
                    when {
                        q == TodosFixtures.LATE_QUERY ->
                            minOf(day, todo.deadline ?: "9999") < time.today.toString()
                        word == "when:<=7d" -> day <= time.day(7)
                        word == "-has:when" -> todo.date == null
                        word.startsWith("list:") -> todo.listId == word.removePrefix("list:")
                        word.startsWith("tag:") -> todo.tags.any { it.equals(word.removePrefix("tag:"), true) }
                        word == "is:today" -> dueDate(todo)
                        word == "is:root" -> todo.parentId == null
                        word.startsWith("is:") || word.startsWith("(") -> true
                        word.startsWith("when:") || word.startsWith("deadline:") ->
                            (todo.date ?: todo.deadline).orEmpty() > time.today.toString()
                        else -> todo.title.contains(word, ignoreCase = true)
                    }
                }
        }
    }

    private fun query(
        q: String,
        group: String?,
        sort: String?,
    ): JsonObject {
        var rows = matches(q)
        // A folded tree shows a subtask under its parent, not beside it.
        val ids = rows.map { it.id }.toSet()
        rows = rows.filter { it.parentId == null || it.parentId !in ids }
        rows =
            when (sort) {
                "when" -> rows.sortedWith(compareBy({ it.date ?: "9999" }, { it.time ?: "99" }, { it.rank }))
                "-created" -> rows.sortedByDescending { it.number }
                "-completed" -> rows.sortedByDescending { it.completedAt.orEmpty() }
                else -> rows.sortedBy { it.rank }
            }
        val groups =
            if (group == "horizon") {
                HORIZONS.mapNotNull { (key, label) ->
                    rows.filter { it.horizon == key }.takeIf { it.isNotEmpty() }?.let { found ->
                        obj("key" to key, "label" to label, "ids" to found.map { it.id })
                    }
                }
            } else if (group == "tag" || group == "when") {
                val keys = { todo: SampleTodo -> if (group == "tag") todo.tags else listOfNotNull(todo.date) }
                val named =
                    rows.flatMap(keys).distinct().sortedBy { it.lowercase() }.map { key ->
                        obj("key" to key, "label" to key, "ids" to rows.filter { key in keys(it) }.map { it.id })
                    }
                val rest = rows.filter { keys(it).isEmpty() }
                named +
                    if (rest.isEmpty()) {
                        emptyList()
                    } else {
                        listOf(obj("key" to "", "label" to "", "ids" to rest.map { it.id }))
                    }
            } else {
                emptyList()
            }
        return obj(
            "todos" to rows.map { out(it, body = false) },
            "groups" to groups,
            "total" to rows.size,
            "next_cursor" to null,
            "seq" to seq,
            "explain" to obj("normalized" to q, "defaults" to emptyList<Any>()),
        )
    }

    private fun today(): JsonObject {
        val items =
            desk.filter {
                it.todoId == null ||
                    todos[it.todoId]?.status.let { s ->
                        s != null && s != "deleted"
                    }
            }
        val onDesk = items.mapNotNull { it.todoId }.toSet()
        val due =
            todos.values
                .filter { it.status == "open" && it.parentId == null && it.id !in onDesk && dueDate(it) }
                .sortedWith(compareBy({ it.date ?: "9999" }, { it.time ?: "99" }, { it.rank }))
        return obj(
            "day" to time.day(0),
            "desk" to
                items.mapIndexed { index, item ->
                    obj(
                        "id" to item.id,
                        "kind" to if (item.todoId == null) "divider" else "todo",
                        "todo_id" to item.todoId,
                        "title" to item.title,
                        "rank" to "d%03d".format(index),
                        "added_at" to time.at(0, "07:00"),
                        "added_day" to time.day(0),
                    )
                },
            "todos" to onDesk.mapNotNull { todos[it] }.associate { it.id to out(it, body = false) },
            "due" to due.map { out(it, body = false) },
            "seq" to seq,
        )
    }

    private fun upcoming(
        days: Int,
        before: Int,
    ): JsonObject {
        val open = todos.values.filter { it.status == "open" }.sortedBy { it.rank }
        val shown = LinkedHashMap<String, SampleTodo>()
        val last = time.day(days.toLong())

        fun show(found: List<SampleTodo>): List<String> =
            found.map {
                shown[it.id] = it
                it.id
            }

        fun day(
            date: String,
            planned: List<SampleTodo>,
            owed: List<SampleTodo>,
            ghosts: List<JsonObject>,
        ) = obj("date" to date, "todos" to show(planned), "deadlines" to show(owed), "ghosts" to ghosts)

        val ahead =
            (1..days).map { offset ->
                val date = time.day(offset.toLong())
                val ghosts =
                    open.filter { ghostOn(it, date) }.map {
                        shown[it.id] = it
                        obj("todo_id" to it.id, "date" to date)
                    }
                day(date, open.filter { it.date == date }, open.filter { it.deadline == date }, ghosts)
            }
        val earlier =
            (before - 1 downTo 0).mapNotNull { offset ->
                val date = time.day(-offset.toLong())
                val alive = todos.values.filter { it.status != "deleted" }
                val planned = alive.filter { it.date == date }
                val owed = alive.filter { it.deadline == date && it.date != date }
                if (planned.isEmpty() && owed.isEmpty()) null else day(date, planned, owed, emptyList())
            }
        val later = open.filter { (it.date ?: it.deadline).orEmpty() > last }
        val someday = open.filter { it.someday }
        return obj(
            "days" to ahead,
            "earlier" to earlier,
            "later" to show(later),
            "someday" to show(someday),
            "todos" to shown.mapValues { out(it.value, body = false) },
            "seq" to seq,
        )
    }

    private fun ghostOn(
        todo: SampleTodo,
        date: String,
    ): Boolean {
        val repeat = todo.repeat ?: return false
        var next = todo.date?.let(LocalDate::parse) ?: return false
        val target = LocalDate.parse(date)
        while (next.isBefore(target)) next = step(next, repeat)
        return next == target && next.toString() != todo.date
    }

    private fun step(
        from: LocalDate,
        repeat: JsonObject,
    ): LocalDate {
        val every = (repeat.int("every") ?: 1).toLong()
        return when (repeat.str("unit")) {
            "week" -> from.plusWeeks(every)
            "month" -> from.plusMonths(every)
            "year" -> from.plusYears(every)
            else -> from.plusDays(every)
        }
    }

    private fun logbook(q: String?): JsonObject {
        val found =
            completions
                .filter { todos[it.todoId]?.status.let { s -> s != null && s != "deleted" } }
                .filter { q.isNullOrBlank() || todos.getValue(it.todoId).title.contains(q, ignoreCase = true) }
                .sortedByDescending { it.at }
        return obj(
            "days" to
                found.groupBy { it.at.take(10) }.map { (date, entries) ->
                    obj(
                        "date" to date,
                        "entries" to
                            entries.map {
                                obj(
                                    "completion_id" to it.id,
                                    "todo_id" to it.todoId,
                                    "at" to it.at,
                                    "kind" to it.kind,
                                    "by_you" to it.byYou,
                                    "by_label" to it.by,
                                )
                            },
                    )
                },
            "todos" to found.map { it.todoId }.distinct().associateWith { out(todos.getValue(it), body = false) },
            "next_cursor" to null,
        )
    }

    private fun find(ref: String): SampleTodo? {
        val number = ref.removePrefix("T-").toIntOrNull()
        return todos[ref] ?: todos.values.firstOrNull { it.number == number }
    }

    private fun detail(
        ref: String,
        closed: Boolean,
        body: Boolean,
    ): FixtureAnswer {
        val todo = find(ref) ?: return todosRefusal(404, "not_found", "No todo $ref you can see.")
        val children =
            todos.values
                .filter { it.parentId == todo.id && it.status != "deleted" && (closed || it.status == "open") }
                .sortedBy { it.rank }
        return answer(
            obj(
                "todo" to out(todo, body),
                "children" to children.map { out(it, body) },
                "nudges" to todo.nudges,
                "history" to emptyList<Any>(),
            ),
        )
    }

    /** One todo as `TodoOut` of the OpenAPI document. */
    private fun out(
        todo: SampleTodo,
        body: Boolean,
    ): JsonObject {
        val children = todos.values.filter { it.parentId == todo.id && it.status != "deleted" }
        val parent = todo.parentId?.let { todos[it] }
        val preview =
            todo.body
                .replace(Regex("[*_`>#-]+ ?"), "")
                .replace('\n', ' ')
                .trim()
                .take(120)
        return obj(
            "id" to todo.id,
            "number" to todo.number,
            "ref" to "T-${todo.number}",
            "key" to null,
            "title" to todo.title,
            "status" to todo.status,
            "list_id" to todo.listId,
            "parent_id" to todo.parentId,
            "root_id" to (todo.parentId ?: todo.id),
            "parent" to
                parent?.let { obj("number" to it.number, "title" to it.title, "sealed_title" to it.sealedTitle) },
            "depth" to if (parent == null) 0 else 1,
            "rank" to todo.rank,
            "horizon" to todo.horizon,
            "when" to todo.date?.let { obj("date" to it, "time" to todo.time, "minutes" to todo.minutes) },
            "deadline" to todo.deadline?.let { obj("date" to it, "lead_days" to todo.leadDays) },
            "someday" to todo.someday,
            "asleep" to false,
            "in_band" to (todo.status == "open" && dueDate(todo)),
            "on_desk" to desk.any { it.todoId == todo.id },
            "tags" to todo.tags,
            "inherited_tags" to (parent?.tags.orEmpty()),
            "body" to if (body) todo.body else null,
            "body_preview" to preview,
            "body_hash" to bodyHash(todo),
            "sealed_title" to todo.sealedTitle,
            "sealed_body" to todo.sealedBody.takeIf { body },
            "children_open" to children.count { it.status == "open" },
            "children_total" to children.size,
            "checklist" to null,
            "completed_at" to todo.completedAt,
            "completed_count" to todo.completedCount,
            "last_done_at" to completions.filter { it.todoId == todo.id }.maxOfOrNull { it.at },
            "repeat" to todo.repeat,
            "has_nudge" to todo.nudges.isNotEmpty(),
            "attachments" to todo.attachments,
            "links" to todo.links,
            "created" to
                obj(
                    "at" to todo.createdAt,
                    "by" to todo.createdBy,
                    "kind" to "human",
                    "label" to todo.createdBy,
                    "session_id" to null,
                    "source" to "ios",
                ),
            "updated_at" to (todo.completedAt ?: todo.createdAt),
            "updated_seq" to todo.seq,
            "version" to todo.version,
        )
    }

    private fun bodyHash(todo: SampleTodo): String =
        MessageDigest
            .getInstance("SHA-256")
            .digest((todo.sealedBody ?: todo.body).toByteArray())
            .joinToString("") { "%02x".format(it) }

    private fun attachmentBytes(id: String): FixtureAnswer {
        val found = todos.values.flatMap { it.attachments }.firstOrNull { it.str("id") == id }
        val type = found?.str("content_type") ?: "image/png"
        val bytes = if (type == "application/pdf") FixtureFiles.pdf("Grundsteuerbescheid") else FixtureFiles.picture()
        return binary(bytes, type, found?.str("name"))
    }

    // ---- writing

    private fun history(todoId: String): JsonObject {
        val todo = todos[todoId] ?: return obj("changes" to emptyList<Any>(), "next_before_seq" to null)
        val logged = log.filter { it.about(todoId) }.asReversed()
        // Every todo was made once, whether or not the run saw it.
        val made =
            SampleChange(
                "made-$todoId",
                0,
                todo.createdAt,
                TodosHistorySample.events(null, todo, ::tagId),
                SampleActor(
                    principal =
                        if (todo.createdBy ==
                            TodosSample.ME_NAME
                        ) {
                            TodosSample.PRINCIPAL
                        } else {
                            TodosSample.PARTNER
                        },
                    label = todo.createdBy,
                ),
            )
        val told =
            logged.any { change ->
                change.events.any { it.str("op") == "create" && it.str("todo_id") == todoId }
            }
        val all = if (told) logged else logged + made
        return obj("changes" to all.map { it.wire() }, "next_before_seq" to null)
    }

    private fun tagId(
        todo: SampleTodo,
        name: String,
    ): String =
        arranged.tags
            .firstOrNull { it.list == todo.listId && it.name == name }
            ?.id
            .orEmpty()

    private fun eventsAfter(after: Long): JsonObject {
        val newer = events.filter { (it.str("seq")?.toLong() ?: 0) > after }
        return obj("events" to newer, "head" to seq, "reset" to false)
    }

    private fun newTodo(
        id: String,
        title: String,
        list: String,
    ) = SampleTodo(
        id = id,
        number = nextNumber++,
        title = title,
        listId = list,
        rank = "n%04d".format(nextNumber),
        createdAt = time.now(),
    )

    /** Runs [write] as the change [changeId] over the todos [touched], remembering what it was before. */
    private fun change(
        changeId: String,
        touched: List<String>,
        undoOf: String? = null,
        write: () -> Unit,
    ) {
        val before = touched.associateWith { todos[it] }
        val oldDesk = desk
        val oldCompletions = completions
        val oldArranged = arranged
        write()
        seq++
        val written = ArrayList<JsonObject>()
        touched.forEach { id ->
            todos[id]?.let { todos = todos + (id to it.copy(version = it.version + 1, seq = seq)) }
            val own = TodosHistorySample.events(before[id], todos[id], ::tagId).toMutableList()
            val onDesk = desk.any { it.todoId == id }
            if (onDesk != oldDesk.any { it.todoId == id }) {
                val op = if (onDesk) "create" else "delete"
                own += obj("entity" to "desk_item", "entity_id" to id, "todo_id" to id, "op" to op)
            }
            written += own
            events +=
                obj(
                    "seq" to seq,
                    "todo_id" to id,
                    "change_id" to changeId,
                    "entity" to "todo",
                    "entity_id" to id,
                    "list_id" to (todos[id] ?: before[id])?.listId,
                    "op" to if (before[id] == null) "create" else "update",
                    "before" to null,
                    "after" to null,
                )
        }
        log += SampleChange(changeId, seq, time.now(), written, undoOf = undoOf)
        changes[changeId] =
            Undoable(before, touched.associateWith { todos[it]?.version ?: 0 }, oldDesk, oldCompletions, oldArranged)
    }

    private fun apply(request: JsonObject): FixtureAnswer {
        val changeId = request.str("change_id") ?: return todosRefusal(422, "bad_request", "A change needs an id.")
        results[changeId]?.let { return answer(it.with("replayed" to true)) }
        val ops = request.listAt("ops").filterIsInstance<JsonObject>()
        // The server says no to the whole change before it writes any of it.
        ops.firstNotNullOfOrNull { arranged.refusal(it) }?.let { return todosRefusal(422, "op", it) }
        val touched =
            ops
                .flatMap { op ->
                    val tag = (op.str("name") ?: op.str("from")).takeIf { op.str("op").orEmpty().startsWith("tag.") }
                    val made = op.str("id")?.takeIf { op.str("op") == "todo.create" } ?: target(op)?.id
                    if (tag == null) listOfNotNull(made) else todos.values.filter { tag in it.tags }.map { it.id }
                }.distinct()
        val stale =
            ops.firstOrNull { op ->
                val base = op.str("if_body_hash")
                base != null && target(op)?.let(::bodyHash) != base
            }
        if (stale != null) return todosRefusal(409, "conflict", "The description changed since you read it.")
        val opResults = ArrayList<JsonObject>()
        var applied = 0
        change(changeId, touched) {
            ops.forEachIndexed { index, op ->
                val id = run(op)
                if (id != null) applied++
                opResults +=
                    obj(
                        "index" to index,
                        "ok" to (id != null),
                        "id" to id,
                        "ref" to id?.let { todos[it] }?.let { "T-${it.number}" },
                        "error" to
                            if (id != null) {
                                null
                            } else {
                                obj("error" to "not_found", "message" to "That todo is not there any more.")
                            },
                    )
            }
        }
        val result =
            obj(
                "applied" to applied,
                "of" to ops.size,
                "replayed" to false,
                "results" to opResults,
                // Without descriptions, as the server answers a change.
                "todos" to touched.mapNotNull { todos[it] }.map { out(it, body = false) },
                "events" to events.filter { it.str("change_id") == changeId },
                "change" to null,
            )
        results[changeId] = result
        return answer(result)
    }

    private fun undo(
        changeId: String,
        undoId: String?,
    ): FixtureAnswer {
        val done = changes[changeId] ?: return todosRefusal(404, "not_found", "Nothing to undo.")
        if (done.after.any { (id, version) -> todos[id]?.version != version && todos[id] != null }) {
            return todosRefusal(409, "undo_conflict", "It changed since, so it stays as it is.")
        }
        val id = undoId ?: "undo-$changeId"
        change(id, done.before.keys.toList(), undoOf = changeId) {
            done.before.forEach { (todoId, before) ->
                // The version goes on from where it is, so an app's older copy never looks newer.
                val version = todos[todoId]?.version ?: 0
                todos = if (before == null) todos - todoId else todos + (todoId to before.copy(version = version))
            }
            done.desk?.let { desk = it }
            done.completions?.let { completions = it }
            done.arranged?.let { arranged = it }
        }
        log.replaceAll { if (it.id == changeId) it.copy(undoneBy = id) else it }
        changes.remove(changeId)
        val restored =
            done.before.keys
                .mapNotNull { todos[it] }
                .map { out(it, body = false) }
        return answer(
            obj(
                "applied" to 1,
                "of" to 1,
                "replayed" to false,
                "results" to emptyList<Any>(),
                "todos" to restored,
                "events" to events.filter { it.str("change_id") == id },
                "change" to null,
            ),
        )
    }

    /** The todo an op is about; one that names only a file, a link or a reminder is about the todo that has it. */
    private fun target(op: JsonObject): SampleTodo? =
        op.str("todo")?.let(::find)
            ?: op.str("id")?.let { id ->
                todos.values.firstOrNull { t -> (t.nudges + t.attachments + t.links).any { it.str("id") == id } }
            }

    private fun put(todo: SampleTodo) {
        todos = todos + (todo.id to todo)
    }

    /** One op of the document's ops list; answers the id it wrote, null when it names nothing. */
    private fun run(op: JsonObject): String? {
        val kind = op.str("op").orEmpty()
        if (kind == "todo.create") return create(op)
        arranged.with(op)?.let { next ->
            arranged = next
            retag(op)
            return op.str("id") ?: op.str("list") ?: "prefs"
        }
        if (kind.startsWith("desk.")) return deskOp(kind, op)
        if (kind in PART_REMOVALS) return removePart(op.str("id").orEmpty())
        if (kind == "nudge.snooze") return snooze(op.str("id").orEmpty(), op.int("minutes") ?: 60)
        val todo = target(op) ?: return null
        when (kind) {
            "todo.complete" -> complete(todo, op.str("as") ?: "done")
            "todo.skip" -> complete(todo, "skipped")
            "todo.reopen", "todo.restore" -> {
                put(todo.copy(status = "open", completedAt = null))
                completions = completions.filterNot { it.todoId == todo.id && todo.repeat == null }
            }
            "todo.delete" -> put(todo.copy(status = "deleted"))
            "todo.update" -> put(update(todo, op.objectAt("set") ?: JsonObject(emptyMap())))
            "todo.tag" ->
                put(todo.copy(tags = (todo.tags + op.strings("add")).distinct() - op.strings("remove").toSet()))
            "todo.body" ->
                put(
                    todo.copy(
                        body =
                            op.str("set")
                                ?: (op.str("prepend").orEmpty() + todo.body + op.str("append").orEmpty()),
                        sealedBody = op.str("sealed") ?: todo.sealedBody,
                    ),
                )
            "todo.move" ->
                put(
                    todo.copy(
                        listId = op.str("list") ?: todo.listId,
                        parentId = if ("parent" in op) op.str("parent")?.let(::find)?.id else todo.parentId,
                        rank = rankAt(op["position"], todo.rank),
                    ),
                )
            "todo.encrypt" ->
                put(
                    todo.copy(
                        title = "Encrypted todo",
                        body = "",
                        sealedTitle = op.str("sealed_title"),
                        sealedBody = op.str("sealed_body"),
                    ),
                )
            "todo.decrypt" ->
                put(
                    todo.copy(
                        title = op.str("title").orEmpty(),
                        body = op.str("body").orEmpty(),
                        sealedTitle = null,
                        sealedBody = null,
                    ),
                )
            "nudge.defaults" -> put(withDefaultNudges(todo))
            "nudge.set" -> put(todo.copy(nudges = todo.nudges + nudge(op, todo)))
            "attachment.add" -> {
                val (type, size) = blobs[op.str("blob")] ?: ("image/png" to 2048)
                val added = TodosSample.attachment(op.str("id").orEmpty(), op.str("name").orEmpty(), type, size)
                put(todo.copy(attachments = todo.attachments + added))
            }
            "link.add" ->
                put(
                    todo.copy(
                        links =
                            todo.links +
                                obj(
                                    "id" to op.str("id"),
                                    "kind" to op.str("kind"),
                                    "target" to op.str("target"),
                                    "label" to op.str("label"),
                                    "url" to "/session/${op.str("target")}",
                                ),
                    ),
                )
            else -> return null
        }
        return todo.id
    }

    private fun snooze(
        id: String,
        minutes: Int,
    ): String? {
        val todo = todos.values.firstOrNull { t -> t.nudges.any { it.str("id") == id } } ?: return null
        val at = LocalDateTime.now().plusMinutes(minutes.toLong())
        val moved =
            nudge(
                obj(
                    "id" to id,
                    "at" to obj("date" to "${at.toLocalDate()}", "time" to "%02d:%02d".format(at.hour, at.minute)),
                ),
                todo,
            )
        put(todo.copy(nudges = todo.nudges.map { if (it.str("id") == id) moved else it }))
        return todo.id
    }

    /** What a tag's new name, its merging or its end does to the todos that carry it. */
    private fun retag(op: JsonObject) {
        val old = (op.str("name") ?: op.str("from")).takeIf { op.str("op").orEmpty().startsWith("tag.") } ?: return
        val new = op.str("into") ?: op.objectAt("set")?.str("name") ?: old.takeIf { op.str("op") == "tag.update" }
        todos =
            todos.mapValues { (_, todo) ->
                if (todo.listId != op.str("list") || old !in todo.tags) {
                    todo
                } else {
                    todo.copy(tags = todo.tags.mapNotNull { if (it == old) new else it }.distinct())
                }
            }
    }

    private fun create(op: JsonObject): String? {
        val id = op.str("id") ?: return null
        if (id in todos) return id
        val parent = op.str("parent")?.let(::find)
        val whenSet = op.objectAt("when")
        val deadline = op.objectAt("deadline")
        put(
            newTodo(id, op.str("title") ?: "Encrypted todo", parent?.listId ?: op.str("list") ?: TodosFixtures.PERSONAL)
                .copy(
                    parentId = parent?.id,
                    body = op.str("body").orEmpty(),
                    date = whenSet?.str("date"),
                    time = whenSet?.str("time"),
                    minutes = whenSet?.int("minutes"),
                    repeat = op.objectAt("repeat"),
                    deadline = deadline?.str("date"),
                    leadDays = deadline?.int("lead_days"),
                    horizon = op.str("horizon") ?: "whenever",
                    someday = op.flag("someday") ?: false,
                    tags = op.strings("tags"),
                    sealedTitle = op.str("sealed_title"),
                    sealedBody = op.str("sealed_body"),
                ),
        )
        op.listAt("nudges").filterIsInstance<JsonObject>().forEach { spec ->
            todos[id]?.let { put(it.copy(nudges = it.nudges + nudge(spec, it))) }
        }
        if (op.flag("desk") == true) desk = desk + SampleDeskItem(uuid(0xfd, nextNumber), id)
        return id
    }

    private fun update(
        todo: SampleTodo,
        set: JsonObject,
    ): SampleTodo {
        var next = if ("when" in set) todo.copy(someday = false) else todo
        set.str("title")?.let { next = next.copy(title = it) }
        set.str("sealed_title")?.let { next = next.copy(sealedTitle = it) }
        set.str("horizon")?.let { next = next.copy(horizon = it) }
        set.flag("someday")?.let { next = next.copy(someday = it) }
        if ("when" in set) {
            val value = set.objectAt("when")
            next = next.copy(date = value?.str("date"), time = value?.str("time"), minutes = value?.int("minutes"))
        }
        if ("deadline" in set) {
            val value = set.objectAt("deadline")
            next = next.copy(deadline = value?.str("date"), leadDays = value?.int("lead_days"))
        }
        if ("repeat" in set) next = next.copy(repeat = set.objectAt("repeat"))
        if (next.someday) next = next.copy(date = null, time = null, minutes = null)
        if ("when" in set && next.date != null) next = next.copy(someday = false)
        // What hangs on a day or a deadline goes with it.
        return next.copy(
            repeat = next.repeat.takeIf { next.date != null },
            nudges =
                next.nudges.filter {
                    it.str("kind") == "at" ||
                        if (it.str("basis") == "deadline") next.deadline != null else next.date != null
                },
        )
    }

    private fun complete(
        todo: SampleTodo,
        kind: String,
    ) {
        completions = completions +
            SampleCompletion(uuid(0xfc, completions.size + 100), todo.id, time.now(), kind = kind)
        val repeat = todo.repeat
        if (repeat != null && kind != "dropped") {
            var next = step(if (repeat.str("mode") == "after_done") time.today else date(todo), repeat)
            while (!next.isAfter(time.today)) next = step(next, repeat)
            put(todo.copy(date = next.toString(), completedCount = todo.completedCount + 1))
        } else {
            put(todo.copy(status = if (kind == "dropped") "dropped" else "done", completedAt = time.now()))
        }
    }

    private fun date(todo: SampleTodo): LocalDate = todo.date?.let(LocalDate::parse) ?: time.today

    private fun rankAt(
        position: JsonElement?,
        current: String,
    ): String {
        if (position == null || position is JsonNull) return current
        val at = position as? JsonObject ?: return if (position.toString() == "\"first\"") "a" else "z"
        at.str("after")?.let { return (find(it)?.rank ?: current) + "5" }
        at.str("before")?.let { return (find(it)?.rank ?: current).dropLast(1) + " " }
        return current
    }

    /** [todo] with the reminders of the settings in place of those it had from there. */
    private fun withDefaultNudges(todo: SampleTodo): SampleTodo {
        val defaults = prefs().objectAt("default_nudges") ?: JsonObject(emptyMap())
        val day =
            if (todo.date == null) {
                null
            } else if (todo.time != null) {
                "timed"
            } else {
                "day"
            }

        fun of(
            kind: String,
            basis: String,
        ) = defaults.listAt(kind).filterIsInstance<JsonObject>().map { entry ->
            val id = uuid(0xfa, ++nextNumber)
            nudge(obj("id" to id, "before" to entry.with("basis" to basis)), todo).with("origin" to "default")
        }
        val given =
            day?.let { of(it, "when") }.orEmpty() +
                if (todo.deadline == null) emptyList() else of("deadline", "deadline")
        return todo.copy(nudges = todo.nudges.filterNot { it.str("origin") == "default" } + given)
    }

    private fun nudge(
        op: JsonObject,
        todo: SampleTodo,
    ): JsonObject {
        val at = op.objectAt("at")
        val before = op.objectAt("before")
        val date = at?.str("date") ?: todo.date ?: time.day(0)
        val clock = at?.str("time") ?: before?.str("time") ?: todo.time ?: "09:00"
        val fire =
            LocalDateTime
                .of(LocalDate.parse(date), LocalTime.parse(clock))
                .minusDays((before?.int("days") ?: 0).toLong())
                .minusMinutes((before?.int("minutes") ?: 0).toLong())
        return obj(
            "id" to op.str("id"),
            "todo_id" to todo.id,
            "kind" to if (at != null) "at" else "before",
            "basis" to before?.str("basis"),
            "days" to before?.int("days"),
            "time" to clock,
            "offset_minutes" to before?.int("minutes"),
            "date" to at?.str("date"),
            "fire_at" to
                time.at(fire.toLocalDate().toEpochDay() - time.today.toEpochDay(), fire.toLocalTime().toString()),
            "state" to "armed",
            "origin" to null,
            "delivered" to null,
            "reason" to null,
        )
    }

    private fun removePart(id: String): String? {
        val todo =
            todos.values.firstOrNull { t -> (t.nudges + t.attachments + t.links).any { it.str("id") == id } }
                ?: return null
        put(
            todo.copy(
                nudges = todo.nudges.filterNot { it.str("id") == id },
                attachments = todo.attachments.filterNot { it.str("id") == id },
                links = todo.links.filterNot { it.str("id") == id },
            ),
        )
        return todo.id
    }

    /** [item] put into [rest] where the op's `position` says; at the end when it says nothing. */
    private fun placed(
        item: SampleDeskItem,
        rest: List<SampleDeskItem>,
        op: JsonObject,
    ): List<SampleDeskItem> {
        val position = op["position"] as? JsonObject
        val anchor = position?.str("after") ?: position?.str("before")
        val found = if (anchor == null) -1 else rest.indexOfFirst { it.id == anchor || it.todoId == anchor }
        val index =
            when {
                found >= 0 -> if (position?.str("after") != null) found + 1 else found
                op.str("position") == "first" -> 0
                else -> rest.size
            }
        return rest.take(index) + item + rest.drop(index)
    }

    private fun deskOp(
        kind: String,
        op: JsonObject,
    ): String? {
        val item = op.str("item")
        when (kind) {
            "desk.add" -> {
                val todo = target(op) ?: return null
                if (desk.none { it.todoId == todo.id }) {
                    desk = placed(SampleDeskItem(uuid(0xfd, ++nextNumber), todo.id), desk, op)
                }
                return todo.id
            }
            "desk.divider" -> desk = placed(SampleDeskItem(op.str("id").orEmpty(), null, op.str("title")), desk, op)
            "desk.remove" -> desk = desk.filterNot { it.id == item || it.todoId == item }
            "desk.clear" ->
                desk = desk.filter { op.str("what") == "done" && todos[it.todoId]?.status != "done" }
            "desk.move" -> {
                val moved = desk.firstOrNull { it.id == item || it.todoId == item } ?: return null
                desk = placed(moved, desk - moved, op)
            }
            else -> return null
        }
        return item ?: op.str("id") ?: "desk"
    }

    // ---- reading a typed line

    private class Token(
        val kind: String,
        val range: IntRange,
        val display: String,
        val value: Any?,
    )

    private fun tokens(text: String): List<Token> {
        val found = ArrayList<Token>()
        DAY_WORDS.forEach { (word, offset) ->
            Regex("(?i)(?<![\\p{L}])$word(?![\\p{L}])").find(text)?.let {
                found += Token("when", it.range, it.value, time.day(offset))
            }
        }
        CLOCK.find(text)?.let {
            val hour = it.groupValues[1].ifEmpty { it.groupValues[3] }.toInt()
            val minute = it.groupValues[2].ifEmpty { "00" }
            if (hour < 24) found += Token("when", it.range, it.value, "%02d:%s".format(hour, minute))
        }
        TAG.findAll(text).forEach { found += Token("tag", it.range, it.value, it.groupValues[1]) }
        Regex("(?<=\\s|^)!(?=\\s|$)").find(text)?.let { found += Token("horizon", it.range, "Next", "now") }
        return found.sortedBy { it.range.first }
    }

    private fun parse(
        text: String,
        list: String?,
    ): JsonObject {
        val found = tokens(text)
        var title = text
        found.sortedByDescending { it.range.first }.forEach { title = title.removeRange(it.range) }
        title = title.replace(Regex("\\s+"), " ").trim()
        val clock = found.map { it.value.toString() }.firstOrNull { ':' in it && it.length == 5 }
        val date =
            found.map { it.value.toString() }.firstOrNull { it.length == 10 && it[4] == '-' }
                ?: clock?.let { time.day(0) }
        val tags = found.filter { it.kind == "tag" }.map { it.value.toString() }
        val horizon = found.firstOrNull { it.kind == "horizon" }?.value
        val whenSet = date?.let { obj("date" to it, "time" to clock, "minutes" to null) }
        val create =
            linkedMapOf<String, Any?>(
                "op" to "todo.create",
                "id" to uuid(0xf7, ++nextNumber),
                "title" to title,
                "list" to list,
                "when" to whenSet,
                "tags" to tags,
                "horizon" to horizon,
            ).filterValues { it != null }
        return obj(
            "title" to title,
            "tokens" to
                found.map {
                    obj(
                        "kind" to it.kind,
                        "start" to it.range.first,
                        "end" to it.range.last + 1,
                        "display" to it.display,
                        "value" to it.value,
                    )
                },
            "fields" to
                obj(
                    "when" to whenSet,
                    "deadline" to null,
                    "horizon" to horizon,
                    "someday" to false,
                    "tags" to tags,
                    "list" to list,
                    "parent" to null,
                    "desk" to false,
                    "repeat" to null,
                    "nudges" to emptyList<Any>(),
                ),
            "clears" to emptyList<Any>(),
            "issues" to emptyList<Any>(),
            "create_op" to create,
        )
    }

    private fun compose(
        text: String,
        list: String?,
    ): JsonObject {
        val lines = text.split(Regex("[\\n,;]| und ")).map { it.trim() }.filter { it.isNotEmpty() }
        return obj("model" to "sample", "ops" to lines.map { parse(it, list).objectAt("create_op") })
    }

    private fun search(q: String): JsonObject {
        val found =
            todos.values
                .filter { it.status != "deleted" && q.isNotBlank() }
                .filter { t -> (listOf(t.title, t.body) + t.tags).any { it.contains(q, ignoreCase = true) } }
                .sortedWith(compareBy({ it.status != "open" }, { it.rank }))

        fun parts(text: String): List<JsonObject> {
            val at = text.indexOf(q, ignoreCase = true)
            if (at < 0) return listOf(obj("t" to text, "m" to false))
            return listOf(
                text.substring(0, at) to false,
                text.substring(at, at + q.length) to true,
                text.substring(at + q.length) to false,
            ).filter { it.first.isNotEmpty() }.map { obj("t" to it.first, "m" to it.second) }
        }

        fun hit(todo: SampleTodo) =
            obj(
                "todo" to out(todo, body = false),
                "title_parts" to parts(todo.title),
                "breadcrumb" to
                    listOf(
                        arranged.lists
                            .firstOrNull { it.id == todo.listId }
                            ?.name
                            .orEmpty(),
                    ),
                "snippet" to
                    todo.body.takeIf { it.contains(q, ignoreCase = true) }?.let {
                        obj("field" to "body", "parts" to parts(it.take(120)), "cut_start" to false, "cut_end" to true)
                    },
                "why" to null,
            )
        val open = found.filter { it.status == "open" }
        return obj(
            "todos" to found.map(::hit),
            "top" to
                q
                    .trim()
                    .toIntOrNull()
                    ?.let { n -> todos.values.firstOrNull { it.number == n } }
                    ?.let(::hit),
            "fewer" to emptyList<Any>(),
            "tags" to
                tags()
                    .filter { it.str("name").orEmpty().contains(q, ignoreCase = true) && q.isNotBlank() }
                    .map {
                        obj(
                            "tag" to it,
                            "parts" to parts(it.str("name").orEmpty()),
                            "lead" to it.str("name").orEmpty().startsWith(q, ignoreCase = true),
                        )
                    },
            "lists" to
                lists()
                    .filter { it.str("name").orEmpty().contains(q, ignoreCase = true) && q.isNotBlank() }
                    .map {
                        obj(
                            "list" to it,
                            "parts" to parts(it.str("name").orEmpty()),
                            "lead" to it.str("name").orEmpty().startsWith(q, ignoreCase = true),
                        )
                    },
            "views" to
                views()
                    .filter { it.str("name").orEmpty().contains(q, ignoreCase = true) && q.isNotBlank() }
                    .map {
                        obj(
                            "view" to it,
                            "parts" to parts(it.str("name").orEmpty()),
                            "lead" to it.str("name").orEmpty().startsWith(q, ignoreCase = true),
                        )
                    },
            "counts" to
                obj("open" to open.size, "closed" to found.size - open.size, "deleted" to 0, "capped" to false),
            "offers" to
                if (q.isBlank()) {
                    emptyList()
                } else {
                    listOf(
                        obj(
                            "kind" to "create",
                            "label" to "Create „$q“",
                            "q" to q,
                            "total" to null,
                        ),
                    )
                },
            "query" to
                obj(
                    "raw" to q,
                    "normalized" to q,
                    "structured" to false,
                    "tokens" to emptyList<Any>(),
                    "issues" to emptyList<Any>(),
                    "corrections" to emptyList<Any>(),
                    "defaults" to emptyList<Any>(),
                    "pending" to null,
                ),
            "recents" to recents.takeIf { q.isBlank() },
            "examples" to listOf("tag:Anrufe", "is:done", "deadline:<=7d").takeIf { q.isBlank() },
            "repeated" to listOf("Geburtstag").takeIf { q.isBlank() },
            "next_cursor" to null,
            "partial" to false,
            "seq" to seq,
            "took_ms" to 3,
        )
    }

    private fun todosRefusal(
        code: Int,
        error: String,
        message: String,
    ) = answer(obj("error" to error, "message" to message), code)

    private companion object {
        val PART_REMOVALS = setOf("attachment.remove", "nudge.remove", "link.remove")

        /** The sample todo that has a past. */
        const val TAX_LETTER = 24
        val HORIZONS = listOf("now" to "Next", "week" to "This week", "soon" to "Soon", "whenever" to "Whenever")
        val DAY_WORDS =
            listOf("heute" to 0L, "morgen" to 1L, "übermorgen" to 2L, "today" to 0L, "tomorrow" to 1L)
        val CLOCK = Regex("(?i)(?<![\\d])(?:um )?(\\d{1,2}):(\\d{2})(?: Uhr)?|um (\\d{1,2}) Uhr")
        val TAG = Regex("#([\\p{L}\\d_-]+)")

        /** The fields of the query language. */
        val FIELDS =
            (
                "tag list is has horizon when deadline created updated completed by session link text title key " +
                    "parent under number changed file"
            ).split(' ').toSet()
    }
}
