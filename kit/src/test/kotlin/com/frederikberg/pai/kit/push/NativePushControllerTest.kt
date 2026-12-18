package com.frederikberg.pai.kit.push

import com.frederikberg.pai.kit.TestServer
import com.frederikberg.pai.kit.auth.AuthMode
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.RequestFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class NativePushControllerTest {
    private val server = TestServer()
    private val records = InMemoryNativePushRecordStore()
    private val fcm = FakeFcm()
    private val helperApp = FakeHelperApp()
    private val optOut = InMemoryPushOptOut()
    private var allowed = true
    private var now = 1_000_000L

    private class FakeFcm : FcmPlatform {
        var token: String? = "fcm-token-1"
        var forgotten = 0

        /** How long Google takes to answer, so two callers can be caught in the middle of a registration. */
        var answerMs = 0L

        override suspend fun token(): String? {
            delay(answerMs)
            return token
        }

        override fun forgetToken() {
            forgotten++
        }
    }

    private class FakeHelperApp : HelperAppCleanup {
        var present = false

        override suspend fun remove(api: ApiClient): Boolean = present.also { present = false }
    }

    @After
    fun stop() = server.close()

    private val api by lazy {
        ApiClient(RequestFactory(server.baseUrl, "Test phone") { AuthMode.None }, OkHttpClient())
    }

    private fun controller() =
        NativePushController(
            PushRelayClient(OkHttpClient()),
            fcm,
            records,
            helperApp,
            { PushSession(api, server.baseUrl) },
            optOut,
            { allowed },
            "Pixel 6",
            nowMs = { now },
        )

    /** The test server plays the API and the relay both: the API names the server's own address as the relay. */
    private fun serve(listed: List<String> = listOf("s1")) {
        server.script("/api/push/relay", TestServer.json("""{"url":"${server.baseUrl}","app":"pai"}"""))
        server.script(
            "/v1/register",
            TestServer.json(
                """{"ticket":"ticket-1","ticket_id":"0123456789abcdef","expires_at":"2027-02-01T10:00:00Z"}""",
            ),
        )
        server.script("/api/push/native", TestServer.json("""{"id":"s1"}"""))
        server.script(
            "/api/push/subscriptions",
            TestServer.json(
                listed.joinToString(",", "[", "]") {
                    """{"id":"$it","user_agent":"Pixel 6","created_at":"2026-12-01T08:00:00Z","last_seen_at":"2026-12-01T08:00:00Z"}"""
                },
            ),
        )
    }

    private fun bodyOf(path: String): JsonObject =
        Json
            .parseToJsonElement(
                server
                    .requestsTo(path)
                    .last()
                    .body!!
                    .utf8(),
            ).jsonObject

    private fun record(
        token: String = "fcm-token-1",
        expiresAtMs: Long = now + 60L * 24 * 3600 * 1000,
    ) = NativePushRecord(
        server.baseUrl,
        "11111111-2222-4333-8444-555555555555",
        Base64.getEncoder().encodeToString(ByteArray(32) { it.toByte() }),
        "s1",
        token,
        expiresAtMs,
    )

    /** Seals [plaintext] the way the server does, for [record]. */
    private fun sealFor(
        record: NativePushRecord,
        plaintext: String,
    ): String {
        val nonce = ByteArray(12) { (it + 7).toByte() }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(record.contentKeyBytes, "AES"), GCMParameterSpec(128, nonce))
        cipher.updateAAD("pai-push-v1:${record.installationId}".toByteArray())
        return Base64.getEncoder().encodeToString(byteArrayOf(1) + nonce + cipher.doFinal(plaintext.toByteArray()))
    }

    @Test
    fun checksThatRunAtOnceRegisterThePhoneOnce() =
        runBlocking {
            serve()
            fcm.answerMs = 200
            val controller = controller()

            listOf(
                async(Dispatchers.Default) { controller.refresh() },
                async(Dispatchers.Default) { controller.refresh() },
            ).awaitAll()

            assertEquals(1, server.requestsTo("/api/push/native").size)
        }

    @Test
    fun aPhoneThatAllowsNotificationsRegistersByItselfThroughTheRelayTheServerNames() =
        runBlocking {
            serve()
            val controller = controller()

            controller.refresh()

            val relayBody = bodyOf("/v1/register")
            assertEquals("pai", relayBody.getValue("app").jsonPrimitive.content)
            assertEquals("fcm", relayBody.getValue("platform").jsonPrimitive.content)
            assertEquals("fcm-token-1", relayBody.getValue("token").jsonPrimitive.content)
            val body = bodyOf("/api/push/native")
            assertEquals("ticket-1", body.getValue("ticket").jsonPrimitive.content)
            val key = body.getValue("content_key").jsonPrimitive.content
            assertEquals(32, Base64.getDecoder().decode(key).size)
            val stored = records.read()!!
            assertEquals(body.getValue("installation_id").jsonPrimitive.content, stored.installationId)
            assertEquals(key, stored.contentKey)
            assertEquals(PushStatus.Registered("s1"), controller.status.value)
            assertEquals("s1", controller.subscriptionId)
        }

    @Test
    fun nothingIsRegisteredByItselfOnceThePersonTurnedNotificationsOffOrThePhoneForbidsThem() =
        runBlocking {
            serve()
            optOut.turnedOff = true
            controller().refresh()
            optOut.turnedOff = false
            allowed = false
            val controller = controller()
            controller.refresh()

            assertTrue(server.requestsTo("/v1/register").isEmpty())
            assertTrue(server.requestsTo("/api/push/native").isEmpty())
            assertEquals(PushStatus.Off, controller.status.value)
        }

    @Test
    fun turningOffRemovesTheSubscriptionAndKeepsItOffAcrossARestart() =
        runBlocking {
            serve()
            records.write(record())
            server.script("/api/push/subscriptions/s1", TestServer.status(204))
            controller().disable()

            controller().refresh()

            assertEquals(1, server.requestsTo("/api/push/subscriptions/s1").size)
            assertNull(records.read())
            assertTrue(server.requestsTo("/api/push/native").isEmpty())
            assertEquals(1, fcm.forgotten)
        }

    @Test
    fun aSubscriptionTheServerDroppedIsMadeAgainUnderTheSameInstallationAndKey() =
        runBlocking {
            serve(listed = emptyList())
            val before = record()
            records.write(before)

            controller().refresh()

            val body = bodyOf("/api/push/native")
            assertEquals(before.installationId, body.getValue("installation_id").jsonPrimitive.content)
            assertEquals(before.contentKey, body.getValue("content_key").jsonPrimitive.content)
        }

    @Test
    fun aTicketCloseToExpiryIsRenewedQuietly() =
        runBlocking {
            serve()
            records.write(record(expiresAtMs = now + 24L * 3600 * 1000))
            val controller = controller()

            controller.refresh()

            assertEquals(1, server.requestsTo("/api/push/native").size)
            assertEquals(PushStatus.Registered("s1"), controller.status.value)
        }

    @Test
    fun aRelayThatRefusesLeavesTheServerUntouchedAndSaysWhy() =
        runBlocking {
            serve()
            server.script(
                "/v1/register",
                MockResponse
                    .Builder()
                    .code(400)
                    .body("unknown app")
                    .build(),
            )
            val controller = controller()

            controller.enable()

            val failed = controller.status.value as PushStatus.Failed
            assertTrue(failed.message, "unknown app" in failed.message)
            assertTrue(server.requestsTo("/api/push/native").isEmpty())
            assertNull(records.read())
        }

    @Test
    fun movingToGooglesServiceRemovesTheHelperAppRegistrationAndRegistersInstead() =
        runBlocking {
            serve()
            optOut.turnedOff = true
            helperApp.present = true

            controller().refresh()

            assertEquals(1, server.requestsTo("/api/push/native").size)
        }

    @Test
    fun aPushOpensOnlyWhileThisPhoneHoldsItsRegistration() =
        runBlocking {
            val held = record()
            records.write(held)
            val controller = controller()
            val blob =
                sealFor(held, """{"title":"t","body":"b","url":"/apps/notifications","tag":"x","channel":"todos"}""")

            val shown = controller.receive(NativePushController.TYPE_ALERT, blob) as PushReceipt.Show
            controller.onSignedOut()

            assertEquals("todos", shown.notification.kind)
            assertEquals(PushReceipt.Ignore, controller.receive(NativePushController.TYPE_ALERT, blob))
            assertEquals(1, fcm.forgotten)
        }

    @Test
    fun aSilentWakeAsksForTheAlarmsToBeReadAgain() {
        records.write(record())

        assertEquals(PushReceipt.RecheckAlarms, controller().receive(NativePushController.TYPE_BACKGROUND, null))
    }
}
