package com.frederikberg.pai.kit.reports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReportLinkTest {
    private val server = "https://pai.example.com"

    @Test
    fun `a link to a report of this server names it`() {
        assertEquals("a1b2-c3", ReportLink.reportId("https://pai.example.com/apps/reports/a1b2-c3", server))
        assertEquals("a1b2-c3", ReportLink.reportId("https://PAI.example.com/apps/reports/a1b2-c3?from=list", server))
    }

    @Test
    fun `anything else is an ordinary link`() {
        listOf(
            "https://other.example.com/apps/reports/a1",
            "https://pai.example.com.evil.net/apps/reports/a1",
            "http://pai.example.com/apps/reports/a1",
            "https://pai.example.com/apps/reports",
            "https://pai.example.com/apps/notes/a1",
            "https://pai.example.com/apps/reports/a1/extra",
            "https://pai.example.com/apps/reports/a%20b",
            "not a url",
        ).forEach { assertNull(it, ReportLink.reportId(it, server)) }
    }
}
