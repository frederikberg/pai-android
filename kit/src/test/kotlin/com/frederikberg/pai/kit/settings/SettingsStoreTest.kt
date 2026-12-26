package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.contract.UserRole
import com.frederikberg.pai.kit.TestServer
import com.frederikberg.pai.kit.auth.AuthMode
import com.frederikberg.pai.kit.cache.InMemoryDiskStore
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.RequestFactory
import com.frederikberg.pai.kit.stores.Capabilities
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsStoreTest {
    private val server = TestServer()
    private val disk = InMemoryDiskStore()

    @After
    fun stop() = server.close()

    private fun store() =
        SettingsStore(
            ApiClient(RequestFactory(server.baseUrl, "Test phone") { AuthMode.None }, OkHttpClient()),
            disk,
        )

    private fun answer(
        notifySessions: Boolean,
        order: String = """["todos","---","sessions"]""",
    ) = """{"schema":{"notify_sessions":{"scope":"person","kind":"bool","default":true,"ui":false}},
            "person":{"notify_sessions":$notifySessions,"app_order":$order},
            "instance":null,
            "notification_kinds":[{"id":"sessions","label":"Sessions","everywhere_key":"notify_sessions",
              "reaches":["android"]}]}"""

    @Test
    fun theKindsAndTheOrderOfAppsComeFromTheServerAndAreKeptForTheNextStart() =
        runTest {
            server.script("/api/settings", TestServer.json(answer(true)))
            val first = store()
            first.load()

            assertEquals(
                listOf("sessions"),
                first.state.value.kinds
                    .map { it.id },
            )
            assertEquals(listOf("todos", "---", "sessions"), first.appOrder.value)

            val coldStart = store()
            coldStart.restore()
            assertEquals(
                listOf("sessions"),
                coldStart.state.value.kinds
                    .map { it.id },
            )
            assertEquals(listOf("todos", "---", "sessions"), coldStart.appOrder.value)
            assertFalse("a copy is not an answer", coldStart.state.value.isLoaded)
        }

    @Test
    fun aSwitchSendsOnlyItsKeyAndTakesTheServersValues() =
        runTest {
            server.script("/api/settings", TestServer.json(answer(true)))
            server.script("/api/settings/person", TestServer.json("""{"person":{"notify_sessions":false}}"""))
            val store = store()
            store.load()

            assertTrue(store.setSwitch("notify_sessions", false))

            assertEquals(
                """{"notify_sessions":false}""",
                server
                    .requestsTo("/api/settings/person")
                    .single()
                    .body!!
                    .utf8(),
            )
            assertFalse(store.state.value.isOn("notify_sessions"))
        }

    @Test
    fun startModelAndThinkingTravelInOneRequestAndAreReadBack() =
        runTest {
            server.script("/api/settings", TestServer.json(answer(true)))
            server.script(
                "/api/settings/person",
                TestServer.json("""{"person":{"start_model":"vibe:large","start_thinking":"high"}}"""),
            )
            val store = store()
            store.load()

            assertTrue(
                store.update(
                    mapOf(
                        SettingsState.START_MODEL to JsonPrimitive("vibe:large"),
                        SettingsState.START_THINKING to JsonPrimitive("high"),
                    ),
                ),
            )

            val sent =
                server
                    .requestsTo("/api/settings/person")
                    .single()
                    .body!!
                    .utf8()
            assertEquals("""{"start_model":"vibe:large","start_thinking":"high"}""", sent)
            assertEquals("vibe:large", store.state.value.startModel)
            assertEquals("high", store.state.value.startThinking)
        }

    @Test
    fun theNewSessionsPageIsListedOnlyWhereTheServerDeclaresAStartModel() {
        val guest = Capabilities(UserRole.Guest)

        assertFalse(SettingsPage.NewSessions in SettingsPage.listed(guest, emptySet()))
        assertTrue(SettingsPage.NewSessions in SettingsPage.listed(guest, setOf(SettingsState.START_MODEL)))
    }

    @Test
    fun aRefusedSwitchGoesBackAndSaysWhy() =
        runTest {
            server.script("/api/settings", TestServer.json(answer(true)))
            server.script("/api/settings/person", TestServer.jsonError(422, "not allowed"))
            val store = store()
            store.load()

            assertFalse(store.setSwitch("notify_sessions", false))

            assertTrue(store.state.value.isOn("notify_sessions"))
            assertEquals("not allowed", store.state.value.refusal)
            store.clearRefusal()
            assertNull(store.state.value.refusal)
        }

    @Test
    fun anAppOrderWrittenFromThisPhoneKeepsWhatOnlyAnotherDeviceKnows() =
        runTest {
            server.script("/api/settings", TestServer.json(answer(true, """["magic","todos","---","sessions"]""")))
            server.script("/api/settings/person", TestServer.json("""{"person":{"app_order":[]}}"""))
            val store = store()
            store.load()

            store.setAppOrder(listOf("sessions", "todos", "---"))

            val sent =
                server
                    .requestsTo("/api/settings/person")
                    .single()
                    .body!!
                    .utf8()
            assertEquals("""{"app_order":["sessions","todos","magic","---"]}""", sent)
        }

    @Test
    fun aFailedReadSaysSoAndKeepsWhatWasShown() =
        runTest {
            server.script("/api/settings", TestServer.json(answer(true)))
            val store = store()
            store.load()
            server.script("/api/settings", TestServer.jsonError(500, "down"))

            store.load()

            assertNotNull(store.state.value.loadError)
            assertEquals(1, store.state.value.kinds.size)
        }
}
