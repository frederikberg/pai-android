@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.terminal

import com.frederikberg.pai.kit.api.TerminalScroll
import com.frederikberg.pai.kit.auth.AuthMode
import com.frederikberg.pai.kit.live.ScriptedTransport
import com.frederikberg.pai.kit.live.SseTiming
import com.frederikberg.pai.kit.live.StreamConnections
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.net.RequestFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalStoreTest {
    private class Remote : TerminalRemote {
        val inputs = mutableListOf<Pair<String, Boolean>>()
        val scrolls = mutableListOf<TerminalScroll>()
        var refuse: ApiError? = null

        override suspend fun input(
            data: String,
            literal: Boolean,
        ) {
            refuse?.let { throw it }
            inputs += data to literal
        }

        override suspend fun scroll(direction: TerminalScroll) {
            refuse?.let { throw it }
            scrolls += direction
        }
    }

    private class Rig(
        val store: TerminalStore,
        val transport: ScriptedTransport,
        val remote: Remote,
        val clock: LongArray,
    )

    private fun TestScope.rig(): Rig {
        val transport = ScriptedTransport()
        val streams =
            StreamConnections(
                scope = backgroundScope,
                requests = RequestFactory("https://pai.example.com", "Test phone") { AuthMode.None },
                transport = transport,
                credentialRefresher = null,
                onAuthenticationFailure = {},
                timing =
                    SseTiming(
                        initialBackoffMs = 100,
                        maxBackoffMs = 800,
                        minAttemptIntervalMs = 50,
                        staleTimeoutMs = 60_000,
                    ),
            )
        val remote = Remote()
        val clock = longArrayOf(1_000)
        val stream = streams.openTerminal("s1")
        val store =
            TerminalStore(backgroundScope, stream, remote, { clock[0] }) { streams.closeTerminal(it) }
        return Rig(store, transport, remote, clock)
    }

    private fun frame(
        text: String,
        live: Boolean = true,
    ) = "event: frame\ndata: {\"data\":\"\\u001b[H\\u001b[2J$text\",\"live\":$live}\n\n"

    @Test
    fun framesBecomeTheScreenAndTheStreamIsTheSessionsTerminalWithoutAResumePoint() =
        runTest {
            val rig = rig()
            val connection = rig.transport.next()
            rig.store.start()
            runCurrent()

            connection.send(frame("first\\nrow"))
            runCurrent()

            val request = rig.transport.requests.single()
            assertEquals("/api/session/s1/terminal", request.url.encodedPath)
            assertNull(request.header("Last-Event-ID"))
            assertEquals(
                listOf("first", "row"),
                rig.store.state.value.pane.screen.lines
                    .map { it.text },
            )
            assertTrue(rig.store.state.value.connected)
        }

    @Test
    fun aScrolledBackFrameIsNotLiveAndALaterLiveFrameIs() =
        runTest {
            val rig = rig()
            val connection = rig.transport.next()
            rig.store.start()
            runCurrent()

            connection.send(frame("older", live = false))
            runCurrent()
            assertFalse(rig.store.state.value.pane.live)

            connection.send(frame("tail", live = true))
            runCurrent()
            assertTrue(rig.store.state.value.pane.live)
        }

    @Test
    fun anIdlePingProvesTheStreamAliveWithoutChangingTheScreen() =
        runTest {
            val rig = rig()
            val connection = rig.transport.next()
            rig.store.start()
            runCurrent()
            connection.send(frame("screen"))
            runCurrent()

            rig.clock[0] = 1_000 + 20_000
            assertTrue(
                rig.store.state.value.activity
                    .state(rig.clock[0]) is TerminalActivityState.Idle,
            )

            connection.send("event: ping\ndata: \n\n")
            runCurrent()

            assertEquals(
                TerminalActivityState.Receiving,
                rig.store.state.value.activity
                    .state(rig.clock[0]),
            )
            assertEquals(
                "screen",
                rig.store.state.value.pane.screen.lines
                    .single()
                    .text,
            )
        }

    @Test
    fun aKeyTheServerRefusesIsReportedAndTheCallerKeepsItsText() =
        runTest {
            val rig = rig()
            val failures = mutableListOf<String>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { rig.store.failures.toList(failures) }

            assertTrue(rig.store.sendInput("ls\r"))
            rig.remote.refuse = ApiError.Transport("Could not reach the server.")
            assertFalse(rig.store.sendInput("pwd\r"))
            assertFalse(rig.store.scroll(TerminalScroll.Up))

            assertEquals(listOf("ls\r" to false), rig.remote.inputs)
            assertEquals(listOf("Could not reach the server.", "Could not reach the server."), failures)
        }

    @Test
    fun closingTheStoreClosesTheStreamAndStopsReadingIt() =
        runTest {
            val rig = rig()
            val connection = rig.transport.next()
            rig.store.start()
            runCurrent()
            assertEquals(1, rig.transport.live)

            rig.store.close()
            runCurrent()
            connection.send(frame("after close"))
            runCurrent()

            assertEquals(0, rig.transport.live)
            assertFalse(rig.store.state.value.pane.hasFrame)
        }
}
