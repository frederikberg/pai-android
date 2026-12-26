package com.frederikberg.pai.kit.reports

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.DynamicReportKind
import com.frederikberg.pai.contract.DynamicReportsResponse
import com.frederikberg.pai.kit.api.RecordingApi
import com.frederikberg.pai.kit.api.ReportTransferTarget
import com.frederikberg.pai.kit.api.listReports
import com.frederikberg.pai.kit.api.markReportRead
import com.frederikberg.pai.kit.api.transferReport
import com.frederikberg.pai.kit.fixtures.ReportsFixtures
import okhttp3.Request
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportsApiTest {
    private val recording = RecordingApi()

    private fun Request.bodyText() = Buffer().also { body?.writeTo(it) }.readUtf8()

    @Test
    fun theListNamesViewTypesSearchAndPageAndLeavesOutWhatIsEmpty() {
        val full =
            recording.call {
                listReports(
                    "unread",
                    listOf("session", "energy"),
                    " tomato ",
                    "2026-11-20T09:00:00Z",
                )
            }
        assertEquals("/api/dynamic-reports", full.url.encodedPath)
        assertEquals("unread", full.url.queryParameter("view"))
        assertEquals("session,energy", full.url.queryParameter("types"))
        assertEquals("tomato", full.url.queryParameter("q"))
        assertEquals("2026-11-20T09:00:00Z", full.url.queryParameter("before"))

        val bare = recording.call { listReports("inbox") }
        assertNull(bare.url.queryParameter("types"))
        assertNull(bare.url.queryParameter("q"))
        assertNull(bare.url.queryParameter("before"))
    }

    @Test
    fun readingNamesTheVersionSeen() {
        assertEquals("""{"version":3}""", recording.call { markReportRead("r1", 3) }.bodyText())
    }

    @Test
    fun aTransferNamesWhereTheReportGoes() {
        fun body(target: ReportTransferTarget) = recording.call { transferReport("r1", target) }.bodyText()
        assertEquals("""{"to":{"session_id":"s1"}}""", body(ReportTransferTarget.Session("s1")))
        assertEquals("""{"to":{"new":true}}""", body(ReportTransferTarget.NewSession))
        assertEquals("""{"to":{"none":true}}""", body(ReportTransferTarget.Nobody))
    }

    @Test
    fun theCannedListDecodesIntoRowsOfBothKinds() {
        val response =
            ContractJson.decodeFromString(
                DynamicReportsResponse.serializer(),
                ReportsFixtures.routes.getValue("GET /api/dynamic-reports"),
            )
        val rows = response.reports.map(ReportRow::of)
        assertEquals(3, rows.size)
        assertTrue(response.reports.any { it.kind == DynamicReportKind.Pai })
        assertEquals("Session", rows[0].chip)
        assertEquals("Reise nach Südtirol planen", rows[0].source)
        assertEquals("4\u00A0min · 1 decision · 1 suggestion", rows[0].facts)
        assertEquals("Wochenrückblick", rows[1].chip)
        assertNull(rows[1].source)
        assertEquals(2, response.facets?.unread)
    }
}
