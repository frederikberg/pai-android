package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoChangeRequest
import com.frederikberg.pai.contract.TodoDeadline
import com.frederikberg.pai.contract.TodoRepeat
import com.frederikberg.pai.contract.TodoWhen
import com.frederikberg.pai.kit.cache.InMemoryDiskStore
import com.frederikberg.pai.kit.composer.fixtureApi
import com.frederikberg.pai.kit.fixtures.FixtureWorld
import com.frederikberg.pai.kit.fixtures.Fixtures
import com.frederikberg.pai.kit.fixtures.TodosFixtures
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonElement
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

/** The page of one todo against the sample server: what is drawn at once is what the server then says. */
class TodoEditsTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val api = fixtureApi(Fixtures.interceptor(FixtureWorld()))
    private val files = InMemoryDiskStore()

    /** The sample server, reached only while [online]. */
    private inner class Line(
        private val real: TodosRemote = ApiTodosRemote(api),
    ) : TodosRemote by real {
        @Volatile var online = true

        override suspend fun apply(change: TodoChangeRequest) =
            if (online) real.apply(change) else throw ApiError.Transport("offline")
    }

    private val line = Line()
    private val store = TodosStore(line, scope, files, InMemoryDiskStore(), MutableStateFlow(false))

    /** The appeal: a day, a deadline, a description, two files. */
    private val ref = "24"

    @After
    fun stop() = scope.cancel()

    private suspend fun open(ref: String = this.ref): Todo {
        store.loadMe()
        store.load("v/${TodosFixtures.VIEW_TODAY}")
        store.watch("v/${TodosFixtures.VIEW_TODAY}", ref)
        store.loadDetail(ref)
        return store.state.value.details
            .getValue(ref)
            .todo
    }

    private fun drawn(ref: String = this.ref) =
        store.state.value.let { it.latest(it.details.getValue(ref).todo) }

    private suspend fun settled(ref: String = this.ref): Todo {
        withTimeout(10_000) { store.state.first { it.queued == 0 && it.drawn.isEmpty() } }
        store.loadDetail(ref)
        return store.state.value.details
            .getValue(ref)
            .todo
    }

    private fun reminders(ref: String = this.ref) =
        store.state.value.let { s -> s.details.getValue(ref).let { TodoReminders.of(it.todo, it.nudges, s) } }

    @Test
    fun `each field is drawn as the server then has it`() =
        runBlocking {
            val todo = open()
            store.setDay(todo, TodoWhen("2027-03-01", "15:00", 45))
            store.setDeadline(todo, TodoDeadline("2027-03-05", 2))
            store.setTags(todo, setOf("Post"), setOf("Behördenkram"))
            store.setRepeat(todo, TodoRepeats.onWeekdays(TodoRepeat(2, "week"), listOf(DayOfWeek.MONDAY)))
            val shown = drawn()
            val held = settled()
            assertEquals(TodoWhen("2027-03-01", "15:00", 45), held.whenDay)
            assertEquals(held.whenDay, shown.whenDay)
            assertEquals(TodoDeadline("2027-03-05", 2), held.deadline)
            assertEquals(held.deadline, shown.deadline)
            assertEquals(listOf("Post"), held.tags)
            assertEquals(held.tags, shown.tags)
            assertEquals(listOf(DayOfWeek.MONDAY), TodoRepeats.weekdays(repeatOf(held)!!))
            assertEquals(repeatOf(held), repeatOf(shown))
        }

    @Test
    fun `without its day a todo loses its repeat and what counts from the day, and an undo brings all back`() =
        runBlocking {
            val dentist = open("22")
            store.addReminder(dentist, Reminder.At("2027-01-01", "08:00"))
            settled("22")
            store.setRepeat(dentist, TodoRepeat(1, "month"))
            settled("22")
            assertEquals(2, reminders("22").size)

            val change = store.setDay(dentist, null)
            assertEquals("only the one at a moment stays", listOf("at"), reminders("22").map { it.kind })
            assertNull(drawn("22").repeat)
            assertNull(settled("22").repeat)
            store.undo(change)
            val back = settled("22")
            assertEquals("14:30", back.whenDay?.time)
            assertEquals(1, repeatOf(back)?.every)
            assertEquals(2, reminders("22").size)
        }

    @Test
    fun `a repeat gives a todo without a day its first one`() =
        runBlocking {
            val todo = open("43")
            val rule = TodoRepeats.onWeekdays(TodoRepeat(1, "week"), listOf(DayOfWeek.FRIDAY))
            store.setRepeat(todo, rule)
            val day = LocalDate.parse(settled("43").whenDay!!.date)
            assertEquals(DayOfWeek.FRIDAY, day.dayOfWeek)
            assertTrue(day >= LocalDate.parse(store.today()))
        }

    @Test
    fun `a reminder rings where its words say, and none is offered that would ring in the past`() {
        val todo = Todo("t", title = "x", listId = "l", whenDay = TodoWhen("2026-12-12", "14:30"))
        assertEquals(
            LocalDateTime.parse("2026-12-12T13:30"),
            TodoReminders.moment(Reminder.Before(60), todo),
        )
        assertEquals(
            LocalDateTime.parse("2026-12-11T18:00"),
            TodoReminders.moment(Reminder.DaysBefore(1, "18:00"), todo),
        )
        assertNull(TodoReminders.moment(Reminder.DaysBefore(1, "18:00", owed = true), todo))
        assertEquals(
            listOf(Reminder.Before(0), Reminder.Before(15)),
            TodoReminders.offered(todo, LocalDateTime.parse("2026-12-12T13:45")),
        )
    }

    @Test
    fun `a description written offline is one save and stays readable after every other change`() =
        runBlocking {
            val todo = open()
            line.online = false
            assertEquals(BodySave.Taken, store.saveBody(todo, "Erste Fassung"))
            withTimeout(10_000) { while (store.saveBody(todo, "Zweite Fassung") == BodySave.Later) Thread.sleep(5) }
            assertEquals("Zweite Fassung", TodoRows.bodyOf(todo, store.state.value))
            assertEquals(1, store.state.value.queued)
            line.online = true
            store.drain()
            assertEquals("Zweite Fassung", settled().body)
            store.setHorizon(todo, com.frederikberg.pai.contract.TodoHorizon.Soon)
            withTimeout(10_000) { store.state.first { it.queued == 0 } }
            assertEquals("Zweite Fassung", drawn().body)
        }

    @Test
    fun `a description changed elsewhere is not overwritten, and mine waits across a restart until I decide`() =
        runBlocking {
            val todo = open()
            api.let { ApiTodosRemote(it) }.apply(
                TodoChangeRequest(
                    "elsewhere",
                    listOf(
                        TodoOps.on(
                            "todo.body",
                            todo.id,
                            "set" to kotlinx.serialization.json.JsonPrimitive("Von dort"),
                        ),
                    ),
                ),
            )
            store.saveBody(todo, "Von mir")
            withTimeout(10_000) { store.state.first { it.unsaved.isNotEmpty() } }
            assertTrue(
                store.state.value.unsaved
                    .getValue(todo.id)
                    .conflict,
            )
            assertEquals("Von dort", settled().body)

            withTimeout(10_000) {
                while (files.read("todos-unsaved", JsonElement.serializer()) == null) delay(5)
            }
            val again = TodosStore(line, scope, files, InMemoryDiskStore(), MutableStateFlow(false))
            withTimeout(10_000) { again.state.first { it.unsavedBodyOf(todo.id) == "Von mir" } }

            store.keepMyBody(settled())
            assertEquals("Von mir", settled().body)
            assertTrue(
                store.state.value.unsaved
                    .isEmpty(),
            )
        }

    @Test
    fun `a duplicate has the open subtasks and leaves the first one alone`() =
        runBlocking {
            val cake = open("27")
            val children =
                store.state.value.details
                    .getValue("27")
                    .children
                    .orEmpty()
            assertEquals(4, children.size)
            store.duplicate(cake, children)
            settled("27")
            store.load("l/${cake.listId}")
            val both =
                store.state.value.pages
                    .getValue("l/${cake.listId}")
                    .todos
                    .filter { it.title == cake.title }
            assertEquals(2, both.size)
            assertEquals(4, both.first { it.id != cake.id }.childrenOpen)
        }

    @Test
    fun `files and links go at once and come back with an undo`() =
        runBlocking {
            val todo = open()
            val file = todo.attachments.first()
            val change = store.removeFile(file)
            assertEquals(
                1,
                store.state.value
                    .filesOf(todo)
                    .size,
            )
            assertEquals(1, settled().attachments.size)
            store.undo(change)
            assertEquals(2, settled().attachments.size)
            store.linkSession(todo, "s-1", "Grundsteuer")
            assertEquals(
                "Grundsteuer",
                store.state.value
                    .linksOf(todo)
                    .single()
                    .label,
            )
            store.removeLink(settled().links.single())
            assertEquals(emptyList<Any>(), settled().links)
        }

    @Test
    fun theMomentOfferedForAReminderIsAlwaysAhead() {
        fun offered(
            planned: String?,
            now: String,
        ) = TodoReminders.proposed(planned?.let { TodoWhen(it) }, LocalDateTime.parse(now)).toString()
        assertEquals("the todo's own day", "2026-12-13T09:00", offered("2026-12-13", "2026-12-12T13:45"))
        assertEquals("later today", "2026-12-12T14:00", offered("2026-12-12", "2026-12-12T13:45"))
        assertEquals("early in the day", "2026-12-12T09:00", offered(null, "2026-12-12T07:10"))
        assertEquals("a late todo", "2026-12-12T14:00", offered("2026-12-01", "2026-12-12T13:45"))
        assertEquals("before midnight", "2026-12-13T09:00", offered(null, "2026-12-12T23:20"))
        val timed = TodoWhen("2026-12-13", "14:30")
        assertEquals(
            "the todo's own time",
            "2026-12-13T14:30",
            TodoReminders.proposed(timed, LocalDateTime.parse("2026-12-12T13:45")).toString(),
        )
    }
}
