package com.frederikberg.pai.kit.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class AlarmTimeTest {
    private val berlin = ZoneId.of("Europe/Berlin")

    // 08:00 in Berlin, winter time.
    private val now = Instant.parse("2026-12-11T07:00:00Z")

    @Test
    fun aTimeStillAheadTodayIsToday() {
        assertEquals(Instant.parse("2026-12-11T08:30:00Z"), AlarmTime.nextOccurrence(9, 30, now, berlin))
    }

    @Test
    fun aTimeThatPassedOrIsRightNowIsTomorrow() {
        assertEquals(Instant.parse("2026-12-12T06:59:00Z"), AlarmTime.nextOccurrence(7, 59, now, berlin))
        assertEquals(Instant.parse("2026-12-12T07:00:00Z"), AlarmTime.nextOccurrence(8, 0, now, berlin))
    }

    @Test
    fun aDurationCountsFromNowToTheSecondAndAZeroDurationIsRefused() {
        assertEquals(
            Instant.parse("2026-12-11T08:01:05Z"),
            AlarmTime.relativeFireDate(1, 1, 5, Instant.parse("2026-12-11T07:00:00.900Z")),
        )
        assertNull(AlarmTime.relativeFireDate(0, 0, 0, now))
        assertNull(AlarmTime.relativeFireDate(0, 60, 0, now))
        assertNull(AlarmTime.relativeFireDate(24, 0, 0, now))
    }

    @Test
    fun theServerGetsUtcWithAnExplicitOffsetNotAZ() {
        assertEquals("2026-12-11T08:00:00+00:00", AlarmTime.wireString(Instant.parse("2026-12-11T08:00:00.700Z")))
    }
}
