package com.frederikberg.pai.kit.weather

import com.frederikberg.pai.contract.LocationPointReport
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Duration
import java.time.Instant

class LocationReporterTest {
    private class FakePositions : PositionProvider {
        var asked = 0
        var fix: PositionFix? = PositionFix(50.7, 6.1, 1500f, Instant.parse("2026-12-11T08:00:00Z"))

        override suspend fun latest(): PositionFix? {
            asked++
            return fix
        }
    }

    private class FakeRemote : LocationRemote {
        val sent = mutableListOf<List<LocationPointReport>>()
        var fail = false

        override suspend fun report(points: List<LocationPointReport>) {
            if (fail) throw IOException("offline")
            sent += points
        }
    }

    private var clock = Instant.parse("2026-12-11T08:00:00Z")
    private var picked = true
    private val positions = FakePositions()
    private val remote = FakeRemote()
    private val reporter = LocationReporter(positions, remote, { picked }, { clock }, Duration.ofMinutes(10))

    @Test
    fun aPhoneThatIsNotThePickedOneReadsAndSendsNothing() =
        runTest {
            picked = false

            assertFalse(reporter.report(force = true))
            assertEquals(0, positions.asked)
            assertTrue(remote.sent.isEmpty())
        }

    @Test
    fun thePickedPhoneReportsAtMostOncePerGapUnlessForced() =
        runTest {
            assertTrue(reporter.report())
            clock = clock.plusSeconds(60)
            assertFalse(reporter.report())
            assertTrue(reporter.report(force = true))
            clock = clock.plusSeconds(11 * 60)
            assertTrue(reporter.report())

            assertEquals(3, remote.sent.size)
        }

    @Test
    fun aFailedSendIsTriedAgainAtTheNextOpportunityWithoutWaitingOutTheGap() =
        runTest {
            remote.fail = true
            assertFalse(reporter.report())
            remote.fail = false
            assertTrue(reporter.report())
        }

    @Test
    fun noFixMeansNothingIsSent() =
        runTest {
            positions.fix = null

            assertFalse(reporter.report())
            assertTrue(remote.sent.isEmpty())
        }
}
