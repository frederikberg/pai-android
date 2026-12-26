package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoWhen
import kotlinx.serialization.json.JsonObject

/** One thing done to every selected todo. */
sealed interface TodoBulk {
    /** Ticks the open ones; reopens all when none is open. */
    data object Done : TodoBulk

    /** A day for all, each keeping its own time unless the day brings one; null takes the day away. */
    data class Day(
        val day: TodoWhen?,
    ) : TodoBulk

    data object Someday : TodoBulk

    data class Tags(
        val add: Set<String>,
        val remove: Set<String> = emptySet(),
    ) : TodoBulk

    data class Move(
        val list: String,
    ) : TodoBulk

    /** Puts the missing ones on the desk; takes all off when all are on it. */
    data object Desk : TodoBulk

    data object Delete : TodoBulk
}

/** What [TodosStore.bulk] did: how many todos it changed, how many it left out because their list takes no change. */
data class BulkDone(
    /** The one change for all of them; null when there was nothing to do. */
    val changeId: String?,
    val count: Int,
    val leftOut: Int,
    /** The other way round: reopened, taken off the desk. */
    val back: Boolean = false,
)

/** Does [action] to [todos] as one change, so one Undo takes all of it back. The rules are the web app's. */
fun TodosStore.bulk(
    action: TodoBulk,
    todos: List<Todo>,
): BulkDone {
    val lists =
        state.value.me
            ?.lists
            .orEmpty()
            .associateBy { it.id }
    // The desk is the person's own; everything else needs a list that takes changes from them.
    val may = if (action == TodoBulk.Desk) todos else todos.filter { lists[it.listId]?.canChange == true }
    val open = may.filter { it.status.isOpen }
    val tops = topOnes(may)
    var back = false
    val ops: List<JsonObject> =
        when (action) {
            TodoBulk.Done ->
                if (open.isEmpty()) {
                    back = true
                    may.map { TodoOps.reopen(it.id) }
                } else {
                    open.map { TodoOps.complete(it.id) }
                }
            is TodoBulk.Day ->
                may.map { todo ->
                    val day = action.day
                    val own = todo.whenDay
                    TodoOps.day(
                        todo.id,
                        if (day != null &&
                            day.time == null
                        ) {
                            day.copy(time = own?.time, minutes = own?.minutes)
                        } else {
                            day
                        },
                    )
                }
            TodoBulk.Someday -> may.map { TodoOps.someday(it.id) }
            is TodoBulk.Tags ->
                if (action.add.isEmpty() && action.remove.isEmpty()) {
                    emptyList()
                } else {
                    may.map { TodoOps.tags(it.id, action.add, action.remove) }
                }
            is TodoBulk.Move -> tops.filter { it.listId != action.list }.map { TodoOps.moveToList(it.id, action.list) }
            TodoBulk.Desk -> {
                val missing = may.filterNot { it.onDesk }
                back = missing.isEmpty()
                // Each goes to the top, so reversed they keep the order they were in.
                if (back) {
                    may.map { TodoOps.deskRemove(it.id) }
                } else {
                    missing.reversed().map { TodoOps.deskAdd(it.id, TodoPosition.First) }
                }
            }
            TodoBulk.Delete -> tops.map { TodoOps.delete(it.id) }
        }
    val change = if (ops.isEmpty()) null else submit(ops, "Changed ${ops.size} todos")
    return BulkDone(change, ops.size, todos.size - may.size, back)
}

/** The ones not under another of them: moving or deleting a parent takes its subtasks along. */
private fun topOnes(todos: List<Todo>): List<Todo> {
    val ids = todos.map { it.id }.toSet()
    return todos.filter { it.parentId !in ids }
}
