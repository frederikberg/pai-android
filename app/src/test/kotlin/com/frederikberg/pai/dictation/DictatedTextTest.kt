package com.frederikberg.pai.dictation

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.TextRange
import org.junit.Assert.assertEquals
import org.junit.Test

class DictatedTextTest {
    private val field = TextFieldState("Milch Eier", TextRange(5))
    private val dictated = DictatedText(field, mutableStateOf(""))

    @Test
    fun wordsGrowWhereTheCursorStoodAndLeaveWithoutATrace() {
        dictated.write("und")
        dictated.write("und Brot")
        assertEquals("Milch und Brot Eier", field.text.toString())
        dictated.write("")
        assertEquals("Milch Eier", field.text.toString())
        dictated.write("und Brot")
        assertEquals("Milch und Brot Eier", field.text.toString())
    }

    @Test
    fun theSameWordsEarlierInTheTextAreNotTheOnesThatGrow() {
        val twice = TextFieldState("und und", TextRange(7))
        val second = DictatedText(twice, mutableStateOf(""))
        second.write("und")
        second.write("und Brot")
        assertEquals("und und und Brot", twice.text.toString())
        second.write("")
        assertEquals("und und", twice.text.toString())
    }

    @Test
    fun wordsThePersonChangedAreLeftAlone() {
        dictated.write("und Brot")
        field.edit { replace(0, length, "Milch und Brötchen Eier") }
        dictated.write("und Brot und Käse")
        assertEquals("Milch und Brötchen Eier", field.text.toString())
    }
}
