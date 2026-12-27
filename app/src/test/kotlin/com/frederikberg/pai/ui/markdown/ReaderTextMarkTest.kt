package com.frederikberg.pai.ui.markdown

import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.buildAnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The marker pen of a search never touches a sign drawn inside the text, and the sign survives the marking. */
class ReaderTextMarkTest {
    @Test
    fun aSearchForTheSignsOwnWordsMarksNothing() {
        val text =
            buildAnnotatedString {
                append("hello ")
                appendInlineContent("mic", "dictated")
                append("world")
            }
        assertTrue(text.marked(listOf("dictated")).spanStyles.isEmpty())
    }

    @Test
    fun aMarkStillLandsOnTheWordsAfterASign() {
        val text =
            buildAnnotatedString {
                append("hello ")
                appendInlineContent("mic", "dictated")
                append("world")
            }
        val marked = text.marked(listOf("world"))
        assertEquals(listOf(14 to 19), marked.spanStyles.map { it.start to it.end })
        assertTrue(
            "the sign still draws while a search marks",
            marked.getStringAnnotations(INLINE_CONTENT_TAG, 0, marked.length).isNotEmpty(),
        )
    }

    @Test
    fun aWordTypedAndASignWithTheSameAlternateTextAreToldApart() {
        val text =
            buildAnnotatedString {
                append("dictated ")
                appendInlineContent("mic", "dictated")
                append("words")
            }
        val marked = text.marked(listOf("dictated"))
        assertEquals(listOf(0 to 8), marked.spanStyles.map { it.start to it.end })
    }
}
