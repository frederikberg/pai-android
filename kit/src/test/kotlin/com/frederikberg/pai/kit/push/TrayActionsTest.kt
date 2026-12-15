package com.frederikberg.pai.kit.push

import com.frederikberg.pai.kit.TestServer
import com.frederikberg.pai.kit.auth.AuthMode
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.RequestFactory
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrayActionsTest {
    private fun clientOf(server: TestServer) =
        ApiClient(RequestFactory(server.baseUrl, "Test phone") { AuthMode.None }, OkHttpClient())

    @Test
    fun aReplyRetriedAfterALostAnswerReusesTheMessageIdSoItCannotSendTwiceAndThenMarksTheRowRead() =
        runTest {
            TestServer().use { server ->
                server.script(
                    "/api/messages",
                    TestServer.json("""{"detail":"busy"}""", code = 503),
                    TestServer.json("""{"message_id":1,"session_id":"s1"}"""),
                )
                server.script("/api/notifications/read", TestServer.json("""{"marked":1}"""))
                val actions = TrayActions({ clientOf(server) }, retryDelayMs = 1)

                assertEquals(ReplyOutcome.Sent, actions.reply("s1", " yes please ", "n1"))

                val posts = server.requestsTo("/api/messages")
                assertEquals(2, posts.size)
                val ids =
                    posts.map {
                        Regex(
                            """client_message_id"\r\n\r\n([^\r]+)""",
                        ).find(it.body!!.utf8())?.groupValues?.get(1)
                    }
                assertEquals(ids[0], ids[1])
                assertTrue(ids[0] != null)
                assertEquals(1, server.requestsTo("/api/notifications/read").size)
            }
        }

    @Test
    fun aRefusalIsNotRetriedAndLeavesTheRowUnread() =
        runTest {
            TestServer().use { server ->
                server.script("/api/messages", TestServer.json("""{"detail":"Session is closed"}""", code = 409))
                val actions = TrayActions({ clientOf(server) }, retryDelayMs = 1)

                val outcome = actions.reply("s1", "hello", "n1")

                assertEquals(ReplyOutcome.NotSent("Session is closed"), outcome)
                assertEquals(1, server.requestsTo("/api/messages").size)
                assertEquals(0, server.requestsTo("/api/notifications/read").size)
            }
        }

    @Test
    fun signedOutAndEmptyRepliesSendNothing() =
        runTest {
            assertEquals(ReplyOutcome.NotSent(TrayActions.SIGNED_OUT), TrayActions({ null }).reply("s1", "x", "n1"))
            TestServer().use { server ->
                assertEquals(
                    ReplyOutcome.NotSent(TrayActions.EMPTY),
                    TrayActions({ clientOf(server) }).reply("s1", "  ", "n1"),
                )
                assertEquals(0, server.requests.size)
            }
            assertFalse(TrayActions({ null }).markRead("n1"))
        }

    @Test
    fun aTrayNotificationIsTakenBackOnlyWhenItsRowIsConfirmedRead() =
        runTest {
            TestServer().use { server ->
                server.script("/api/notifications/n1", TestServer.json(row("n1", read = true)))
                server.script("/api/notifications/n2", TestServer.json(row("n2", read = false)))
                // n3 is not scripted: its read answers 404, which says nothing about whether it was read.
                val taken = TrayReconciliation.readAmong(clientOf(server), listOf("n1", "n2", "n3", "n1"))
                assertEquals(listOf("n1"), taken)
            }
            assertEquals("n1", TrayReconciliation.notificationIdOf("pai-n1"))
            assertEquals(null, TrayReconciliation.notificationIdOf("pai://notifications"))
        }

    private fun row(
        id: String,
        read: Boolean,
    ): String {
        val readAt = if (read) "\"2026-11-20T10:00:00+00:00\"" else "null"
        return """{"id":"$id","kind":"agent","created_at":"2026-11-20T09:00:00+00:00","read_at":$readAt}"""
    }
}
