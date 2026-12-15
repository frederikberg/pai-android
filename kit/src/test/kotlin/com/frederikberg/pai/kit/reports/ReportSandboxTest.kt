package com.frederikberg.pai.kit.reports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportSandboxTest {
    @Test
    fun `the policy and the handler come before anything of the page's own`() {
        val page =
            "<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\">" +
                "<script>var own=1;</script></head><body></body></html>"
        val hardened = ReportSandbox.harden(page)
        val policy = hardened.indexOf("Content-Security-Policy")
        assertTrue(policy in 0 until hardened.indexOf("var own=1"))
        assertTrue(hardened.indexOf("paiReport") in 0 until hardened.indexOf("var own=1"))
        assertTrue("the doctype stays first", hardened.startsWith("<!doctype html>"))
        assertTrue("connections of every kind are closed", hardened.contains("connect-src 'none'"))
    }

    @Test
    fun `a page without a head still gets them first`() {
        listOf("<!DOCTYPE html><p>hi</p>", "<html><p>hi</p></html>", "<p>hi</p>").forEach { page ->
            val hardened = ReportSandbox.harden(page)
            assertTrue(page, hardened.indexOf("Content-Security-Policy") < hardened.indexOf("<p>hi</p>"))
        }
    }

    @Test
    fun `only the font hosts leave over the network`() {
        assertTrue(ReportSandbox.allowsRequest("https://fonts.googleapis.com/css2?family=Inter"))
        assertTrue(ReportSandbox.allowsRequest("https://fonts.gstatic.com/s/inter.woff2"))
        assertTrue(ReportSandbox.allowsRequest("data:image/png;base64,AAAA"))
        assertFalse(ReportSandbox.allowsRequest("https://example.com/collect?x=1"))
        assertFalse(ReportSandbox.allowsRequest("http://fonts.googleapis.com/css"))
        assertFalse(ReportSandbox.allowsRequest("https://fonts.googleapis.com.example.com/"))
        assertFalse(ReportSandbox.allowsRequest("wss://example.com/socket"))
        assertFalse(ReportSandbox.allowsRequest("file:///data/data/app/files/x"))
    }

    @Test
    fun `a link leaves the page only when tapped, and only after the reader confirms`() {
        assertEquals(
            ReportSandbox.Navigation.ConfirmOpening("https://example.com/a"),
            ReportSandbox.decide("https://example.com/a", isTappedLink = true),
        )
        assertEquals(
            ReportSandbox.Navigation.Cancel,
            ReportSandbox.decide("https://example.com/a", isTappedLink = false),
        )
        assertEquals(
            ReportSandbox.Navigation.Cancel,
            ReportSandbox.decide("intent://x#Intent;end", isTappedLink = true),
        )
        assertEquals(ReportSandbox.Navigation.Cancel, ReportSandbox.decide("javascript:alert(1)", isTappedLink = true))
        assertEquals(ReportSandbox.Navigation.Allow, ReportSandbox.decide("about:blank#section-2", isTappedLink = true))
    }
}
