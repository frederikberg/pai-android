package com.frederikberg.pai.kit.dictation

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The vectors every client's marker splitting is held to (the web app's suite carries the same ones): a marker
 * counts at the start of the text or after whitespace, outside a fenced code block; in the middle of a word or
 * inside code it stays text.
 */
class TakeTextMarkersTest {
    private fun segments(text: String) = TakeText.splitSttMarkers(text).map { it.kind to it.text }

    @Test
    fun aMarkerAtTheStartOfTheTextSplits() {
        assertEquals(
            listOf(SttKind.Dictated to "", SttKind.Text to "hello world"),
            segments("stt-rec: hello world"),
        )
    }

    @Test
    fun aMarkerAfterWhitespaceSplits() {
        assertEquals(
            listOf(SttKind.Text to "foo ", SttKind.Dictated to "", SttKind.Text to "bar"),
            segments("foo stt-rec: bar"),
        )
    }

    @Test
    fun severalMarkersEachSplit() {
        assertEquals(
            listOf(
                SttKind.Dictated to "",
                SttKind.Text to "foo ",
                SttKind.Dictated to "",
                SttKind.Text to "bar",
            ),
            segments("stt-rec: foo stt-rec: bar"),
        )
    }

    @Test
    fun aMarkerInTheMiddleOfAWordStaysText() {
        assertEquals(
            listOf(SttKind.Text to "afstt-rec: bar"),
            segments("afstt-rec: bar"),
        )
    }

    @Test
    fun aMarkerInsideAFencedCodeBlockStaysText() {
        assertEquals(
            listOf(
                SttKind.Text to "before\n",
                SttKind.Text to "```\nstt-rec: code\n```",
                SttKind.Text to "\nafter",
            ),
            segments("before\n```\nstt-rec: code\n```\nafter"),
        )
    }

    @Test
    fun strippedTextIsWhatTheBubbleShows() {
        assertEquals("hello world", TakeText.sttMarkersStripped("stt-rec: hello world"))
        assertEquals("foo bar", TakeText.sttMarkersStripped("foo stt-rec: bar"))
        assertEquals("foo bar", TakeText.sttMarkersStripped("stt-rec: foo stt-rec: bar"))
    }

    @Test
    fun codeBlockMarkersStayInTheStrippedText() {
        assertEquals("```\nstt-rec: x\n```", TakeText.sttMarkersStripped("```\nstt-rec: x\n```"))
    }

    @Test
    fun textWithoutMarkersIsOneSegment() {
        assertEquals(listOf(SttKind.Text to "plain words"), segments("plain words"))
        assertEquals("plain words", TakeText.sttMarkersStripped("plain words"))
    }

    @Test
    fun anEmptyTextHasNoSegments() {
        assertEquals(emptyList<Pair<SttKind, String>>(), segments(""))
        assertEquals("", TakeText.sttMarkersStripped(""))
    }
}
