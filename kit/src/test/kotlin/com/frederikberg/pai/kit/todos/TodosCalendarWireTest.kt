package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.CalendarAccount
import com.frederikberg.pai.contract.CalendarAccountCreate
import com.frederikberg.pai.contract.CalendarActivityAnswer
import com.frederikberg.pai.contract.CalendarActivityLine
import com.frederikberg.pai.contract.CalendarInfo
import com.frederikberg.pai.contract.CalendarLeftAloneItem
import com.frederikberg.pai.contract.CalendarLink
import com.frederikberg.pai.contract.CalendarLinkCreate
import com.frederikberg.pai.contract.CalendarLinkOptionsRequest
import com.frederikberg.pai.contract.CalendarLinkState
import com.frederikberg.pai.contract.CalendarOverview
import com.frederikberg.pai.contract.CalendarPreview
import com.frederikberg.pai.contract.CalendarStartRequest
import com.frederikberg.pai.contract.CalendarSyncAnswer
import com.frederikberg.pai.contract.CalendarUndoAnswer
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoQueryAnswer
import com.frederikberg.pai.contract.TodosMe
import com.frederikberg.pai.kit.api.RecordingApi
import com.frederikberg.pai.kit.api.previewCalendarLink
import com.frederikberg.pai.kit.fixtures.TodosFixtures
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TodosCalendarWireTest {
    private val today = LocalDate.of(2026, 12, 12)

    private fun route(key: String) = TodosFixtures.routes[key] ?: TodosFixtures.patterns.getValue(key)

    @Test
    fun theCalendarFixturesDecodeIntoTheModels() {
        val overview = ContractJson.decodeFromString(CalendarOverview.serializer(), route("GET /api/todos/calendar"))
        val link = overview.links.single()
        assertEquals(CalendarLinkState.Active, link.state)
        assertTrue(link.state.isKnown)
        assertEquals(40, link.counts.synced)
        assertEquals(listOf("repeat", "existing_at_start"), link.leftAlone.map { it.reason })
        assertEquals(
            2,
            link.leftAlone
                .first()
                .items.size,
        )
        assertEquals("Europe/Berlin", overview.timezone)
        assertNull(link.stalledSince)
        // A server that does not send todo_events still parses.
        assertEquals(
            0,
            ContractJson
                .decodeFromString(
                    CalendarInfo.serializer(),
                    """{"url":"u","name":"n"}""",
                ).todoEvents,
        )
        val stalled =
            ContractJson.decodeFromString(
                CalendarLink.serializer(),
                """{"id":"k1","account_id":"a1","state":"active","stalled_since":"2026-12-22T01:00:00+00:00"}""",
            )
        assertEquals("2026-12-22T01:00:00+00:00", stalled.stalledSince)
        assertTrue(
            overview.accounts
                .single()
                .state.isOk,
        )
        val preview =
            ContractJson.decodeFromString(
                CalendarPreview.serializer(),
                route("POST /api/todos/calendar/links/{id}/preview"),
            )
        assertEquals(40, preview.creates)
        assertNull(preview.otherConnection)
        val ran =
            ContractJson.decodeFromString(
                CalendarSyncAnswer.serializer(),
                route("POST /api/todos/calendar/links/{id}/sync"),
            )
        assertEquals("ran", ran.status)
        val lines =
            ContractJson.decodeFromString(
                CalendarActivityAnswer.serializer(),
                route("GET /api/todos/calendar/links/{id}/activity"),
            )
        assertEquals(6L, lines.lines.single().seqBefore)
        ContractJson.decodeFromString(
            CalendarUndoAnswer.serializer(),
            route("POST /api/todos/calendar/links/{id}/undo"),
        )
        ContractJson.decodeFromString(CalendarAccount.serializer(), route("POST /api/todos/calendar/accounts"))
    }

    @Test
    fun aLinkInAnUnknownStateKeepsItsWordsAndIsNotKnown() {
        val link =
            ContractJson.decodeFromString(
                com.frederikberg.pai.contract.CalendarLink
                    .serializer(),
                """{"id":"k","account_id":"a","state":"hibernating"}""",
            )
        assertFalse(link.state.isKnown)
        assertEquals("hibernating", link.state.raw)
    }

    @Test
    fun theMeAnswerCarriesTheAttentionFlagAndDefaultsToOff() {
        val me = ContractJson.decodeFromString(TodosMe.serializer(), TodosFixtures.routes.getValue("GET /api/todos/me"))
        assertFalse(me.calendarAttention)
        val flagged = ContractJson.decodeFromString(TodosMe.serializer(), """{"calendar_attention":true}""")
        assertTrue(flagged.calendarAttention)
    }

    @Test
    fun aTodosLengthDecodesAndAbsentMeansNoLength() {
        val timed = ContractJson.decodeFromString(Todo.serializer(), TodosFixtures.TIMED)
        assertEquals(90, timed.whenDay?.minutes)
        val page =
            ContractJson.decodeFromString(
                TodoQueryAnswer.serializer(),
                TodosFixtures.routes.getValue("POST /api/todos/query"),
            )
        assertNull(
            page.todos
                .first()
                .whenDay
                ?.minutes,
        )
        val noLength =
            ContractJson.decodeFromString(Todo.serializer(), TodosFixtures.TIMED.replace(""","minutes":90""", ""))
        assertEquals("17:00", noLength.whenDay?.time)
        assertNull(noLength.whenDay?.minutes)
    }

    @Test
    fun aRowShowsTheLengthAsAnEndTimeAndOnlyWhenThereIsOne() {
        val timed = ContractJson.decodeFromString(Todo.serializer(), TodosFixtures.TIMED)
        assertTrue(TodoRows.meta(timed, today).first().endsWith("17:00\u201318:30"))
        val noLength = timed.copy(whenDay = timed.whenDay?.copy(minutes = null))
        assertTrue(TodoRows.meta(noLength, today).first().endsWith("17:00"))
        assertFalse(TodoRows.meta(noLength, today).first().contains("\u2013"))
        // A block that runs past midnight still reads as a clock time.
        assertEquals("23:30\u201300:30", TodoRows.timeWords("23:30", 60))
        // A length the server would never send is not drawn.
        assertEquals("17:00", TodoRows.timeWords("17:00", 0))
        assertEquals("17:00", TodoRows.timeWords("17:00", 1441))
    }

    @Test
    fun theAccountRequestNeverPrintsItsPassword() {
        val request = CalendarAccountCreate("cloud.example.com", "alex", "hunter2-not-real")
        assertFalse(request.toString().contains("hunter2"))
        val body = ContractJson.encodeToString(CalendarAccountCreate.serializer(), request)
        val json = ContractJson.parseToJsonElement(body).jsonObject
        assertEquals(setOf("url", "username", "password"), json.keys)
    }

    @Test
    fun requestsSendWhatTheServerRequiresAndNothingItDoesNot() {
        fun encode(body: String) = ContractJson.parseToJsonElement(body).jsonObject

        val start =
            encode(
                ContractJson.encodeToString(
                    CalendarStartRequest.serializer(),
                    CalendarStartRequest("p1", "leave", false),
                ),
            )
        // The defaults of the server are sent explicitly: a refused start must never depend on them.
        assertEquals(setOf("preview_id", "existing", "beside_other"), start.keys)
        val link =
            encode(
                ContractJson.encodeToString(
                    CalendarLinkCreate.serializer(),
                    CalendarLinkCreate("a", "https://x/", "l1", options = CalendarLinkOptionsRequest(keepDone = true)),
                ),
            )
        assertEquals(setOf("account_id", "calendar_url", "list", "options"), link.keys)
        assertEquals(setOf("keep_done"), (link["options"] as JsonObject).keys)
        assertNotNull(link["list"])
    }

    @Test
    fun aLeftAloneEventSaysWhetherItCanBecomeATodoAndALineWhetherItIsUndone() {
        val link =
            ContractJson
                .decodeFromString(CalendarOverview.serializer(), route("GET /api/todos/calendar"))
                .links
                .single()
        val items = link.leftAlone.associate { it.reason to it.items }
        assertFalse(items.getValue("repeat").any { it.importable })
        assertTrue(items.getValue("existing_at_start").single().importable)
        val line =
            ContractJson
                .decodeFromString(
                    CalendarActivityAnswer.serializer(),
                    route("GET /api/todos/calendar/links/{id}/activity"),
                ).lines
                .single()
        assertFalse(line.undone)
        val undone = ContractJson.decodeFromString(CalendarActivityLine.serializer(), """{"id":"x","undone":true}""")
        assertTrue(undone.undone)
        // An answer from before the field existed reads as not importable and not undone.
        val old = ContractJson.decodeFromString(CalendarLeftAloneItem.serializer(), """{"uid":"u","title":"t"}""")
        assertFalse(old.importable)
    }

    @Test
    fun theMeAnswerCarriesTheTagsOfTheLists() {
        val me = ContractJson.decodeFromString(TodosMe.serializer(), TodosFixtures.routes.getValue("GET /api/todos/me"))
        assertEquals("Errands", me.tags.single().name)
        assertEquals(TodosFixtures.PERSONAL, me.tags.single().listId)
        assertEquals("Errands", CalendarRows.matchingTag(me.tags, TodosFixtures.PERSONAL, "@errands")?.name)
        assertNull(CalendarRows.matchingTag(me.tags, TodosFixtures.HOUSEHOLD, "errands"))
        assertNull(CalendarRows.matchingTag(me.tags, TodosFixtures.PERSONAL, "  "))
    }

    @Test
    fun aPreviewNamesTheChoiceInTheQueryAndTheEventsInTheBody() {
        val recorder = RecordingApi()
        val plain = recorder.call { previewCalendarLink("k1") }
        assertNull(plain.url.queryParameter("existing"))
        assertEquals(0L, plain.body?.contentLength())
        val chosen = recorder.call { previewCalendarLink("k1", existing = "from_today") }
        assertEquals("from_today", chosen.url.queryParameter("existing"))
        val lifted = recorder.call { previewCalendarLink("k1", pairs = listOf("u1", "u2")) }
        assertNull(lifted.url.queryParameter("existing"))
        val sent = Buffer().also { lifted.body?.writeTo(it) }.readUtf8()
        assertEquals("""{"pairs":["u1","u2"]}""", sent)
    }

    @Test
    fun aLeftAloneDayReadsInWordsWithTheYearOnlyWhenItIsNotThisOne() {
        assertEquals("Thu 17 Dec", CalendarRows.dayWords("2026-12-17", today))
        assertEquals("Fri 1 Jan 2027", CalendarRows.dayWords("2027-01-01", today))
        assertEquals("someday", CalendarRows.dayWords("someday", today))
    }
}
