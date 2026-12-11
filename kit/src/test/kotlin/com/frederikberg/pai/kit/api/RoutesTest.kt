package com.frederikberg.pai.kit.api

import com.frederikberg.pai.kit.net.ApiClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every route the client names is one a guest may call, with the method the server lists it under,
 * or lies under a prefix the server opens to a guest whole. The table is the vendored copy of the
 * server's own; the calls fail at the network on purpose, the request is what is under test. Calls
 * are registered per area ([RouteArea]).
 */
class RoutesTest {
    private val recorder = RecordingApi()

    private fun call(block: suspend ApiClient.() -> Unit) = recorder.call(block)

    private val table: List<String> =
        File("../contract/src/test/resources/api-contract/guest-routes.txt")
            .also { assertTrue("run from the kit module: ${it.absolutePath}", it.exists()) }
            .readLines()
            .filter { it.isNotBlank() }

    private val guestRoutes: List<Pair<String, Regex>> =
        table
            .filterNot { it.startsWith(PREFIX) }
            .map { line ->
                val (method, path) = line.split(' ', limit = 2)
                method to
                    Regex(path.split('/').joinToString("/") { if (it.startsWith("{")) "[^/]+" else Regex.escape(it) })
            }

    private val guestPrefixes: List<String> = table.filter { it.startsWith(PREFIX) }.map { it.removePrefix(PREFIX) }

    /** Every area of the app; a new area is one line here and its own file. */
    private val areas: List<RouteArea> =
        listOf(
            CoreRoutes,
            SessionsRoutes,
            TranscriptRoutes,
            ComposeRoutes,
            NotificationsRoutes,
            SettingsRoutes,
            OpenItemsRoutes,
            SessionToolsRoutes,
            PlacesRoutes,
            ReportsRoutes,
            TodosRoutes,
        )

    private val calls = areas.flatMap { it.calls.entries }.associate { it.toPair() }

    @Test
    fun everyRouteTheClientNamesIsOneAGuestMayCallWithThatMethod() {
        calls.forEach { (name, block) ->
            val request = call(block)
            val path = request.url.encodedPath
            val allowed =
                guestRoutes.any { (method, pattern) -> method == request.method && pattern.matches(path) } ||
                    guestPrefixes.any { path.startsWith(it) }
            assertTrue("$name: ${request.method} $path is not in the guest route table", allowed)
        }
    }

    @Test
    fun noCallIsRegisteredByTwoAreas() {
        val names = areas.flatMap { it.calls.keys }
        assertEquals(
            emptyList<String>(),
            names
                .groupBy { it }
                .filterValues { it.size > 1 }
                .keys
                .toList(),
        )
    }

    @Test
    fun theTableHoldsRoutesAndPrefixes() {
        assertTrue(guestRoutes.any { it.first == "GET" })
        assertTrue(guestPrefixes.isNotEmpty())
    }

    @Test
    fun theClientNamesEveryRouteItSendsUnderTheApiPrefix() {
        calls.forEach { (name, block) -> assertTrue(name, call(block).url.encodedPath.startsWith("/api/")) }
    }

    @Test
    fun aMessagePageNamesExactlyOneWindow() {
        val query = call { listMessages(SAMPLE_SESSION_ID, MessageWindow.Before(40), 25) }.url
        assertEquals("40", query.queryParameter("before_id"))
        assertEquals("25", query.queryParameter("limit"))
        assertEquals(null, query.queryParameter("tail"))
        assertEquals(null, query.queryParameter("after_id"))

        assertEquals("true", call { listMessages(SAMPLE_SESSION_ID, MessageWindow.Tail) }.url.queryParameter("tail"))
        assertEquals(
            "7",
            call { listMessages(SAMPLE_SESSION_ID, MessageWindow.Around(7)) }.url.queryParameter("around_id"),
        )
    }

    @Test
    fun theSessionListAsksForTheServersListedSetByDefault() {
        assertEquals("listed", call { listSessions() }.url.queryParameter("kind"))
    }

    @Test
    fun aSendIsMultipartAndCarriesItsClientMessageId() {
        val request =
            call {
                postMessage("m-42", "hello", sessionId = SAMPLE_SESSION_ID, draftAttachmentIds = listOf("a1", "a2"))
            }
        val body =
            okio.Buffer().also { request.body!!.writeTo(it) }.readUtf8()

        assertTrue(
            request.body!!
                .contentType()
                .toString()
                .startsWith("multipart/form-data; boundary="),
        )
        assertTrue(body, "name=\"client_message_id\"\r\n\r\nm-42" in body)
        assertTrue(body, "name=\"session_id\"\r\n\r\n$SAMPLE_SESSION_ID" in body)
        assertEquals(2, Regex("name=\"draft_attachment_ids\"").findAll(body).count())
    }

    @Test
    fun aDraftKeyIsEscapedInThePath() {
        assertEquals("/api/drafts/a%20b", call { putDraft("a b", "t", "dev") }.url.encodedPath)
    }

    @Test
    fun theDeviceNameRidesEveryRequest() {
        assertEquals("Test phone", call { getMe() }.header("X-Device-Name"))
    }

    private companion object {
        const val PREFIX = "PREFIX "
    }
}
