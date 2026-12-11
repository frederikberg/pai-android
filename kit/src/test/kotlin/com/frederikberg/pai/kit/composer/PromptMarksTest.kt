package com.frederikberg.pai.kit.composer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PromptMarksTest {
    private val skills = listOf("plan", "summarize", "pai:review")

    @Test
    fun theLeadingChainRunsAndLaterNamesAreMentions() {
        val found = SkillMentions.find("/plan the trip, then /summarize it /tmp/x", skills)
        assertEquals(
            listOf(SkillMentions.Kind.Runs to "plan", SkillMentions.Kind.Mention to "summarize"),
            found.map {
                it.kind to
                    it.name
            },
        )
    }

    @Test
    fun aTypoOfAListedSkillIsOfferedAsAFix() {
        val miss = SkillMentions.find("please /summarise this", skills).single()
        assertEquals(SkillMentions.Kind.NearMiss to "summarize", miss.kind to miss.name)
        val text = "please /summarise this"
        assertEquals("please /summarize this", SkillMentions.replace(text, miss.start, miss.end, miss.name).first)
    }

    @Test
    fun aPartialTokenAtTheCaretCompletesOnTheBareNameToo() {
        assertEquals(listOf("pai:review"), SkillMentions.completion("go /rev", 7, skills)?.candidates)
        assertNull(SkillMentions.completion("go/rev", 6, skills))
    }

    @Test
    fun aQuotedOrGluedKeywordIsNotAskedFor() {
        assertEquals(
            listOf("ultrathink"),
            PromptKeywords.words("Please ULTRATHINK about `ultracode` and ultrathink-mode"),
        )
        assertEquals("compact", BuiltinCommands.find("/compact keep the plan"))
        assertNull(BuiltinCommands.find("/compacted"))
    }

    @Test
    fun aPasteNumbersOnFromMarkersAndFilesAlike() {
        val (names, markers) = PasteMarkers.name(listOf("a.png", "b.jpg"), "see [📎 paste-2]", listOf("x-paste-3.png"))
        assertEquals(listOf("paste-4.png", "paste-5.jpg"), names)
        assertEquals("[📎 paste-4] [📎 paste-5]", markers)
        assertEquals("look [📎 paste-1] here" to 17, PasteMarkers.insert("[📎 paste-1]", "lookhere", 4, 4))
    }
}
