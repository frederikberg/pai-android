@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.live

import com.frederikberg.pai.kit.auth.AuthMode
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.RequestFactory
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.stores.MeStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test

class HealSignalsTest {
    @Test
    fun aStoreIsToldToReadAgainOnEveryConnectAndOnTheReturnFromTheBackground() =
        runTest {
            val transport = ScriptedTransport()
            val requests = RequestFactory("https://pai.example.com", "Test phone") { AuthMode.None }
            val streams =
                StreamConnections(
                    scope = backgroundScope,
                    requests = requests,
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
            val api = ApiClient(requests, OkHttpClient())
            val online =
                object : Connectivity {
                    override val isOnline = true

                    override fun observe(listener: (online: Boolean) -> Unit) = Unit
                }
            val connection =
                Connection(
                    "https://pai.example.com",
                    api,
                    streams,
                    MeStore(api),
                    NetworkStatus(backgroundScope, online),
                    backgroundScope,
                )
            var heals = 0
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                connection.healSignals().collect { heals++ }
            }
            val first = transport.next()
            transport.otherwise { ScriptedTransport.Connection() }

            streams.notifications.connect()
            runCurrent()
            assertEquals("first connect", 1, heals)

            first.end()
            advanceTimeBy(1_000)
            assertEquals("reconnect after a drop", 2, heals)

            streams.pause()
            runCurrent()
            streams.resume()
            advanceTimeBy(1_000)
            assertEquals("back from the background", 3, heals)
        }
}
