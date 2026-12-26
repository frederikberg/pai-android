package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * What finding and arranging todos read of the Todos wire, from the same OpenAPI document as `Todos.kt`: the days
 * ahead, the logbook, search, and the people of a list.
 */

/** Someone on a list; [principal] is `user:<id>`, or `ns:<name>` for the agents of a person. */
@Serializable
data class TodoMember(
    val principal: String,
    @SerialName("display_name") val displayName: String = "",
    /** `owner`, `editor`, `filer` or `viewer`. */
    val role: String = "viewer",
)

/** Someone the person can share a list with. */
@Serializable
data class TodoPerson(
    val principal: String,
    @SerialName("user_id") val userId: String,
    @SerialName("display_name") val displayName: String = "",
)

@Serializable
data class TodoPeopleAnswer(
    val people: List<TodoPerson> = emptyList(),
)

/** A reminder every todo of a kind gets: [minutes] before its time, or [days] before its day at [time]. */
@Serializable
data class TodoDefaultNudge(
    val minutes: Int? = null,
    val days: Int? = null,
    val time: String? = null,
)

/** The reminders todos get by themselves: with a day and a time, with only a day, with a deadline. */
@Serializable
data class TodoDefaultNudges(
    val timed: List<TodoDefaultNudge> = emptyList(),
    val day: List<TodoDefaultNudge> = emptyList(),
    val deadline: List<TodoDefaultNudge> = emptyList(),
)

/** A later turn of a repeating todo, which exists only once the one before it is done. */
@Serializable
data class TodoGhost(
    @SerialName("todo_id") val todoId: String,
    val date: String,
)

@Serializable
data class TodoUpcomingDay(
    val date: String,
    val todos: List<String> = emptyList(),
    val deadlines: List<String> = emptyList(),
    val ghosts: List<TodoGhost> = emptyList(),
)

/** The days ahead, what lies beyond them ([later]) and what has no day ([someday]), with the todos by id. */
@Serializable
data class TodoUpcomingAnswer(
    val days: List<TodoUpcomingDay> = emptyList(),
    val earlier: List<TodoUpcomingDay> = emptyList(),
    val later: List<String> = emptyList(),
    val someday: List<String> = emptyList(),
    val todos: Map<String, Todo> = emptyMap(),
)

/** One time a todo was finished; [kind] is `done`, `dropped` or `skipped`. */
@Serializable
data class TodoLogEntry(
    @SerialName("completion_id") val completionId: String,
    @SerialName("todo_id") val todoId: String,
    val at: String,
    val kind: String = "done",
    @SerialName("by_label") val byLabel: String = "",
    @SerialName("by_you") val byYou: Boolean = true,
)

@Serializable
data class TodoLogDay(
    val date: String,
    val entries: List<TodoLogEntry> = emptyList(),
)

@Serializable
data class TodoLogbookAnswer(
    val days: List<TodoLogDay> = emptyList(),
    val todos: Map<String, Todo> = emptyMap(),
    @SerialName("next_cursor") val nextCursor: String? = null,
)

/** How many open todos a view holds, or why its query is not read any more. */
@Serializable
data class TodoViewCount(
    val id: String,
    val count: Int? = null,
    val error: String? = null,
)

@Serializable
data class TodoViewCountsAnswer(
    val views: List<TodoViewCount> = emptyList(),
)

@Serializable
data class TodoExplainRequest(
    val q: String,
)

/** A query the server can read; one it cannot is a refusal. */
@Serializable
data class TodoExplainAnswer(
    val normalized: String = "",
)

@Serializable
data class TodoSearchRequest(
    val q: String,
    val cursor: String? = null,
)

/** A run of text; [m] when it is what the search matched. */
@Serializable
data class TodoTextPart(
    val t: String,
    val m: Boolean = false,
)

@Serializable
data class TodoSnippet(
    val field: String = "body",
    val parts: List<TodoTextPart> = emptyList(),
)

@Serializable
data class TodoSearchHit(
    val todo: Todo,
    @SerialName("title_parts") val titleParts: List<TodoTextPart> = emptyList(),
    /** The list and the parents it is under. */
    val breadcrumb: List<String> = emptyList(),
    val snippet: TodoSnippet? = null,
)

/** [lead]: its name begins with everything typed. */
@Serializable
data class TodoTagHit(
    val tag: TodoTag,
    val lead: Boolean = false,
)

@Serializable
data class TodoListHit(
    val list: TodoList,
    val lead: Boolean = false,
)

@Serializable
data class TodoViewHit(
    val view: TodoView,
    val lead: Boolean = false,
)

@Serializable
data class TodoSearchCorrection(
    val from: String,
    val to: String,
)

@Serializable
data class TodoSearchToken(
    val kind: String,
)

@Serializable
data class TodoSearchIssue(
    val message: String = "",
)

@Serializable
data class TodoSearchPending(
    val field: String = "",
)

/** How the server read the text; [normalized] is the same search as a view can keep it. */
@Serializable
data class TodoSearchQuery(
    val raw: String = "",
    val normalized: String = "",
    val corrections: List<TodoSearchCorrection> = emptyList(),
    val tokens: List<TodoSearchToken> = emptyList(),
    val issues: List<TodoSearchIssue> = emptyList(),
    val pending: TodoSearchPending? = null,
)

/** Something the server offers to do with the text: `create` a todo of it, `save_view`, … */
@Serializable
data class TodoSearchOffer(
    val kind: String,
    val q: String? = null,
)

/** What was opened from search before; [target] is an id, `<list>:<tag>` for a tag, or the text of a search. */
@Serializable
data class TodoRecent(
    val kind: String,
    val target: String,
)

@Serializable
data class TodoSearchAnswer(
    val query: TodoSearchQuery = TodoSearchQuery(),
    /** The one todo a number or a link names. */
    val top: TodoSearchHit? = null,
    val todos: List<TodoSearchHit> = emptyList(),
    /** Todos that hold only some of the words. */
    val fewer: List<TodoSearchHit> = emptyList(),
    val tags: List<TodoTagHit> = emptyList(),
    val lists: List<TodoListHit> = emptyList(),
    val views: List<TodoViewHit> = emptyList(),
    val offers: List<TodoSearchOffer> = emptyList(),
    val recents: List<TodoRecent>? = null,
    /** Searches the person keeps running. */
    val repeated: List<String>? = null,
    val examples: List<String>? = null,
    @SerialName("next_cursor") val nextCursor: String? = null,
)
