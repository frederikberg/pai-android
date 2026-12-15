package com.frederikberg.pai.kit.push

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.PushDevicePatch
import com.frederikberg.pai.kit.TestServer
import com.frederikberg.pai.kit.auth.AuthMode
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.RequestFactory
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PushControllerTest {
    private val server = TestServer()
    private val records = InMemoryPushRecordStore()
    private val platform = FakeDistributor()

    private class FakeDistributor : PushPlatform {
        var installed = true
        var registered = 0
        var unregistered = 0

        override fun hasDistributor() = installed

        override fun register(
            vapidPublicKey: String,
            label: String,
        ) {
            registered++
        }

        override fun unregister() {
            unregistered++
        }
    }

    @After
    fun stop() = server.close()

    private val api by lazy {
        ApiClient(RequestFactory(server.baseUrl, "Test phone") { AuthMode.None }, OkHttpClient())
    }

    private fun controller() =
        PushController(
            PushRegistrar(records),
            platform,
            { PushSession(api, server.baseUrl) },
            InMemoryPushOptOut(),
            "Pixel 6",
            registrationTimeoutMs = 1_000,
        )

    private fun bodyOf(path: String): JsonObject =
        Json
            .parseToJsonElement(
                server
                    .requestsTo(path)
                    .last()
                    .body!!
                    .utf8(),
            ).jsonObject

    private fun device(muted: String) =
        """{"devices":[{"id":"s1","kind":"android","name":"Pixel 6","this_device":true,"paused_until":null,
            "sleep":null,"sleep_skip_until":null,"muted_channels":$muted,"last_success_at":null},
            {"id":"b1","kind":"browser","name":"Firefox","this_device":false,"paused_until":null,"sleep":null,
            "sleep_skip_until":null,"muted_channels":[],"last_success_at":null}]}"""

    @Test
    fun theHelperAppsEndpointIsRegisteredAsThisPhonesOwn() =
        runBlocking {
            server.script("/api/push/subscriptions", TestServer.json("""{"id":"s1"}"""))
            val controller = controller()

            controller.onNewEndpoint(PushEndpointInfo("https://ntfy.example/up1", "pk", "au"))

            // The platform ties the row to this sign-in (removed at sign-out) and is what lets alarms reach it.
            assertEquals("android", bodyOf("/api/push/subscriptions").getValue("platform").jsonPrimitive.content)
            assertEquals(PushStatus.Registered("s1"), controller.status.value)
            controller.onSignedOut()
            assertFalse(controller.receives())
            assertEquals(1, platform.unregistered)
        }

    @Test
    fun withoutAHelperAppTurningOnSaysWhatIsMissing() =
        runBlocking {
            platform.installed = false
            val controller = controller()

            controller.enable()

            assertEquals(PushStatus.NoDistributor, controller.status.value)
            assertEquals(0, platform.registered)
        }

    @Test
    fun aTickTheServerRefusesIsPutBack() =
        runBlocking {
            records.write(PushRecord(server.baseUrl, "s1", "https://ntfy.example/up1"))
            server.script("/api/push/devices", TestServer.json(device("""["reports"]""")))
            server.script("/api/push/devices/s1", TestServer.jsonError(422, "unknown kind"))
            val controller = controller()
            controller.loadDevice()

            controller.setMuted("todos", muted = true)

            val sent = bodyOf("/api/push/devices/s1")
            assertEquals(
                listOf("reports", "todos"),
                sent.getValue("muted_channels").jsonArray.map { it.jsonPrimitive.content },
            )
            assertFalse("a tick change leaves the pause alone", "paused_until" in sent)
            assertEquals(listOf("reports"), controller.device.value!!.mutedChannels)
            assertNotNull(controller.notice.value)
        }

    @Test
    fun resumingADeviceSendsAnExplicitNull() {
        val encoded = ContractJson.encodeToString(PushDevicePatch.serializer(), PushDevicePatch(pausedUntil = JsonNull))

        assertTrue(encoded, Json.parseToJsonElement(encoded).jsonObject["paused_until"] == JsonNull)
    }
}
