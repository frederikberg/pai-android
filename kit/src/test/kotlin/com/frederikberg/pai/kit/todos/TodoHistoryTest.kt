package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.TodoActor
import com.frederikberg.pai.contract.TodoChange
import com.frederikberg.pai.contract.TodoChangesAnswer
import com.frederikberg.pai.contract.TodoRowEvent
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodoHistoryTest {
    private fun row(vararg columns: Pair<String, String?>) =
        JsonObject(columns.associate { (key, value) -> key to (value?.let(::JsonPrimitive) ?: JsonNull) })

    private fun change(
        id: String,
        seq: Long = 1,
        source: String = "ios",
        actor: TodoActor = TodoActor("user:me", "human", "Waltraud"),
        events: List<TodoRowEvent> = emptyList(),
    ) = TodoChange(id, seq, actor, source, events = events)

    private fun update(
        before: JsonObject,
        after: JsonObject,
        todo: String = "t",
    ) = TodoRowEvent("todo", todo, todo, "update", before, after)

    @Test
    fun `an update is told field by field, only for the todo asked about`() {
        val change =
            change(
                "c",
                events =
                    listOf(
                        update(
                            row("title" to "a", "when_date" to "2026-12-28", "status" to "open"),
                            row("title" to "b", "when_date" to "2026-12-30", "status" to "done"),
                        ),
                        update(row("status" to "open"), row("status" to "done"), todo = "other"),
                    ),
            )

        assertEquals(
            listOf(
                HistoryLine.Title("a", "b"),
                HistoryLine.Status(HistoryLine.Turn.Ticked),
                HistoryLine.Value(HistoryLine.Field.Day, "2026-12-28", "2026-12-30"),
            ),
            TodoHistoryLines.of(change, "t"),
        )
        assertEquals(1, TodoHistoryLines.others(change, "t"))
    }

    @Test
    fun `an encryption says nothing of the words it replaced`() {
        val change =
            change(
                "c",
                events =
                    listOf(
                        update(
                            row("title" to "Secret", "body" to "words", "sealed_title" to null),
                            row("title" to "Encrypted todo", "body" to "", "sealed_title" to "pe1.x"),
                        ),
                    ),
            )

        assertEquals(listOf(HistoryLine.Encryption(true)), TodoHistoryLines.of(change, "t"))
    }

    @Test
    fun `the calendar, an assistant and another person are told apart from you`() {
        val who = { actor: TodoActor, source: String ->
            TodoHistoryLines.who(change("c", source = source, actor = actor), "user:me")
        }

        assertEquals(HistoryWho.You, who(TodoActor("user:me", "human", "W"), "web"))
        assertEquals(HistoryWho.Person("K"), who(TodoActor("user:k", "human", "K"), "ios"))
        assertEquals(HistoryWho.Agent("Helper"), who(TodoActor("user:me", "agent", "Helper"), "mcp"))
        assertEquals(HistoryWho.Calendar("Familie"), who(TodoActor("user:me", "human", "Familie"), "connector"))
    }

    @Test
    fun `reading again keeps the older pages and taking back says why it could not`() =
        runBlocking {
            var newest = listOf(change("c3", 3), change("c2", 2))
            var refusal: ApiError? = ApiError.Detail("changed since", 409, "undo_conflict")
            val history =
                TodoHistory(
                    read = { before ->
                        if (before == null) {
                            TodoChangesAnswer(newest, 2)
                        } else {
                            TodoChangesAnswer(listOf(change("c1", 1)), null)
                        }
                    },
                    takeBack = { refusal },
                )
            history.load()
            history.loadOlder()
            newest = listOf(change("c4", 4), change("c3", 3), change("c2", 2))

            assertFalse(history.undo("c3"))
            assertEquals(UndoRefusal.Changed, history.state.value.refusals["c3"])

            refusal = null
            assertTrue(history.undo("c3"))
            assertEquals(
                listOf("c4", "c3", "c2", "c1"),
                history.state.value.changes
                    ?.map { it.id },
            )
            assertNull(history.state.value.olderBefore)
            assertNull(history.state.value.refusals["c3"])
        }

    @Test
    fun `without a connection the failure is offline and what was read stays`() =
        runBlocking {
            var offline = false
            val history =
                TodoHistory(
                    read = {
                        if (offline) throw ApiError.Transport("down")
                        TodoChangesAnswer(listOf(change("c1")))
                    },
                    takeBack = { null },
                )
            history.load()
            offline = true
            history.load()

            assertEquals(HistoryFailure.Offline, history.state.value.failure)
            assertEquals(
                listOf("c1"),
                history.state.value.changes
                    ?.map { it.id },
            )
        }
}
