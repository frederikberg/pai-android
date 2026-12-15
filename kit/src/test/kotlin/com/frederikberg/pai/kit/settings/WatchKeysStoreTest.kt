package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.kit.TestServer
import com.frederikberg.pai.kit.auth.AuthMode
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.RequestFactory
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchKeysStoreTest {
    private val server = TestServer()

    @After
    fun stop() = server.close()

    private fun store() =
        WatchKeysStore(
            ApiClient(
                RequestFactory(server.baseUrl, "Test phone") {
                    AuthMode.None
                },
                OkHttpClient(),
            ),
        )

    private val listed =
        """[{"id":"k1","name":"fenix","hint":"pw_ab","created_at":"2026-11-02T10:00:00+00:00",
            "last_used_at":null}]"""

    @Test
    fun theNewKeysPlainTextIsKeptOnlyUntilItHasBeenSeen() =
        runTest {
            server.script("/api/watch-keys", TestServer.json(listed))
            val store = store()
            store.load()
            server.script(
                "/api/watch-keys",
                TestServer.json("""{"id":"k2","name":"edge","key":"pw_secret"}""", code = 201),
                TestServer.json(listed),
            )

            store.create("  edge ")

            assertEquals(
                """{"name":"edge"}""",
                server
                    .requestsTo("/api/watch-keys")
                    .first { it.method == "POST" }
                    .body!!
                    .utf8(),
            )
            assertEquals(
                "pw_secret",
                store.state.value.justCreated
                    ?.key,
            )
            store.acknowledgeCreated()
            assertNull(store.state.value.justCreated)
        }

    @Test
    fun aBlankNameCreatesNothing() =
        runTest {
            store().create("   ")
            assertEquals(0, server.requests.size)
        }

    @Test
    fun revokingDeletesTheKeyAndReadsTheListAgain() =
        runTest {
            server.script("/api/watch-keys", TestServer.json(listed))
            server.script("/api/watch-keys/k1", TestServer.status(204))
            val store = store()
            store.load()

            store.revoke(
                store.state.value.keys!!
                    .single(),
            )

            assertEquals(listOf("DELETE"), server.requestsTo("/api/watch-keys/k1").map { it.method })
            assertEquals(2, server.requestsTo("/api/watch-keys").size)
        }
}
