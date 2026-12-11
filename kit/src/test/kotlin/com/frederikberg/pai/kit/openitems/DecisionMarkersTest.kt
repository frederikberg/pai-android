package com.frederikberg.pai.kit.openitems

import com.frederikberg.pai.contract.ContractJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `decision-blocks.json` is a copy of the case table the server's and the web's own
 * tests read too: a block the server counts at a position, and an answer line it accepts, must be
 * read the same way here, or a card is drawn at the wrong block and a line is shown as in the
 * message that the server leaves unmarked.
 */
class DecisionFixtureTest {
    private val fixture: JsonObject =
        ContractJson
            .parseToJsonElement(
                requireNotNull(javaClass.getResource("/openitems/decision-blocks.json")).readText(),
            ).jsonObject

    private fun blocksOf(text: String) =
        DecisionMarkers
            .split(
                text,
            ).filterIsInstance<ReplyPart.Item>()
            .map { it.marker }
            .filterIsInstance<ItemMarker.Block>()

    @Test
    fun everyDecisionBlockCaseReadsTheBlocksAndPositionsOfTheFixture() {
        val cases = fixture.getValue("decision_blocks").jsonArray
        assertTrue("case table looks truncated", cases.size >= 12)
        for (case in cases.map { it.jsonObject }) {
            val name = case.getValue("name").jsonPrimitive.content
            val expected = case.getValue("blocks").jsonArray.map { it.jsonPrimitive.content }
            val found = blocksOf(case.getValue("text").jsonPrimitive.content)
            assertEquals("$name: block text", expected, found.map { it.text })
            assertEquals("$name: block positions", expected.indices.toList(), found.map { it.position })
        }
    }

    @Test
    fun everyAnswerLineCaseAnswersTheDecisionsOfTheFixture() {
        val cases: JsonArray =
            fixture
                .getValue("answer_lines")
                .jsonObject
                .getValue("cases")
                .jsonArray
        assertTrue("case table looks truncated", cases.size >= 18)
        for (case in cases.map { it.jsonObject }) {
            val text = case.getValue("text").jsonPrimitive.content
            val expected = case.getValue("answers").jsonObject.mapValues { it.value.jsonPrimitive.content }
            val got =
                AnswerLines
                    .itemAnswers(text)
                    .filterKeys { it.startsWith("D") }
                    .mapKeys { it.key.drop(1) }
            assertEquals(text, expected, got)
        }
    }
}

class DecisionMarkersTest {
    @Test
    fun aReplyWithoutMarkersIsOneTextPart() {
        assertEquals(listOf(ReplyPart.Text("Just words\n\nand more")), DecisionMarkers.split("Just words\n\nand more"))
    }

    @Test
    fun aMarkerLineCutsTheReplyAndItsSurroundingTextStaysAsMarkdown() {
        val parts = DecisionMarkers.split("Before\n\n{{D3}}\n\nBetween\n{{S12}}  \nAfter")
        assertEquals(
            listOf(
                ReplyPart.Text("Before\n"),
                ReplyPart.Item(ItemMarker.Decision(3)),
                ReplyPart.Text("\nBetween"),
                ReplyPart.Item(ItemMarker.Suggestion(12)),
                ReplyPart.Text("After"),
            ),
            parts,
        )
    }

    @Test
    fun aMarkerNeedsTheWholeLineAndAtMostThreeSpacesOfIndent() {
        val text = "text {{D1}} in a sentence\n    {{D2}}\n   {{D3}}\n{{D4}} trailing"
        assertEquals(
            listOf(
                ItemMarker.Decision(3),
            ),
            DecisionMarkers.split(text).filterIsInstance<ReplyPart.Item>().map {
                it.marker
            },
        )
    }

    @Test
    fun markersInsideAFencedCodeBlockStayText() {
        val text = "Show it:\n\n```\n{{D1}}\n> [!decision] Not a block\n```\n\n{{D2}}"
        assertEquals(
            listOf(
                ReplyPart.Text("Show it:\n\n```\n{{D1}}\n> [!decision] Not a block\n```\n"),
                ReplyPart.Item(ItemMarker.Decision(2)),
            ),
            DecisionMarkers.split(text),
        )
    }

    @Test
    fun aDecisionBlockIsCountedByPositionAndTakesItsQuotedLines() {
        val first = "> [!decision] First? {#a}\n> Recommended: yes\n> - yes"
        val text = "Intro\n\n$first\n\n> [!decision]+ Second\n> body\n\nOutro"
        val blocks = blocksOf(text)
        assertEquals(listOf(0, 1), blocks.map { it.position })
        assertEquals("> [!decision] First? {#a}\n> Recommended: yes\n> - yes", blocks[0].text)
    }

    @Test
    fun aDecisionInsideAnotherCalloutBelongsToThatCallout() {
        val parts =
            DecisionMarkers.split(
                "> [!suggestion] Try it\n> [!decision] Which one?\n\n> [!decision] Real\n> - a",
            )
        assertEquals(
            listOf(
                0,
            ),
            blocksOf("> [!suggestion] Try it\n> [!decision] Which one?\n\n> [!decision] Real\n> - a").map {
                it.position
            },
        )
        assertTrue((parts.first() as ReplyPart.Text).markdown.contains("> [!decision] Which one?"))
    }

    @Test
    fun aBlockReadForDrawingLosesItsMarksAndItsQuoting() {
        val read = DecisionMarkers.readBlock("> [!decision]- Ship it? {#ship} {blocks}\n> Why: it is done.\n>\n> - yes")
        assertEquals("Ship it?", read.title)
        assertEquals("Why: it is done.\n\n- yes", read.body)
    }

    @Test
    fun withoutMarkersKeepsOnlyTheProse() {
        assertEquals("Before\nAfter", DecisionMarkers.withoutMarkers("Before\n{{D1}}\nAfter"))
    }
}
