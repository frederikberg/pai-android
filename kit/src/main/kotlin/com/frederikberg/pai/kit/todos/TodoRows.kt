package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoHorizon
import com.frederikberg.pai.contract.TodoStatus
import com.frederikberg.pai.contract.TodoView
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One todo as a row shows it: the server's copy with what the person did since laid over it. */
data class TodoRow(
    val todo: Todo,
    val title: String,
    val done: Boolean,
    /** Added here and not yet seen coming back from the server. */
    val pending: Boolean = false,
    /** Ticked by the person during the tick grace. */
    val justTicked: Boolean = false,
    /** A repeating todo the tick moved to its next day, which its day then says. */
    val movedOn: Boolean = false,
    /** Its title and description are encrypted; [title] is the real one when this phone opened it. */
    val encrypted: Boolean = false,
    /** Encrypted and not opened here (no key, or another key): [title] is the placeholder. */
    val locked: Boolean = false,
    /** The parent's title as this phone reads it, for a subtask shown away from its parent. */
    val parentTitle: String? = null,
)

/** A heading and its rows; the heading is null for an ungrouped page. */
data class TodoSection(
    val label: String?,
    val rows: List<TodoRow>,
)

object TodoRows {
    /**
     * The rows of a page in the order the server gave. A row that is only there as an ancestor of a match
     * (`context`) is left out, and so is a match whose parent matched too: it is reached through its
     * parent's sheet.
     */
    fun sections(
        page: TodoPage,
        state: TodosState,
        pageKey: String?,
    ): List<TodoSection> {
        val matched = page.todos.filter { it.context != true }
        val matchedIds = matched.map { it.id }.toSet()
        val shown = matched.filterNot { it.parentId != null && it.parentId in matchedIds }
        val byId = shown.associateBy { it.id }

        fun row(todo: Todo) = rowOf(todo, state)
        val sections =
            if (page.groups.isEmpty()) {
                listOf(TodoSection(null, shown.map(::row)))
            } else {
                page.groups
                    .map { g ->
                        TodoSection(g.label.takeIf { it.isNotBlank() }, g.ids.mapNotNull(byId::get).map(::row))
                    }.filter { it.rows.isNotEmpty() }
            }
        val added =
            state.pending
                .filter { it.pageKey == pageKey && it.parentId == null }
                .map {
                    TodoRow(
                        pendingTodo(it.id, it.title, it.listId),
                        it.title,
                        done = false,
                        pending = true,
                        encrypted = it.encrypted,
                    )
                }
        return if (added.isEmpty()) sections else listOf(TodoSection(null, added)) + sections
    }

    fun rowOf(
        todo: Todo,
        state: TodosState,
    ): TodoRow {
        val status = state.status[todo.id] ?: todo.status
        val ticked = state.ticked[todo.id]
        val opened = todo.sealedTitle?.let { state.opened[it] }
        val title = state.titles[todo.id] ?: opened ?: todo.title
        val encrypted = state.sealing[todo.id] ?: (todo.sealedTitle != null)
        return TodoRow(
            todo,
            title,
            done = status != TodoStatus.Open || ticked != null,
            justTicked = ticked != null,
            movedOn = ticked != null && todo.repeat != null && todo.status.isOpen && todo.whenDay?.date != ticked.day,
            encrypted = encrypted,
            locked = encrypted && todo.sealedTitle != null && opened == null && state.titles[todo.id] == null,
            parentTitle = todo.parent?.let { p -> p.sealedTitle?.let { state.opened[it] } ?: p.title },
        )
    }

    /**
     * The description of [todo] as this phone reads it: opened when encrypted, null when it cannot be, and null
     * for a todo whose description this read did not carry (a list row has only [Todo.bodyPreview]).
     */
    fun bodyOf(
        todo: Todo,
        state: TodosState,
    ): String? =
        when {
            todo.sealedBody != null -> state.opened[todo.sealedBody]
            todo.sealedTitle != null -> ""
            todo.body == null && todo.bodyPreview.isNotEmpty() -> null
            else -> todo.body.orEmpty()
        }

    private fun pendingTodo(
        id: String,
        title: String,
        listId: String?,
    ) = Todo(id = id, title = title, listId = listId.orEmpty())

    /**
     * The words under a title: the day, the deadline, the horizon, tags and what it belongs to. [next]: the day
     * is a repeating todo's next one, after a tick.
     */
    fun meta(
        todo: Todo,
        today: LocalDate,
        next: Boolean = false,
        parentTitle: String? = todo.parent?.title,
    ): List<String> =
        buildList {
            todo.whenDay?.let {
                val day = dayWords(it.date, today) + (it.time?.let { t -> " " + timeWords(t, it.minutes) } ?: "")
                add(if (next) "next: $day" else day)
            }
            todo.deadline?.let { add("due " + dayWords(it.date, today)) }
            if (todo.someday) add("Someday")
            horizonWords(todo.horizon)?.let(::add)
            todo.tags.forEach { add("#$it") }
            if (todo.childrenTotal >
                0
            ) {
                add("${todo.childrenTotal - todo.childrenOpen} of ${todo.childrenTotal} subtasks")
            }
            parentTitle?.let { add("in $it") }
        }

    fun horizonWords(horizon: TodoHorizon): String? =
        when (horizon) {
            TodoHorizon.Now -> "Next"
            TodoHorizon.Week -> "This week"
            TodoHorizon.Soon -> "Soon"
            else -> null
        }

    /** A time of day, with the end after it (`17:00–18:30`) when the todo has a length. */
    fun timeWords(
        time: String,
        minutes: Int?,
    ): String {
        if (minutes == null || minutes !in 1..MAX_MINUTES) return time
        val start = runCatching { LocalTime.parse(time) }.getOrNull() ?: return time
        return time + "\u2013" + start.plusMinutes(minutes.toLong()).format(CLOCK)
    }

    private const val MAX_MINUTES = 1440
    private val CLOCK = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    private val SHORT = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

    fun dayWords(
        iso: String,
        today: LocalDate,
    ): String {
        val day = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return iso
        return when (day) {
            today -> "Today"
            today.plusDays(1) -> "Tomorrow"
            today.minusDays(1) -> "Yesterday"
            else -> day.format(SHORT)
        }
    }

    /** The saved views the app can draw: the plain lists, pinned first. */
    fun drawableViews(views: List<TodoView>) =
        views.filter { it.isPlainList }.sortedWith(compareBy({ !it.pinned }, { it.rank }))
}
