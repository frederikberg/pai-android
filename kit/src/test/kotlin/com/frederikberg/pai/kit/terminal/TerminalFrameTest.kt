package com.frederikberg.pai.kit.terminal

import com.frederikberg.pai.kit.live.SseRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalFrameTest {
    private val reset = "\u001B[H\u001B[2J"

    private fun chunk(data: String) = TerminalFrameChunk.from(SseRecord(null, "frame", data))

    @Test
    fun aFrameWithTheResetMarkerReplacesTheBuffer() {
        assertEquals("new", TerminalFrameFolder.fold("old", "${reset}new"))
    }

    @Test
    fun theLastMarkerInAChunkStartsTheSnapshot() {
        assertEquals("tail", TerminalFrameFolder.fold("", "${reset}pane text${reset}tail"))
    }

    @Test
    fun aChunkWithoutAMarkerContinuesTheSnapshot() {
        assertEquals("onetwo", TerminalFrameFolder.fold("one", "two"))
    }

    @Test
    fun theWireShapeIsDataAndLive() {
        assertEquals(TerminalFrameChunk("a\u001B[1mb", live = false), chunk("""{"data":"a\u001b[1mb","live":false}"""))
    }

    @Test
    fun anAbsentOrMalformedLiveMeansLive() {
        assertTrue(chunk("""{"data":"x"}""").live)
        assertTrue(chunk("""{"data":"x","live":"no"}""").live)
        assertTrue(chunk("""{"data":"x","live":null}""").live)
    }

    @Test
    fun aBodyThatIsNotTheExpectedJsonIsTheChunkItself() {
        assertEquals(TerminalFrameChunk("raw pane text", live = true), chunk("raw pane text"))
        assertEquals(TerminalFrameChunk("""{"live":false}""", live = true), chunk("""{"live":false}"""))
    }

    @Test
    fun theStateFoldsAndParsesTogether() {
        val state =
            TerminalPaneState.Initial
                .applying(TerminalFrameChunk("${reset}\u001B[31mred", live = true))
                .applying(TerminalFrameChunk("${reset}second\nrow", live = false))

        assertEquals(listOf("second", "row"), state.screen.lines.map { it.text })
        assertFalse(state.live)
        assertTrue(state.hasFrame)
    }

    @Test
    fun controlChordsAreLettersMinusSixtyFourInEitherCase() {
        assertEquals("\u0003", TerminalKeyBytes.controlChord('c'))
        assertEquals("\u0002", TerminalKeyBytes.controlChord('B'))
        assertEquals(null, TerminalKeyBytes.controlChord('1'))
        assertEquals(null, TerminalKeyBytes.controlChord('ä'))
    }
}
