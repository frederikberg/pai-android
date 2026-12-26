package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoStatus
import com.frederikberg.pai.contract.TodoView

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
    /** What the server groups by: a horizon, a tag, a day; empty for an ungrouped page. */
    val key: String = "",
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
        val list = pageKey?.takeIf { it.startsWith("l/") }?.removePrefix("l/")
        val matched =
            page.todos
                .filter { it.context != true }
                .map { rowOf(it, state) }
                // Deleted or moved to another list here, before the server's next answer says so.
                .filter { it.todo.status != TodoStatus.Deleted && (list == null || it.todo.listId == list) }
        val matchedIds = matched.map { it.todo.id }.toSet()
        val shown = matched.filterNot { it.todo.parentId != null && it.todo.parentId in matchedIds }
        val byId = shown.associateBy { it.todo.id }
        val sections =
            if (page.groups.isEmpty()) {
                listOf(TodoSection(null, shown))
            } else {
                page.groups
                    .map { g -> TodoSection(g.label.takeIf { it.isNotBlank() }, g.ids.mapNotNull(byId::get), g.key) }
                    .filter { it.rows.isNotEmpty() }
            }
        val here = page.todos.map { it.id }.toSet()
        val added =
            state.pending
                .filter { it.pageKey == pageKey && it.todo.parentId == null && it.todo.id !in here }
                .map { rowOf(it.todo, state).copy(pending = true) }
        return when {
            added.isEmpty() -> sections
            // An ungrouped page takes them on top of its one section.
            page.groups.isEmpty() -> listOf(TodoSection(null, added + shown))
            else -> listOf(TodoSection(null, added)) + sections
        }
    }

    /** How many todos the page [key] holds, with what the person did since it was read. */
    fun count(
        page: TodoPage,
        state: TodosState,
        pageKey: String?,
    ): Int {
        val rows = sections(page, state, pageKey).flatMap { it.rows }
        val shown =
            page.todos.count {
                it.context != true &&
                    it.parentId.let { p -> p == null || page.todos.none { t -> t.id == p } }
            }
        return (page.total - shown + rows.count { !it.done }).coerceAtLeast(0)
    }

    fun rowOf(
        todo: Todo,
        state: TodosState,
    ): TodoRow {
        val latest = state.latest(todo)
        val ticked = state.ticked[todo.id]
        val opened = latest.sealedTitle?.let { state.opened[it] }
        return TodoRow(
            latest,
            opened ?: latest.title,
            done = !latest.status.isOpen || ticked != null,
            justTicked = ticked != null,
            movedOn = ticked != null && todo.repeat != null && todo.status.isOpen && todo.whenDay?.date != ticked.day,
            encrypted = latest.sealedTitle != null,
            locked = latest.sealedTitle != null && opened == null,
            parentTitle = latest.parent?.let { p -> p.sealedTitle?.let { state.opened[it] } ?: p.title },
        )
    }

    /**
     * The description of [todo] as this phone reads it: opened when encrypted, null when it cannot be, and null
     * for a todo whose description this read did not carry (a list row has only [Todo.bodyPreview]).
     */
    fun bodyOf(
        todo: Todo,
        state: TodosState,
    ): String? = wordsOf(state.latest(todo), state)

    private fun wordsOf(
        todo: Todo,
        state: TodosState,
    ): String? =
        when {
            todo.sealedBody != null -> state.opened[todo.sealedBody]
            todo.sealedTitle != null -> ""
            todo.body == null && todo.bodyPreview.isNotEmpty() -> null
            else -> todo.body.orEmpty()
        }

    /** The saved views the app can draw: the plain lists, pinned first. */
    fun drawableViews(views: List<TodoView>) =
        views.filter { it.isPlainList }.sortedWith(compareBy({ !it.pinned }, { it.rank }))
}
