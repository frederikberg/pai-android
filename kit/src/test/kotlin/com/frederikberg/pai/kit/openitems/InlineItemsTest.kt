package com.frederikberg.pai.kit.openitems

import com.frederikberg.pai.contract.OpenItemState
import org.junit.Assert.assertEquals
import org.junit.Test

class InlineItemsTest {
    private fun display(
        marker: ItemMarker,
        listed: List<com.frederikberg.pai.contract.OpenItem>?,
        mayDecide: Boolean = true,
        messageId: Long? = 7,
        lines: Map<String, String> = emptyMap(),
        reopened: Set<String> = emptySet(),
    ) = InlineItemDisplay.of(marker, mayDecide, listed, messageId, { lines[it.id] }, reopened)

    @Test
    fun anAccountThatSeesNoOpenItemsSeesTheMarkerText() {
        assertEquals(
            InlineItemDisplay.Marker("{{D1}}"),
            display(ItemMarker.Decision(1), listOf(decision(1)), mayDecide = false),
        )
        assertEquals(InlineItemDisplay.Marker("{{S2}}"), display(ItemMarker.Suggestion(2), null, mayDecide = false))
    }

    @Test
    fun beforeTheSessionsItemsAreReadAMarkerDrawsNothingInsteadOfFlashingAsText() {
        assertEquals(InlineItemDisplay.Loading, display(ItemMarker.Decision(1), null))
    }

    @Test
    fun aNumberTheSessionNeverHadStaysAsTheMarkerText() {
        assertEquals(InlineItemDisplay.Marker("{{D9}}"), display(ItemMarker.Decision(9), listOf(decision(1))))
        assertEquals(InlineItemDisplay.Marker("{{D1}}"), display(ItemMarker.Decision(1), listOf(suggestion(1))))
    }

    @Test
    fun anOpenItemDrawsItsCardWithWhereItsPickStandsInTheMessage() {
        val item = decision(1, pick = "yes")
        assertEquals(
            InlineItemDisplay.Open(item, OpenItemDraftState.InMessage),
            display(ItemMarker.Decision(1), listOf(item), lines = mapOf(item.id to "yes")),
        )
        assertEquals(
            InlineItemDisplay.Open(item, OpenItemDraftState.None),
            display(ItemMarker.Decision(1), listOf(item)),
        )
    }

    @Test
    fun aClosedItemIsOneLineUntilTheReaderOpensItAgain() {
        val closed = decision(1, state = OpenItemState.Answered)
        assertEquals(InlineItemDisplay.Closed(closed), display(ItemMarker.Decision(1), listOf(closed)))
        assertEquals(
            InlineItemDisplay.Reopened(closed),
            display(ItemMarker.Decision(1), listOf(closed), reopened = setOf(closed.id)),
        )
    }

    @Test
    fun aDecisionBlockDrawsTheCardTheServerMadeFromItByReplyAndPosition() {
        val made = decision(4).copy(messageId = 7, messagePosition = 1)
        val other = decision(5).copy(messageId = 8, messagePosition = 1)
        val block = ItemMarker.Block(1, "> [!decision] Plant? {#plant}\n> body")
        assertEquals(InlineItemDisplay.Open(made, OpenItemDraftState.None), display(block, listOf(other, made)))
    }

    @Test
    fun aDecisionBlockWithoutACardDrawsItsOwnTextWithoutAnswers() {
        val block = ItemMarker.Block(0, "> [!decision] Plant? {#plant}\n> body")
        val expected = InlineItemDisplay.BlockText("Plant?", "body")
        assertEquals(expected, display(block, listOf(decision(1))))
        assertEquals(expected, display(block, null))
        assertEquals(
            expected,
            display(block, listOf(decision(1).copy(messageId = 7, messagePosition = 0)), mayDecide = false),
        )
        assertEquals(
            expected,
            display(block, listOf(decision(1).copy(messageId = 7, messagePosition = 0)), messageId = null),
        )
    }
}
