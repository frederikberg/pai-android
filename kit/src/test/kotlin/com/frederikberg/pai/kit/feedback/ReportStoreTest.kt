package com.frederikberg.pai.kit.feedback

import com.frederikberg.pai.kit.TestServer
import com.frederikberg.pai.kit.auth.AuthMode
import com.frederikberg.pai.kit.cache.InMemoryDiskStore
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.RequestFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportStoreTest {
    private val server = TestServer()
    private val disk = InMemoryDiskStore()
    private val scope = CoroutineScope(Dispatchers.Unconfined)

    @After
    fun tearDown() {
        scope.cancel()
        server.close()
    }

    private fun store(leftBehind: LeftBehind? = null): ReportStore {
        val api = ApiClient(RequestFactory(server.baseUrl, "Test phone") { AuthMode.None }, OkHttpClient())
        val store = ReportStore(scope, api, disk, io = Dispatchers.Unconfined, leftBehind = leftBehind)
        runBlocking { store.state.first { it.restored } }
        return store
    }

    private fun answer(
        code: Int,
        body: String,
    ) = MockResponse
        .Builder()
        .code(code)
        .addHeader("Content-Type", "application/json")
        .body(body)
        .build()

    private val taken = """{"id":"r","duplicate":false}"""

    private fun sent(index: Int) = server.requestsTo("/api/feedback")[index].body!!.utf8()

    @Test
    fun `a report the server could not take survives a restart and arrives under the same id`() =
        runBlocking {
            server.script("/api/feedback", answer(503, """{"detail":"later"}"""))
            val first = store()
            val id = first.state.value.draft.id
            first.setText("The list is empty")
            first.addFile("a.jpg", "image/jpeg", "picture".toByteArray())

            assertEquals(SendOutcome.Kept, first.send("PAI 1"))
            assertTrue(first.waiting.value)

            server.script("/api/feedback", answer(200, taken))
            val second = store()
            second.state.first { it.queue.isEmpty() }

            val last = sent(server.requestsTo("/api/feedback").lastIndex)
            assertTrue(id in last && "picture" in last && "The list is empty\n\nPAI 1" in last)
            assertFalse(second.state.value.waiting)
        }

    @Test
    fun `a guest of one own space and a shared one is filed in their own without being asked`() =
        runBlocking {
            val choose =
                """{"detail":"Choose","namespaces":[{"namespace":"mine","shared":false},{"namespace":"all","shared":true}]}"""
            server.script("/api/feedback", answer(409, choose), answer(200, taken))
            val store = store()
            store.setText("x")

            assertEquals(SendOutcome.Sent, store.send(""))
            assertTrue("mine" in sent(1))
        }

    @Test
    fun `without a space of their own the report comes back with the choices`() =
        runBlocking {
            val choose =
                """{"detail":"Choose","namespaces":[{"namespace":"a","shared":true},{"namespace":"b","shared":true}]}"""
            server.script("/api/feedback", answer(409, choose))
            val store = store()
            val id = store.state.value.draft.id
            store.setText("x")

            assertEquals(SendOutcome.NeedsPerson, store.send(""))
            val draft = store.state.value.draft
            assertEquals(id, draft.id)
            assertEquals(listOf("a", "b"), draft.spaces.map { it.namespace })
        }

    @Test
    fun `a report about a session that is gone goes without it`() =
        runBlocking {
            server.script("/api/feedback", answer(404, """{"detail":"Session not found"}"""), answer(200, taken))
            val store = store()
            store.setSession("gone-session")
            store.setText("x")

            assertEquals(SendOutcome.Sent, store.send(""))
            assertTrue("gone-session" in sent(0))
            assertFalse("gone-session" in sent(1))
        }

    @Test
    fun `words left in the old sheet become the draft once, under their own id`() {
        val old =
            object : LeftBehind {
                var left = listOf(Report("old-id", "half written", sessionId = "s1"))

                override fun read() = left

                override fun forget() {
                    left = emptyList()
                }
            }
        store(old)
        val draft = store(old).state.value.draft

        assertEquals("old-id", draft.id)
        assertEquals("half written", draft.text)
        assertEquals("s1", draft.sessionId)
    }

    @Test
    fun `a refusal brings the text back with the server's sentence`() =
        runBlocking {
            server.script("/api/feedback", answer(413, """{"detail":"A file is too large"}"""))
            val store = store()
            store.setText("keep me")

            assertEquals(SendOutcome.NeedsPerson, store.send(""))
            assertEquals("keep me", store.state.value.draft.text)
            assertEquals("A file is too large", store.state.value.draft.refusal)
        }
}
