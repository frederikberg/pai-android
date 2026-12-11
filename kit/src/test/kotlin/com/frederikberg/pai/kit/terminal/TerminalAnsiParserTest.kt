package com.frederikberg.pai.kit.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalAnsiParserTest {
    private val esc = "\u001B"

    private fun runs(text: String) =
        TerminalAnsiParser
            .parse(text)
            .lines
            .single()
            .runs

    @Test
    fun plainTextIsOneUnstyledRun() {
        assertEquals(listOf(TerminalRun("hello world", TerminalStyle())), runs("hello world"))
    }

    @Test
    fun normalAndBrightColoursShareOneSixteenSlotIndex() {
        assertEquals(TerminalColor.Standard(1), runs("$esc[31mred").single().style.foreground)
        assertEquals(TerminalColor.Standard(9), runs("$esc[91mbright").single().style.foreground)
        assertEquals(TerminalColor.Standard(12), runs("$esc[104mx").single().style.background)
    }

    @Test
    fun aStyleChangeSplitsTheRunAndEqualStylesStayOne() {
        val parsed = runs("plain$esc[1mbold text$esc[0mplain again")

        assertEquals(listOf("plain", "bold text", "plain again"), parsed.map { it.text })
        assertEquals(listOf(false, true, false), parsed.map { it.style.bold })
    }

    @Test
    fun defaultColourCodesClearOnlyTheirOwnChannel() {
        val parsed = runs("$esc[1;31;44ma$esc[39mb$esc[49mc")

        assertEquals(TerminalStyle(TerminalColor.Standard(1), TerminalColor.Standard(4), bold = true), parsed[0].style)
        assertEquals(TerminalStyle(null, TerminalColor.Standard(4), bold = true), parsed[1].style)
        assertEquals(TerminalStyle(null, null, bold = true), parsed[2].style)
    }

    @Test
    fun aFullResetClearsEveryAttributeAndSgr22OnlyBoldAndDim() {
        assertEquals(TerminalStyle(), runs("$esc[1;2;3;4;31ma$esc[0mb")[1].style)
        val afterNormal = runs("$esc[1;2;3;4ma$esc[22mb")[1].style
        assertEquals(TerminalStyle(italic = true, underline = true), afterNormal)
    }

    @Test
    fun extendedColoursConsumeTheirOwnParametersAndNothingAfter() {
        val indexed = runs("$esc[38;5;196;1mx").single().style
        assertEquals(TerminalColor.Indexed(196), indexed.foreground)
        assertTrue(indexed.bold)

        val trueColour = runs("$esc[48;2;255;128;0mx").single().style
        assertEquals(TerminalColor.TrueColor(255, 128, 0), trueColour.background)
    }

    @Test
    fun anExtendedColourCutShortSetsNoColourAndKeepsTheRestOfTheLine() {
        val parsed = runs("$esc[38;5mx$esc[1my")

        assertEquals(listOf("x", "y"), parsed.map { it.text })
        assertNull(parsed[0].style.foreground)
        assertTrue(parsed[1].style.bold)
    }

    @Test
    fun colourStateCarriesAcrossALineBreak() {
        val lines = TerminalAnsiParser.parse("$esc[32mone\ntwo").lines

        assertEquals(2, lines.size)
        assertEquals(
            TerminalColor.Standard(2),
            lines[1]
                .runs
                .single()
                .style.foreground,
        )
    }

    @Test
    fun nonColourSequencesAreDroppedNotDrawn() {
        val screen =
            TerminalAnsiParser.parse(
                "a$esc[2Kb$esc[10;5Hc$esc]8;;https://example.com${esc}\\d$esc]0;title\u0007e",
            )

        assertEquals("abcde", screen.lines.single().text)
    }

    @Test
    fun aSequenceCutOffAtTheEndStaysAsText() {
        assertEquals(
            "ok$esc[3",
            TerminalAnsiParser
                .parse("ok$esc[3")
                .lines
                .single()
                .text,
        )
        assertEquals(
            "ok$esc]0;never ends",
            TerminalAnsiParser
                .parse("ok$esc]0;never ends")
                .lines
                .single()
                .text,
        )
    }

    @Test
    fun aLoneEscapeKeepsTheCharacterAfterIt() {
        assertEquals(
            "${esc}Xy",
            TerminalAnsiParser
                .parse("${esc}Xy")
                .lines
                .single()
                .text,
        )
    }

    @Test
    fun carriageReturnsAreDroppedAndRowsKeepTheirTrailingPadding() {
        val screen = TerminalAnsiParser.parse("ab  \r\ncd\n")

        assertEquals(listOf("ab  ", "cd", ""), screen.lines.map { it.text })
    }

    @Test
    fun lastContentLineIgnoresBlankPaddingRows() {
        assertEquals(1, TerminalAnsiParser.parse("a\nb\n   \n\n").lastContentLine)
        assertEquals(-1, TerminalAnsiParser.parse("   \n").lastContentLine)
    }
}
