package com.frederikberg.pai.todos

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.todos.TickPress
import com.frederikberg.pai.kit.todos.TodosStore
import kotlinx.coroutines.launch

/** What every page and sheet of Todos does the same way: ticking, and saying a change with its Undo. */
class TodoActions internal constructor(
    private val graph: AppGraph,
    private val store: TodosStore,
    private val haptics: HapticFeedback,
    private val done: (title: String) -> String,
    private val undo: String,
) {
    /** A press on a todo's ring, wherever the ring is. */
    fun tick(todo: Todo): TickPress {
        val press = store.pressTick(todo)
        if (press is TickPress.Done) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            said(done(todo.title), press.changeId)
        }
        return press
    }

    /** Says what happened and offers to take the change back. The Undo outlives the screen it was offered on. */
    fun said(
        words: String,
        changeId: String,
    ) = graph.notices.show(words, undo) { undo(changeId) }

    fun undo(changeId: String) {
        graph.appScope.launch { store.undo(changeId) }
    }
}

@Composable
fun rememberTodoActions(
    graph: AppGraph,
    connection: Connection,
): TodoActions {
    val haptics = LocalHapticFeedback.current
    val resources = LocalResources.current
    return remember(graph, connection, haptics, resources) {
        TodoActions(
            graph,
            graph.todosStore(connection),
            haptics,
            { resources.getString(R.string.todos_done_named, it) },
            resources.getString(R.string.todos_undo),
        )
    }
}
