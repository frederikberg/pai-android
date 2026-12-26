package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/*
 * The Todos wire, as far as the phone reads it. The server's OpenAPI document (`docs/api/todos.openapi.json`)
 * is the source, not the TypeScript snapshot: Todos has no declarations there. Only the fields the app uses
 * are modelled; unknown ones are ignored. Writes are `JsonObject` ops sent as the server defines them.
 */

/** A todo's state. */
@Serializable
@JvmInline
value class TodoStatus(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known
    val isOpen: Boolean get() = raw == Open.raw

    companion object {
        val Open = TodoStatus("open")
        val Done = TodoStatus("done")
        val Dropped = TodoStatus("dropped")
        val Deleted = TodoStatus("deleted")
        val known: Set<String> = setOf(Open, Done, Dropped, Deleted).map { it.raw }.toSet()
    }
}

/** How soon a todo is meant to be dealt with; the wire value `now` is shown as Next. */
@Serializable
@JvmInline
value class TodoHorizon(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Now = TodoHorizon("now")
        val Week = TodoHorizon("week")
        val Soon = TodoHorizon("soon")
        val Whenever = TodoHorizon("whenever")
        val known: Set<String> = setOf(Now, Week, Soon, Whenever).map { it.raw }.toSet()
    }
}

/**
 * The day a todo is meant for, with an optional time of day that is orientation only. [minutes] is how long a
 * timed todo lasts (1..1440), present only with a [time].
 */
@Serializable
data class TodoWhen(
    val date: String,
    val time: String? = null,
    val minutes: Int? = null,
)

/** The day a todo is owed. */
@Serializable
data class TodoDeadline(
    val date: String,
    @SerialName("lead_days") val leadDays: Int? = null,
)

/** The parent of a subtask shown away from it. */
@Serializable
data class TodoParent(
    val number: Int? = null,
    val title: String,
    /** The parent's title as an envelope when it is encrypted; [title] is then the placeholder. */
    @SerialName("sealed_title") val sealedTitle: String? = null,
)

@Serializable
data class Todo(
    val id: String,
    val number: Int? = null,
    val title: String,
    val status: TodoStatus = TodoStatus.Open,
    @SerialName("list_id") val listId: String,
    @SerialName("parent_id") val parentId: String? = null,
    val parent: TodoParent? = null,
    val depth: Int = 0,
    val rank: String = "",
    val horizon: TodoHorizon = TodoHorizon.Whenever,
    @SerialName("when") val whenDay: TodoWhen? = null,
    val deadline: TodoDeadline? = null,
    val someday: Boolean = false,
    val asleep: Boolean = false,
    val tags: List<String> = emptyList(),
    /** The tags a parent passes down. */
    @SerialName("inherited_tags") val inheritedTags: List<String> = emptyList(),
    /** On this person's desk. */
    @SerialName("on_desk") val onDesk: Boolean = false,
    /** The person has a reminder on it. */
    @SerialName("has_nudge") val hasNudge: Boolean = false,
    val attachments: List<TodoAttachment> = emptyList(),
    val links: List<TodoLink> = emptyList(),
    val body: String? = null,
    @SerialName("body_preview") val bodyPreview: String = "",
    /** Names the description as the server holds it, so a save can say which text it was written over. */
    @SerialName("body_hash") val bodyHash: String = "",
    /**
     * Set while the todo is encrypted: the envelope of `{"title"}`. [title] is then the placeholder `Encrypted
     * todo`, [body] and [bodyPreview] empty, and only a device with the person's key reads the words.
     */
    @SerialName("sealed_title") val sealedTitle: String? = null,
    /** The envelope of `{"body"}` of an encrypted todo with a description, sent when [body] is. */
    @SerialName("sealed_body") val sealedBody: String? = null,
    @SerialName("children_open") val childrenOpen: Int = 0,
    @SerialName("children_total") val childrenTotal: Int = 0,
    @SerialName("completed_at") val completedAt: String? = null,
    /** A repeating todo's rule; [TodoRepeat] reads it. */
    val repeat: JsonElement? = null,
    /** True for an ancestor an answer includes only so a match has its place. */
    val context: Boolean? = null,
    @SerialName("folded_ids") val foldedIds: List<String>? = null,
    val version: Int = 0,
)

@Serializable
data class TodoListCounts(
    val open: Int = 0,
)

/** One list the person sees. [kind] is `personal`, `shared` or `issues`; [role] says what they may do in it. */
@Serializable
data class TodoList(
    val id: String,
    val name: String,
    val kind: String = "personal",
    val role: String = "viewer",
    val locked: Boolean = false,
    val archived: Boolean = false,
    /** A key of the shared symbols and of the shared colours; null while nobody chose one. */
    val icon: String? = null,
    val color: String? = null,
    /** `list`, or `checklist` for things that are ticked again and again. */
    val layout: String = "list",
    val counts: TodoListCounts = TodoListCounts(),
    /** Everyone who sees the list, the person included. */
    val members: List<TodoMember> = emptyList(),
) {
    /** Whether the role may create and tick todos here. A filer creates but sees only its own todos. */
    val canWrite: Boolean get() = !locked && role in WRITE_ROLES

    /** Whether the role may tick, reopen and move todos: not a filer, who may only add and edit their own. */
    val canChange: Boolean get() = !locked && role in CHANGE_ROLES

    private companion object {
        val WRITE_ROLES = setOf("owner", "editor", "filer")
        val CHANGE_ROLES = setOf("owner", "editor")
    }
}

