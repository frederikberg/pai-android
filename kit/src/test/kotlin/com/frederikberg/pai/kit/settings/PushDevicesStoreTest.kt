package com.frederikberg.pai.kit.settings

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
import java.time.Instant
import java.time.ZoneId

class PushDevicesStoreTest {
    private val server = TestServer()

    @After
    fun stop() = server.close()

    private val berlin = ZoneId.of("Europe/Berlin")

    private fun store(now: String = "2026-11-20T12:00:00Z") =
        PushDevicesStore(
            ApiClient(RequestFactory(server.baseUrl, "Test phone") { AuthMode.None }, OkHttpClient()),
            now = { Instant.parse(now) },
            zone = { berlin },
        )

    private fun devices(
        muted: String = "[]",
        paused: String = "null",
    ) = """{"devices":[
        {"id":"me","kind":"android","name":"Pixel","this_device":true,"muted_channels":[]},
        {"id":"d1","kind":"iphone","name":"iPhone","this_device":false,"paused_until":$paused,
         "muted_channels":$muted}]}"""

    private val patchOk = TestServer.json("""{"id":"d1"}""")

    @Test
    fun aTickIsSentAsTheWholeListAndShownAtOnce() =
        runTest {
            server.script("/api/push/devices", TestServer.json(devices(muted = """["todos"]""")))
            server.script("/api/push/devices/d1", patchOk)
            val store = store()
            store.load()
            assertEquals(
                listOf("me"),
                store.state.value.devices!!
                    .filter { it.thisDevice }
                    .map { it.id },
            )
            assertEquals(
                listOf("d1"),
                store.state.value.others
                    .map { it.id },
            )

            store.setTick(
                store.state.value.others
                    .single(),
                "reports",
                on = false,
            )

            assertEquals(
                """{"muted_channels":["todos","reports"]}""",
                server
                    .requestsTo("/api/push/devices/d1")
                    .single()
                    .body!!
                    .utf8(),
            )
        }

    @Test
    fun aRefusedTickGoesBackAndTheRefusalStaysAfterTheRead() =
        runTest {
            server.script("/api/push/devices", TestServer.json(devices()))
            server.script("/api/push/devices/d1", TestServer.jsonError(422, "not yours"))
            val store = store()
            store.load()

            store.setTick(
                store.state.value.others
                    .single(),
                "todos",
                on = false,
            )

            assertEquals(
                emptyList<String>(),
                store.state.value.others
                    .single()
                    .mutedChannels,
            )
            assertEquals("not yours", store.state.value.error)
        }

    @Test
    fun aPauseSendsTheMomentItEndsAndResumeSendsAnExplicitNull() =
        runTest {
            server.script("/api/push/devices", TestServer.json(devices()))
            server.script("/api/push/devices/d1", patchOk)
            val store = store()
            store.load()
            val device =
                store.state.value.others
                    .single()

            store.pause(device, PausePreset.Hour1)
            store.resume(device)

            val bodies = server.requestsTo("/api/push/devices/d1").map { it.body!!.utf8() }
            assertEquals(
                listOf("""{"paused_until":"2026-11-20T13:00:00+00:00"}""", """{"paused_until":null}"""),
                bodies,
            )
        }

    @Test
    fun aPauseTillMorningEndsAtTheNextSevenInThePersonsZone() {
        val evening = Instant.parse("2026-11-20T21:30:00Z")
        val night = Instant.parse("2026-11-21T04:00:00Z")
        // 22:30 Berlin: the next 07:00 is tomorrow's, 06:00 UTC.
        assertEquals(Instant.parse("2026-11-21T06:00:00Z"), PausePreset.UntilMorning.endsAt(evening, berlin))
        // 05:00 Berlin: 07:00 is still ahead today.
        assertEquals(Instant.parse("2026-11-21T06:00:00Z"), PausePreset.UntilMorning.endsAt(night, berlin))
    }

    @Test
    fun aPauseThatHasPassedIsNoPause() =
        runTest {
            server.script("/api/push/devices", TestServer.json(devices(paused = "\"2026-11-20T11:00:00+00:00\"")))
            val store = store()
            store.load()
            assertNull(
                store.pausedUntil(
                    store.state.value.others
                        .single(),
                ),
            )

            server.script("/api/push/devices", TestServer.json(devices(paused = "\"2026-11-20T15:00:00+00:00\"")))
            store.load()
            assertNotNull(
                store.pausedUntil(
                    store.state.value.others
                        .single(),
                ),
            )
        }
}
