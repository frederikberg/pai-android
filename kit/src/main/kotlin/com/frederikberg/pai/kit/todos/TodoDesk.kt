package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoDeskItem
import com.frederikberg.pai.contract.TodoStatus

/** The desk as the server last answered, and the todos on it. */
data class TodoDesk(
    val items: List<TodoDeskItem> = emptyList(),
    val todos: Map<String, Todo> = emptyMap(),
)

/** One line of the desk: a section's heading or a todo. [key] is its place on the desk. */
sealed interface DeskRow {
    val key: String

    data class Section(
        override val key: String,
        val title: String,
    ) : DeskRow

    data class Item(
        override val key: String,
        val row: TodoRow,
    ) : DeskRow
}

object DeskRows {
    /** The desk in its order with what the person did since; a todo that is deleted or that nobody sent is left out. */
    fun of(state: TodosState): List<DeskRow> {
        val desk = state.desk ?: return emptyList()
        val known = HashMap(desk.todos)
        state.pages.values.forEach { page -> page.todos.forEach { known.putIfAbsent(it.id, it) } }
        state.created.forEach { known.putIfAbsent(it.id, it) }
        return ordered(desk.items, state.drawn).mapNotNull { item ->
            if (item.isSection) return@mapNotNull DeskRow.Section(item.id, item.title.orEmpty())
            val row = known[item.todoId]?.let { TodoRows.rowOf(it, state) } ?: return@mapNotNull null
            DeskRow.Item(item.id, row).takeIf { row.todo.status != TodoStatus.Deleted }
        }
    }

    /** [items] with the desk ops of [drawn] applied, as the server applies them. */
    internal fun ordered(
        items: List<TodoDeskItem>,
        drawn: List<DrawnChange>,
    ): List<TodoDeskItem> {
        var desk = items

        fun at(id: String) = desk.indexOfFirst { it.id == id || it.todoId == id }

        fun put(
            item: TodoDeskItem,
            position: TodoPosition?,
        ) {
            val index =
                when (position) {
                    TodoPosition.First -> 0
                    is TodoPosition.Before -> at(position.anchor).takeIf { it >= 0 }
                    is TodoPosition.After -> at(position.anchor).takeIf { it >= 0 }?.plus(1)
                    else -> null
                } ?: desk.size
            desk = desk.take(index) + item + desk.drop(index)
        }
        drawn.flatMap { it.ops }.forEach { op ->
            when (op.text("op")) {
                "todo.create" ->
                    op.text("id")?.takeIf { op.flag("desk") && at(it) < 0 }?.let {
                        put(TodoDeskItem(it, todoId = it), TodoPosition.Last)
                    }
                "desk.add" ->
                    op.text("todo")?.takeIf { at(it) < 0 }?.let {
                        put(TodoDeskItem(it, todoId = it), op.position())
                    }
                "desk.divider" ->
                    op.text("id")?.takeIf { at(it) < 0 }?.let {
                        put(TodoDeskItem(it, "divider", title = op.text("title")), op.position())
                    }
                "desk.remove" ->
                    op.text("item")?.let { gone ->
                        desk =
                            desk.filterNot { it.id == gone || it.todoId == gone }
                    }
                "desk.move" -> {
                    val moved = desk.getOrNull(at(op.text("item").orEmpty()))
                    if (moved != null) {
                        desk = desk - moved
                        put(moved, op.position())
                    }
                }
            }
        }
        return desk
    }
}

/** Puts the todo on the desk, above its first section; returns the change, which a notice offers to undo. */
fun TodosStore.putOnDesk(
    todo: Todo,
): String = submit(listOf(TodoOps.deskAdd(todo.id, TodoPosition.First)), "On the desk")

fun TodosStore.takeOffDesk(todo: Todo): String = submit(listOf(TodoOps.deskRemove(todo.id)), "Off the desk")

/** Puts the place [key] behind [after], or on top when that is null. */
fun TodosStore.moveOnDesk(
    key: String,
    after: String?,
): String =
    submit(
        listOf(TodoOps.deskMove(key, after?.let(TodoPosition::After) ?: TodoPosition.First)),
        "Moved on the desk",
    )

/** A new heading behind everything that is on the desk. */
fun TodosStore.addDeskSection(title: String): String =
    submit(listOf(TodoOps.deskSection(newId(), title.trim(), TodoPosition.Last)), "New section on the desk")

/** Takes a heading away; its todos stay. */
fun TodosStore.removeDeskSection(key: String): String =
    submit(listOf(TodoOps.deskRemove(key)), "Removed a section of the desk")

/** Takes what is done off the desk; null when nothing is. */
fun TodosStore.clearDoneFromDesk(): String? {
    val done = DeskRows.of(state.value).filterIsInstance<DeskRow.Item>().filter { it.row.done }
    if (done.isEmpty()) return null
    return submit(done.map { TodoOps.deskRemove(it.key) }, "Cleared the desk of what is done")
}
