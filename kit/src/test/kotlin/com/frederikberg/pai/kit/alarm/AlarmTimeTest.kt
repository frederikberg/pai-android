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

    @Test
    fun secondsShowOnlyForAnAlarmThatHasThem() {
        assertEquals("08:30", AlarmTime.clockText(Instant.parse("2026-12-11T07:30:00Z"), berlin))
        assertEquals("08:30:15", AlarmTime.clockText(Instant.parse("2026-12-11T07:30:15Z"), berlin))
    }

    @Test
    fun theDayIsNamedInTheZoneOfTheClockNotInUtc() {
        // 23:30 UTC on the 11th is already the 12th in Berlin.
        val late = Instant.parse("2026-12-11T23:30:00Z")
        assertEquals("Tomorrow", AlarmTime.dayLabel(late, now, berlin))
        assertEquals("Today", AlarmTime.dayLabel(late, now, ZoneId.of("UTC")))
        assertEquals("Sunday", AlarmTime.dayLabel(Instant.parse("2026-12-13T10:00:00Z"), now, berlin))
    }
}
