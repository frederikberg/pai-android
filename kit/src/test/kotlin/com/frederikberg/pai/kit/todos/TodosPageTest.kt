@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.TodoHorizon
import com.frederikberg.pai.contract.TodoPrefs
import com.frederikberg.pai.contract.TodoViewDefaults
import com.frederikberg.pai.contract.TodoWhen
import com.frederikberg.pai.kit.cache.InMemoryDiskStore
import com.frederikberg.pai.kit.composer.fixtureApi
import com.frederikberg.pai.kit.fixtures.FixtureWorld
import com.frederikberg.pai.kit.fixtures.Fixtures
import com.frederikberg.pai.kit.fixtures.TodosFixtures
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** The page, the desk and adding, against the sample server, which remembers what it is told. */
class TodosPageTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val server = ApiTodosRemote(fixtureApi(Fixtures.interceptor(FixtureWorld())))

    /** Set, the next answer of a view is held back until it completes. */
    private var late: CompletableDeferred<Unit>? = null
    private val remote =
        object : TodosRemote by server {
            override suspend fun runView(
                id: String,
                cursor: String?,
            ) = server.runView(id, cursor).also { late?.also { late = null }?.await() }
        }
    private val store =
        TodosStore(
            remote,
            scope,
            InMemoryDiskStore(),
            InMemoryDiskStore(),
            MutableStateFlow(false),
        )
    private val today = "v/${TodosFixtures.VIEW_TODAY}"

    @After
    fun stop() = scope.cancel()

    private suspend fun open(key: String = today) {
        store.loadMe()
        store.load(key)
        store.loadDesk()
        store.watch(key, null)
    }

    private suspend fun settled() =
        withTimeout(10_000) { store.state.first { it.queued == 0 && it.drawn.isEmpty() && it.pages.isNotEmpty() } }

    private fun rows(key: String = today) =
        store.state.value.let { s -> TodoRows.sections(s.pages.getValue(key), s, key).flatMap { it.rows } }

    private fun desk() =
        DeskRows.of(store.state.value).map {
            when (it) {
                is DeskRow.Section -> "# ${it.title}"
                is DeskRow.Item -> it.row.title
            }
        }

    private suspend fun read(line: String) =
        NewTodo(
            line,
            store.preview(line, null),
            AddPlace.of(today, store.state.value.me),
        )

    @Test
    fun `an add shows at once on a page that will hold it, and only there`() =
        runBlocking {
            open()
            store.add(read("Brot holen"))
            assertTrue(rows().any { it.title == "Brot holen" && it.pending })
            store.add(read("Milch holen morgen"))
            assertFalse("tomorrow's todo is not today's", rows().any { it.title == "Milch holen" })
            settled()
            val made = rows().single { it.title == "Brot holen" }
            assertEquals(store.today(), made.todo.whenDay?.date)
            assertFalse(made.pending)
        }

    @Test
    fun `what is typed beats the page, what is chosen beats both, and a chip taken off leaves its word`() =
        runBlocking {
            open()
            val typed = read("Karte schreiben morgen #familie")
            val day = store.today()
            val tomorrow = LocalDate.parse(day).plusDays(1).toString()
            assertEquals(tomorrow, typed.preview(day, null).whenDay?.date)
            assertEquals("Karte schreiben", typed.title)

            val picked = typed.copy(picks = AddPicks(day = TodoWhen("2027-01-05"), tags = listOf("post")))
            assertEquals("2027-01-05", picked.preview(day, null).whenDay?.date)
            assertEquals(listOf("familie", "post"), picked.preview(day, null).tags)

            val without = typed.without(AddField.Day)
            assertNull("nor does the page's day come back", without.preview(day, null).whenDay)
            assertEquals("Karte schreiben morgen", without.title)
            val untagged = typed.without(AddField.Tag, "familie")
            assertEquals("Karte schreiben #familie", untagged.title)
            assertEquals(emptyList<String>(), untagged.preview(day, null).tags)
        }

    @Test
    fun `the desk follows its changes at once and as the server keeps them`() =
        runBlocking {
            open()
            val before = desk()
            val items = DeskRows.of(store.state.value)
            store.moveOnDesk(items.last().key, null)
            assertEquals(listOf(before.last()) + before.dropLast(1), desk())
            store.addDeskSection("Abend")
            val row = rows().first { !it.todo.onDesk }
            store.setOnDesk(row.todo, true)
            val drawn = listOf(row.title, before.last()) + before.dropLast(1) + "# Abend"
            assertEquals(drawn, desk())
            settled()
            assertEquals(drawn, desk())
            assertTrue(rows().single { it.todo.id == row.todo.id }.todo.onDesk)
        }

    @Test
    fun `several todos change as one and come back as one`() =
        runBlocking {
            val list = "l/${TodosFixtures.PERSONAL}"
            open(list)
            val three = rows(list).take(3).map { it.todo }
            val done = store.bulk(TodoBulk.Move(TodosFixtures.HOUSEHOLD), three)
            assertEquals(3, done.count)
            assertTrue(
                "gone from the list they were moved out of",
                rows(list).none { r ->
                    three.any {
                        it.id ==
                            r.todo.id
                    }
                },
            )
            settled()
            store.undo(done.changeId!!)
            assertEquals(
                three.map { it.id }.toSet(),
                rows(list)
                    .map { it.todo.id }
                    .filter { id ->
                        three.any {
                            it.id ==
                                id
                        }
                    }.toSet(),
            )
        }

    @Test
    fun `an answer from before a todo was taken back does not bring it back`() =
        runBlocking {
            open()
            val added = store.add(read("Brot holen"))!!
            settled()
            val gate = CompletableDeferred<Unit>().also { late = it }
            val reading = launch(start = CoroutineStart.UNDISPATCHED) { store.load(today) }
            withTimeout(10_000) { while (late != null) delay(5) }
            store.pressTick(rows().first().todo)
            store.undo(added.changeId)
            gate.complete(Unit)
            reading.join()
            assertTrue(rows().none { it.title == "Brot holen" })
        }

    @Test
    fun `an added todo taken back is gone even while ticked rows hold the page still`() =
        runBlocking {
            open()
            val added = store.add(read("Brot holen"))!!
            settled()
            store.pressTick(rows().first().todo)
            store.undo(added.changeId)
            assertTrue(rows().none { it.title == "Brot holen" })
        }

    @Test
    fun `the day begins at the person's hour and a day is late, today, soon or later`() {
        val prefs = TodoPrefs("Europe/Berlin", "03:30")
        assertEquals(LocalDate.of(2026, 12, 11), TodoDates.today(prefs, Instant.parse("2026-12-12T01:00:00Z")))
        assertEquals(LocalDate.of(2026, 12, 12), TodoDates.today(prefs, Instant.parse("2026-12-12T02:31:00Z")))
        val day = LocalDate.of(2026, 12, 12)
        val noon = LocalTime.NOON
        assertEquals(DayTone.Late, TodoDates.tone(day.minusDays(1), day))
        assertEquals(DayTone.Late, TodoDates.tone(day, day, LocalTime.of(11, 0), noon))
        assertEquals(DayTone.Today, TodoDates.tone(day, day, LocalTime.of(13, 0), noon))
        assertEquals(DayTone.Soon, TodoDates.tone(day.plusDays(7), day))
        assertEquals(DayTone.Later, TodoDates.tone(day.plusDays(8), day))
    }

    @Test
    fun `a name nobody coloured gets the colour it has on the web`() {
        // From the web app's own vectors.
        WEB_COLOURS.forEach { (name, color) -> assertEquals(name, color, TodoColor.derived(name).key) }
    }

    @Test
    fun `a place's horizon stands unless the line names another`() {
        val place = AddPlace(TodoViewDefaults(horizon = TodoHorizon.Week))
        val todo = NewTodo("Fenster putzen", place = place)
        assertEquals(TodoHorizon.Week, todo.preview("2026-12-12", null).horizon)
        assertEquals(TodoHorizon.Whenever, todo.without(AddField.Horizon).preview("2026-12-12", null).horizon)
    }

    private companion object {
        val WEB_COLOURS = mapOf("home" to "fuchsia", "work" to "indigo", "errand" to "emerald", "sport" to "amber")
    }
}
