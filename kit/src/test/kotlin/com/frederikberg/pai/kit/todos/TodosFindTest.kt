package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.TodoDefaultNudge
import com.frederikberg.pai.contract.TodoSearchAnswer
import com.frederikberg.pai.contract.TodoSearchOffer
import com.frederikberg.pai.contract.TodoSearchQuery
import com.frederikberg.pai.contract.TodoSearchToken
import com.frederikberg.pai.contract.TodoWhen
import com.frederikberg.pai.kit.cache.InMemoryDiskStore
import com.frederikberg.pai.kit.composer.fixtureApi
import com.frederikberg.pai.kit.fixtures.FixtureWorld
import com.frederikberg.pai.kit.fixtures.Fixtures
import com.frederikberg.pai.kit.fixtures.TodosFixtures
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek

/** Finding and arranging todos against the sample server, which remembers what it is told. */
class TodosFindTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val api = fixtureApi(Fixtures.interceptor(FixtureWorld()))
    private val store =
        TodosStore(ApiTodosRemote(api), scope, InMemoryDiskStore(), InMemoryDiskStore(), MutableStateFlow(false))
    private val browse = TodoBrowseStore(api, store, InMemoryDiskStore())

    @After
    fun stop() = scope.cancel()

    private val me get() = store.state.value.mine!!

    private suspend fun taken(changeId: String?): Settled {
        val how = store.settle(changeId!!)
        withTimeout(10_000) { store.state.first { it.queued == 0 && it.drawn.isEmpty() } }
        return how
    }

    private fun list(name: String) = me.lists.first { it.name == name }

    private fun tag(name: String) = me.tags.first { it.name == name }

    private fun ahead() =
        store.state.value.let { state ->
            val read = browse.state.value.ahead!!
            TodoDays.upcoming(read.days, read.late, state, TodoDates.today(me.prefs), DayOfWeek.MONDAY)
        }

    private fun titles(span: DaySpan) =
        ahead()
            .firstOrNull { it.span == span }
            ?.rows
            .orEmpty()
            .filterNot { it.ghost }
            .map { it.row.title }

    @Test
    fun `a todo late in any way stands once, first, and a new day moves it before the server says so`() =
        runBlocking {
            store.loadMe()
            browse.loadAhead()
            val today = TodoDates.today(me.prefs)
            assertEquals(DaySpan.Late, ahead().first().span)
            assertTrue("Rezept in der Apotheke abholen" in titles(DaySpan.Late))
            assertTrue("Dankeskarte an Frau Quellmalz schreiben" !in titles(DaySpan.Late))

            val todo =
                browse.state.value.ahead!!
                    .late
                    .first { it.title.startsWith("Rezept") }
            store.submit(listOf(TodoOps.day(todo.id, TodoWhen(today.plusDays(3).toString()))), "Planned")

            assertFalse("Rezept in der Apotheke abholen" in titles(DaySpan.Late))
            assertTrue("Rezept in der Apotheke abholen" in titles(DaySpan.Day(today.plusDays(3))))
        }

    @Test
    fun `far days are weeks and months, and what has no day comes last`() =
        runBlocking {
            store.loadMe()
            browse.loadAhead()
            val spans = ahead().map { it.span }
            assertEquals(DaySpan.Someday, spans.last())
            assertTrue(spans.any { it is DaySpan.Week })
            // The car stands under its day and again under its deadline two weeks later.
            assertEquals(2, ahead().flatMap { it.rows }.count { it.row.title.startsWith("Hauptuntersuchung") })
        }

    @Test
    fun `a new list is there at once, and archiving one is taken back with the people on it`() =
        runBlocking {
            store.loadMe()
            val id = store.createList("  Buchclub ")
            assertEquals("Buchclub", me.lists.single { it.id == id }.name)
            taken(store.renameList(list("Buchclub"), "Lesekreis"))
            assertEquals("Lesekreis", me.lists.single { it.id == id }.name)

            val shopping = list("Einkaufsliste")
            val change = store.archiveList(shopping)
            assertTrue(TodoPlaces.of(me).lists.none { it.name == "Einkaufsliste" })
            taken(change)
            store.undo(change)
            assertEquals(2, list("Einkaufsliste").members.size)
            assertFalse(list("Einkaufsliste").archived)
        }

    @Test
    fun `sharing says why it failed, and only a list with another owner can be left`() =
        runBlocking {
            store.loadMe()
            val garden = store.createList("Garten").let { id -> me.lists.first { it.id == id } }
            val refused = taken(store.share(garden, "editor", email = "nobody@example.com"))
            assertTrue(refused is Settled.Refused)
            taken(store.share(garden, "editor", email = "korbinian@example.com"))
            val shared = me.lists.first { it.id == garden.id }
            assertEquals(listOf("owner", "editor"), shared.members.map { it.role })

            val self = shared.members.first { it.principal == me.principal }
            assertTrue(ListRules.isLastOwner(shared, self))
            taken(store.setRole(shared, shared.members.last(), "owner"))
            val both = me.lists.first { it.id == garden.id }
            assertFalse(ListRules.isLastOwner(both, self))
            taken(store.removeMember(both, self))
            assertTrue(me.lists.none { it.id == garden.id })
        }

    @Test
    fun `merging a tag gives its todos the other one, and undo gives both back`() =
        runBlocking {
            store.loadMe()
            val calls = tag("Anrufe").openCount
            val into = tag("Geburtstage")
            val change = store.mergeTag(tag("Anrufe"), into)
            assertTrue(me.tags.none { it.name == "Anrufe" })
            taken(change)
            // One todo carried both.
            assertEquals(calls, tag("Geburtstage").openCount)
            store.undo(change)
            assertEquals(calls, tag("Anrufe").openCount)

            val clash = taken(store.renameTag(tag("Anrufe"), "Putzen und mehr"))
            assertTrue(clash is Settled.Taken)
            assertNotNull(tag("Putzen-und-mehr"))
        }

    @Test
    fun `a view keeps what its form does not hold and can become the one Todos opens on`() =
        runBlocking {
            store.loadMe()
            val view = me.views.first { it.name == "Anrufe" }
            taken(store.saveView(view.id, view.form().copy(name = "Telefon", color = "teal", icon = "phone"), view))
            val saved = me.views.first { it.id == view.id }
            assertEquals(TodoIdentity("phone", TodoColor.Teal), TodoLook.of(saved, TagColors(me.tags)))
            assertEquals("tag:Anrufe", saved.query)

            store.openOn(saved)
            assertEquals(
                "Telefon",
                TodoPlaces
                    .of(me)
                    .favourites
                    .first()
                    .name,
            )
        }

    @Test
    fun `a view's query is taken apart only when nothing of it is lost`() =
        runBlocking {
            store.loadMe()
            val lists = me.lists
            val home = ViewFilter(TodosFixtures.HOUSEHOLD, listOf("Putzen", "im Bad"), ViewFilter.Days.Week)
            assertEquals(home, ViewFilter.of(home.query, lists))
            assertEquals(ViewFilter(), ViewFilter.of("", lists))
            assertEquals(TodosFixtures.HOUSEHOLD, ViewFilter.of("list:haushalt", lists)?.list)
            listOf("tag:a OR tag:b", "-tag:a", "Rezept", "is:today is:today", "list:nirgends", "tag:none").forEach {
                assertNull(it, ViewFilter.of(it, lists))
            }
        }

    @Test
    fun `go to finds by the start of a word before the middle, without accents`() =
        runBlocking {
            store.loadMe()
            val found = TodoPlaces.of(me).find("sudtirol").map { it.name }
            assertEquals(listOf("Südtirol-Reise"), found)
            assertEquals(
                "Garten & Balkon",
                TodoPlaces
                    .of(me)
                    .find("balk")
                    .first { it.kind == TodoPlace.Kind.List }
                    .name,
            )
            assertEquals(
                "Balkon",
                TodoPlaces
                    .of(me)
                    .find("balk")
                    .first()
                    .name,
            )
        }

    @Test
    fun `reminders by default are replaced as a whole, three at most`() =
        runBlocking {
            store.loadMe()
            val start = me.prefs!!.defaultNudges
            val more =
                listOf(5, 10, 60).fold(start) { now, m -> NudgeKind.Timed.with(now, 99, TodoDefaultNudge(minutes = m)) }
            assertEquals(3, more.timed.size)
            taken(store.setDefaultNudges(NudgeKind.Timed.with(more, 0, null)))
            assertEquals(
                listOf(5, 10),
                me.prefs!!
                    .defaultNudges.timed
                    .map { it.minutes },
            )
            assertEquals(start.deadline, me.prefs!!.defaultNudges.deadline)
        }

    @Test
    fun `a todo takes the reminders of the settings for the time and the deadline it has`() =
        runBlocking {
            store.loadMe()
            // A day without a time and a deadline: nothing is set for the first, one reminder for the second.
            val ref = "24"
            store.loadDetail(ref)
            val todo =
                store.state.value.details
                    .getValue(ref)
                    .todo
            val usual = TodoReminders.usual(todo, me.prefs!!.defaultNudges)
            assertEquals(listOf<Reminder>(Reminder.DaysBefore(2, "17:00", owed = true)), usual)
            taken(store.useDefaultReminders(todo))
            store.loadDetail(ref)
            val read =
                store.state.value.details
                    .getValue(ref)
            assertEquals(usual, read.nudges.filter { it.origin == "default" }.map(TodoReminders::meaning))
        }

    @Test
    fun `a search is kept as the server read it, never one for an earlier text or a bare number`() {
        val words = TodoSearchAnswer(TodoSearchQuery("rezept ", "rezept"))
        assertEquals(KeptSearch("rezept", "rezept"), TodoSearching.keep(words, "rezept "))
        assertNull(TodoSearching.keep(words, "rezepte"))
        assertNull(
            TodoSearching.keep(
                TodoSearchAnswer(TodoSearchQuery("12", "12", tokens = listOf(TodoSearchToken("ref")))),
                "12",
            ),
        )
        val offered = words.copy(offers = listOf(TodoSearchOffer("save_view", "tag:rezept"), TodoSearchOffer("create")))
        assertEquals("tag:rezept", TodoSearching.keep(offered, "rezept ")?.query)
        assertEquals("rezept ", TodoSearching.add(offered, "rezept "))
        assertNull(TodoSearching.add(offered, "re"))
    }

    @Test
    fun `search and the logbook read`() =
        runBlocking {
            store.loadMe()
            assertEquals(1, browse.search("Zahnarzt")!!.todos.size)
            assertTrue(browse.search("")!!.recents!!.isNotEmpty())
            browse.loadLogbook()
            val days = TodoDays.logbook(browse.state.value.logbook!!, store.state.value)
            assertTrue(days.flatMap { it.rows }.any { it.entry?.byYou == false })
            assertTrue(browse.read("farbe:rot") is QueryReading.Bad)
            assertEquals(QueryReading.Good, browse.read("tag:Putzen"))
        }
}
