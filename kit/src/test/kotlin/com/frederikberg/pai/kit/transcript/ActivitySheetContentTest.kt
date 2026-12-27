package com.frederikberg.pai.kit.transcript

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivitySheetContentTest {
    private fun run(
        key: String,
        vararg steps: String,
        took: Double? = null,
    ) = TranscriptRow.Activity(
        key,
        null,
        steps.map { ActivityStep(it, StepKind.Command) },
        ActivitySummary.Worked,
        tookSeconds = took,
    )

    private fun wrote(key: String) = TranscriptRow.Prose(key, null, emptyList(), cut = false)

    private fun said(key: String) =
        TranscriptRow.Bubble(key, null, BubbleKind.Own, null, Bounded.of("x", 1), emptyList())

    private fun taken(
        rows: List<TranscriptRow>,
        key: String,
        onward: Boolean = true,
    ) = ActivitySheetContent.of(rows, key, onward)!!.entries.map { it.key }

    @Test
    fun theNewestWorkGoesOnAcrossWhatPaiWritesAndStopsAtWhatSomebodySays() {
        val rows = listOf(run("a", "1"), wrote("w"), run("b", "2"), wrote("z"), said("u"), run("c", "3"))

        assertEquals(listOf("1", "w", "2", "z"), taken(rows, "a"))
        assertEquals(listOf("1"), taken(rows, "a", onward = false))
    }

    @Test
    fun theTurnsLengthEndsItAndItsAnswerStaysWithIt() {
        val rows = listOf(run("a", "1", took = 3.0), wrote("w"), run("b", "2"))

        assertEquals(listOf("1", "w"), taken(rows, "a"))
    }

    @Test
    fun onlyTheNewestWorkOfARunningTurnGoesOn() {
        val rows = listOf(said("u"), run("a", "1"), wrote("w"), run("b", "2"), wrote("z"))

        assertTrue(ActivitySheetContent.goesOn(rows, "b", running = true))
        assertFalse(ActivitySheetContent.goesOn(rows, "a", running = true))
        assertFalse(ActivitySheetContent.goesOn(rows, "b", running = false))
        assertFalse(ActivitySheetContent.goesOn(rows + said("v"), "b", running = true))
    }
}
