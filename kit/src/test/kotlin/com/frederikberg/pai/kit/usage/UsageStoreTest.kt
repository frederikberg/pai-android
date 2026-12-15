package com.frederikberg.pai.kit.usage

import com.frederikberg.pai.kit.TestServer
import com.frederikberg.pai.kit.auth.AuthMode
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.RequestFactory
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UsageStoreTest {
    private val server = TestServer()

    @After
    fun stop() = server.close()

    private val store =
        UsageStore(ApiClient(RequestFactory(server.baseUrl, "Test phone") { AuthMode.None }, OkHttpClient()))

    private val report =
        """{"five_hour":{"utilization":23.4,"resets_at":"2026-11-20T14:00:00.123456+00:00",
             "pace":{"line_percent":30.0,"delta_points":-7.0,"level":"on_pace"}},
           "seven_day_models":[{"model":"Fable","utilization":12.0}]}"""

    @Test
    fun theWindowsTheAgentReportedHaveRowsThePlanWideOnesFirstAndOneForEachModel() =
        runTest {
            server.script("/api/usage", TestServer.json(report))

            store.load()

            val rows = store.state.value.rows
            assertEquals(listOf(UsageRow.Window.FiveHour, UsageRow.Window.SevenDayModel), rows.map { it.window })
            assertEquals("Fable", rows[1].model)
            assertNotNull("six fractional digits read", rows[0].resetsAt)
            assertNull("a window without a reset has none", rows[1].resetsAt)
        }

    @Test
    fun aQuietReadThatFailsKeepsTheLastFiguresButTheScreensFirstReadShowsTheError() =
        runTest {
            server.script("/api/usage", TestServer.jsonError(500, "down"))
            store.load()
            assertEquals("down", store.state.value.error)

            server.script("/api/usage", TestServer.json(report))
            store.load()
            server.script("/api/usage", TestServer.jsonError(500, "down"))
            store.refresh()

            assertEquals(2, store.state.value.rows.size)
            assertNull(store.state.value.error)
        }
}