/** A saved query the person has; [builtin] names the ones every person starts with. */
@Serializable
data class TodoView(
    val id: String,
    val name: String,
    val builtin: String? = null,
    val query: String = "",
    val layout: String = "list",
    @SerialName("group_by") val groupBy: String = "none",
    val sort: String = "hand",
    val tree: String = "fold",
    val pinned: Boolean = false,
    val rank: String = "",
    val icon: String? = null,
    /** Free fields of the clients; `color` is a key of the shared colours. */
    val display: JsonObject = JsonObject(emptyMap()),
    /** What a todo added in the view gets unless its line says otherwise. */
    val defaults: TodoViewDefaults = TodoViewDefaults(),
) {
    /** Only list and checklist layouts are drawn; days, agenda and the logbook need their own screens. */
    val isPlainList: Boolean get() = layout == "list" || layout == "checklist" || layout == "today"
}

@Serializable
data class TodoPrefs(
    val timezone: String = "UTC",
    @SerialName("day_rollover") val dayRollover: String = "03:30",
    @SerialName("default_list_id") val defaultListId: String? = null,
    /** How many days before its deadline a todo is in Today, unless the todo says otherwise. */
    @SerialName("deadline_lead_days") val deadlineLeadDays: Int = 0,
    @SerialName("default_nudges") val defaultNudges: TodoDefaultNudges = TodoDefaultNudges(),
)

@Serializable
data class TodoTag(
    val id: String,
    @SerialName("list_id") val listId: String,
    val name: String,
    val color: String? = null,
    /** Its todos stay out of views that do not name it. */
    val quiet: Boolean = false,
    @SerialName("open_count") val openCount: Int = 0,
)

/** The caller's lists, views and settings, and the feed position they were read at. */
@Serializable
data class TodosMe(
    val principal: String = "",
    @SerialName("display_name") val displayName: String = "",
    val seq: Long = 0,
    val lists: List<TodoList> = emptyList(),
    val views: List<TodoView> = emptyList(),
    val prefs: TodoPrefs? = null,
    /** Every tag of the person's lists; the Calendar section offers a list's tags for its filter. */
    val tags: List<TodoTag> = emptyList(),
    /** A calendar link or pair of the person needs them: the Calendar section says which. */
    @SerialName("calendar_attention") val calendarAttention: Boolean = false,
    /** How many phones and browsers a reminder of this person reaches; null from a server that does not say. */
    @SerialName("nudge_devices") val nudgeDevices: Int? = null,
)

@Serializable
data class TodoQueryRequest(
    val q: String,
    val group: String? = null,
    val tree: String? = null,
    val sort: String? = null,
    val cursor: String? = null,
)

@Serializable
data class TodoQueryGroup(
    val key: String,
    val label: String,
    val ids: List<String> = emptyList(),
)

@Serializable
data class TodoQueryAnswer(
    val todos: List<Todo> = emptyList(),
    val groups: List<TodoQueryGroup> = emptyList(),
    val total: Int = 0,
    @SerialName("next_cursor") val nextCursor: String? = null,
    val seq: Long = 0,
)

/** One todo with the subtasks `children=1&closed=1` adds. */
@Serializable
data class TodoDetail(
    val todo: Todo,
    val children: List<Todo>? = null,
    /** The person's own reminders on it. */
    val nudges: List<TodoNudge> = emptyList(),
)

/** One change to send: ops applied together under one id the server remembers, so a resend is safe. */
@Serializable
data class TodoChangeRequest(
    @SerialName("change_id") val changeId: String,
    val ops: List<JsonObject>,
    val summary: String? = null,
)

/** `POST /changes/{id}/undo`: the undo is itself a change, under its own id; the server's default mode refuses when anything changed since. */
@Serializable
data class TodoUndoRequest(
    @SerialName("change_id") val changeId: String,
)

/** A refusal: every non-2xx Todos answer has this shape, never a `detail`. */
@Serializable
data class TodosErrorBody(
    val error: String,
    val message: String = "",
)

@Serializable
data class TodoOpResult(
    val index: Int = 0,
    val ok: Boolean = true,
    val id: String? = null,
    val ref: String? = null,
    val error: TodosErrorBody? = null,
    /** What a view saved without defaults could give its new todos; a proposal, nothing is stored. */
    val defaults: TodoViewDefaults? = null,
)

@Serializable
data class TodoApplyResult(
    val applied: Int = 0,
    val replayed: Boolean = false,
    val results: List<TodoOpResult> = emptyList(),
    val todos: List<Todo> = emptyList(),
)

@Serializable
data class TodoParseRequest(
    val text: String,
    val list: String? = null,
)

/** One recognised word of a typed line, by UTF-16 offsets. [kind] is `tag`, `when`, `deadline`, `horizon`, ... */
@Serializable
data class TodoParseToken(
    val display: String,
    val kind: String,
    val start: Int,
    val end: Int,
)

/** What the server read from a line: the `todo.create` op it would send, and the words it took. */
@Serializable
data class TodoParseAnswer(
    val title: String,
    val tokens: List<TodoParseToken> = emptyList(),
    @SerialName("create_op") val createOp: JsonObject,
    val fields: TodoParseFields = TodoParseFields(),
    /** `when` for "no date": the day the page would add stays off. */
    val clears: List<String> = emptyList(),
)

@Serializable
data class TodoEvent(
    val seq: Long,
    @SerialName("todo_id") val todoId: String? = null,
)

@Serializable
data class TodoEventsAnswer(
    val events: List<TodoEvent> = emptyList(),
    val head: Long = 0,
    val reset: Boolean = false,
)
