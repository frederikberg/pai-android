package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.kit.TestServer
import com.frederikberg.pai.kit.auth.AuthMode
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.RequestFactory
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignInsStoreTest {
    private val server = TestServer()

    @After
    fun stop() = server.close()

    private fun store() =
        SignInsStore(
            ApiClient(
                RequestFactory(server.baseUrl, "Test phone") {
                    AuthMode.None
                },
                OkHttpClient(),
            ),
        )

    private fun row(
        id: String,
        kind: String = "app",
        active: Boolean = true,
        current: Boolean = false,
    ) = """{"id":"$id","kind":"$kind","first_seen_at":"2026-11-01T09:00:00+00:00",
        "last_seen_at":"2026-11-02T09:00:00+00:00","active":$active,"current":$current}"""

    @Test
    fun onlyPhonesAndBrowsersAreListedAndNothingActiveMeansNothingToSignOutOf() =
        runTest {
            server.script("/api/sign-ins", TestServer.json("[${row("a")},${row("m", kind = "machine")}]"))
            val store = store()
            store.load()
            assertEquals(
                listOf("a"),
                store.state.value.devices
                    .map { it.id },
            )
            assertTrue(store.state.value.hasActive)

            server.script("/api/sign-ins", TestServer.json("[${row("a", active = false)}]"))
            store.load()
            assertFalse(store.state.value.hasActive)
        }

    @Test
    fun signingOneOutPostsToItAndReadsTheListAgain() =
        runTest {
            server.script("/api/sign-ins", TestServer.json("[${row("a")},${row("b")}]"))
            server.script("/api/sign-ins/b/revoke", TestServer.json(row("b", active = false)))
            val store = store()
            store.load()

            store.revoke(
                store.state.value.devices
                    .last(),
            )

            assertEquals(1, server.requestsTo("/api/sign-ins/b/revoke").size)
            assertEquals(2, server.requestsTo("/api/sign-ins").size)
            assertFalse(store.state.value.busy)
        }

    @Test
    fun aRefusedSignOutSaysWhyAndLeavesTheListAlone() =
        runTest {
            server.script("/api/sign-ins", TestServer.json("[${row("a")}]"))
            server.script("/api/sign-ins/a/revoke", TestServer.jsonError(404, "unknown sign-in"))
            val store = store()
            store.load()

            store.revoke(
                store.state.value.devices
                    .single(),
            )

            assertEquals("unknown sign-in", store.state.value.error)
            assertEquals(1, server.requestsTo("/api/sign-ins").size)
            assertFalse(store.state.value.busy)
        }
}
