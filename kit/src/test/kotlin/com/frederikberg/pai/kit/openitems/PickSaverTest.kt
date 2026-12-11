@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.openitems

import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PickSaverTest {
    private val sent = mutableListOf<String?>()

    private fun landed(
        id: String,
        pick: String?,
    ): OpenItem = decision(1).copy(id = id, pick = pick)

    @Test
    fun aSaveTheNetworkCannotTakeIsSentAgainAfterAGrowingPauseUntilItLands() =
        runTest {
            var attempts = 0
            val saver =
                PickSaver(backgroundScope, { id, pick ->
                    attempts++
                    if (attempts < 3) throw ApiError.Transport("offline")
                    landed(id, pick)
                })

            val result = async { saver.save("i1", "yes") }
            runCurrent()
            assertEquals(1, attempts)
            advanceTimeBy(999)
            assertEquals(1, attempts)
            advanceTimeBy(2)
            assertEquals(2, attempts)
            advanceTimeBy(1_999)
            assertEquals(2, attempts)
            advanceTimeBy(2)
            assertEquals(3, attempts)
            assertEquals("yes", result.await().pick)
            assertNull(saver.pending("i1"))
        }

    @Test
    fun theWaitingCallbackRunsAfterEachFailureThatWillBeTriedAgain() =
        runTest {
            var attempts = 0
            var waiting = 0
            val saver =
                PickSaver(backgroundScope, { id, pick ->
                    if (++attempts < 3) throw ApiError.Http(503, "Service Unavailable")
                    landed(id, pick)
                })
            val result = async { saver.save("i1", "yes") { waiting++ } }
            advanceTimeBy(10_000)
            result.await()
            assertEquals(2, waiting)
        }

    @Test
    fun aRefusalTheServerMeansEndsTheSaveWithThatErrorAndIsNotRepeated() =
        runTest {
            var attempts = 0
            val saver =
                PickSaver(backgroundScope, { _, _ ->
                    attempts++
                    throw ApiError.Detail("conflict", 409)
                })
            val result = async { runCatching { saver.save("i1", "yes") } }
            advanceTimeBy(60_000)
            assertEquals(1, attempts)
            val error = result.await().exceptionOrNull() as ApiError.Detail
            assertEquals(409, error.statusCode)
            assertNull(saver.pending("i1"))
        }

    @Test
    fun newerTextEndsThePauseAndGoesOutAtOnceAndEveryCallerGetsTheLastOutcome() =
        runTest {
            val saver =
                PickSaver(backgroundScope, { id, pick ->
                    sent += pick
                    if (pick == "first") throw ApiError.Transport("offline")
                    landed(id, pick)
                })
            val first = async { saver.save("i1", "first") }
            runCurrent()
            assertEquals(listOf<String?>("first"), sent)
            assertEquals("first", saver.pending("i1")?.text)

            val second = async { saver.save("i1", "second") }
            runCurrent()

            assertEquals(listOf<String?>("first", "second"), sent)
            assertEquals("second", first.await().pick)
            assertEquals("second", second.await().pick)
        }

    @Test
    fun aPickTakenBackIsPendingAsNullUntilTheServerHasIt() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            val saver =
                PickSaver(backgroundScope, { id, pick ->
                    gate.await()
                    landed(id, pick)
                })
            val result = async { saver.save("i1", null) }
            runCurrent()
            assertEquals(PickSaver.Pending(null), saver.pending("i1"))
            gate.complete(Unit)
            assertNull(result.await().pick)
            assertNull(saver.pending("i1"))
        }

    @Test
    fun retryNowSendsWithoutWaitingOutThePause() =
        runTest {
            var attempts = 0
            val saver =
                PickSaver(backgroundScope, { id, pick ->
                    if (++attempts < 2) throw ApiError.Transport("offline")
                    landed(id, pick)
                })
            val result = async { saver.save("i1", "yes") }
            runCurrent()
            assertEquals(1, attempts)

            saver.retryNow()
            runCurrent()

            assertEquals(2, attempts)
            assertEquals("yes", result.await().pick)
        }

    @Test
    fun thePauseDoublesFromOneSecondUpToThirty() {
        assertEquals(listOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L), (1..7).map(PickSaver::delayMs))
    }

    @Test
    fun onlyTheServerOrTheNetworkBeingAwayIsWorthTryingAgain() {
        assertTrue(PickSaver.isTransient(ApiError.Transport("x")))
        assertTrue(PickSaver.isTransient(ApiError.Http(502, "Bad Gateway")))
        assertTrue(PickSaver.isTransient(ApiError.Detail("slow down", 429)))
        assertTrue(!PickSaver.isTransient(ApiError.Detail("closed", 409)))
        assertTrue(!PickSaver.isTransient(ApiError.Decoding("bad")))
    }
}
