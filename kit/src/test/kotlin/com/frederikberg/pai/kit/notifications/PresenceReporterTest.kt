@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.notifications

import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class PresenceReporterTest {
    @Test
    fun itBeatsWhileInFrontSaysSoAtOnceOnLeavingAndSurvivesAFailedReport() =
        runTest {
            val inFront = MutableStateFlow(false)
            val sent = mutableListOf<Boolean>()
            var failNext = false
            val reporter =
                PresenceReporter(inFront, { active ->
                    if (failNext) {
                        failNext = false
                        throw ApiError.Transport("offline")
                    }
                    sent += active
                }, beatMs = 1_000)
            backgroundScope.launch { reporter.run() }

            runCurrent()
            assertEquals("nothing is said before the app first comes to the front", emptyList<Boolean>(), sent)

            inFront.value = true
            runCurrent()
            failNext = true
            advanceTimeBy(1_001)
            advanceTimeBy(1_000)
            assertEquals("a beat that failed is followed by the next one", listOf(true, true), sent.take(2))
            val beats = sent.size

            inFront.value = false
            runCurrent()
            assertEquals(false, sent.last())
            advanceTimeBy(5_000)
            assertEquals("no beat after leaving", beats + 1, sent.size)
        }
}
