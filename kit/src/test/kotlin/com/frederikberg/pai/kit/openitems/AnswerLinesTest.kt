package com.frederikberg.pai.kit.openitems

import org.junit.Assert.assertEquals
import org.junit.Test

class AnswerLinesTest {
    @Test
    fun aMessageOfAnswersIsReadWithoutTheirLabelsAndAnyOtherAsItWasWritten() {
        assertEquals("ICE 685 um 09:28", AnswerLines.withoutLabels("D1: ICE 685 um 09:28"))
        assertEquals("Ja\nDo it", AnswerLines.withoutLabels("D1 (Zug): Ja\n\nS2: Do it"))
        listOf("D1: Ja\nUnd bitte am Fenster", "D1:", "Treffen um 9: Gleis 3", "").forEach {
            assertEquals(it, AnswerLines.withoutLabels(it))
        }
    }
}
