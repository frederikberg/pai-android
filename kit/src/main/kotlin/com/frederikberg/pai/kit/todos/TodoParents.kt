package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.Todo

/** Which todos one todo can be moved under. */
object TodoParents {
    /** The query for open todos holding [words]; without any, those of the list [list]. */
    fun query(
        words: String,
        list: String,
    ): String {
        // Signs of the query language are only punctuation in a person's words.
        val plain = words.replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
        return if (plain.isEmpty()) "is:open is:root list:$list" else "is:open $plain"
    }

    /** An open todo in a list the person may change, other than [moving], its parent now and what is inside it. */
    fun mayHold(
        candidate: Todo,
        moving: Todo,
        state: TodosState,
    ): Boolean {
        val list =
            state.me
                ?.lists
                ?.firstOrNull { it.id == candidate.listId }
        return candidate.status.isOpen &&
            candidate.id != moving.id &&
            candidate.id != moving.parentId &&
            candidate.parentId != moving.id &&
            list?.canChange == true
    }
}
