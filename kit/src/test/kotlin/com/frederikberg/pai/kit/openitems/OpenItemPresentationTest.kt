package com.frederikberg.pai.kit.openitems

import com.frederikberg.pai.contract.OpenItemOwner
import com.frederikberg.pai.contract.OpenItemOwnerKind
import com.frederikberg.pai.contract.OpenItemReport
import com.frederikberg.pai.contract.OpenItemState
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.contract.SessionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenItemPresentationTest {
    private val none: (com.frederikberg.pai.contract.OpenItem) -> String? = { null }

    @Test
    fun aPickIsMatchedIgnoringCaseAndSpace() {
        val item = suggestion(1, pick = " do it ")
        assertTrue(item.isPicked("Do it"))
        assertNull(item.ownWords)
    }

    @Test
    fun aPickThatIsNoOptionIsTheReadersOwnWords() {
        assertEquals("maybe later", decision(1, pick = "maybe later").ownWords)
        assertNull(decision(1, pick = "yes").ownWords)
        assertNull(decision(1).ownWords)
    }

    @Test
    fun theRecommendedOptionIsRecognisedOnlyWhenThereIsARecommendation() {
        assertTrue(decision(1, recommendation = "Yes").isRecommended("yes"))
        assertFalse(decision(1, recommendation = "").isRecommended(""))
    }

    @Test
    fun theDraftStateSaysWhetherTheMessageHoldsTheLineAndWhetherItStillMatches() {
        val item = decision(1, pick = "yes")
        assertEquals(OpenItemDraftState.None, OpenItemDraftState.of(item, none))
        assertEquals(OpenItemDraftState.InMessage, OpenItemDraftState.of(item) { "yes" })
        assertEquals(OpenItemDraftState.Changed("no"), OpenItemDraftState.of(item) { "no" })
        assertEquals(
            OpenItemDraftState.None,
            OpenItemDraftState.of(item.copy(state = OpenItemState.Answered)) { "yes" },
        )
    }

    @Test
    fun addToMessageCountsThePickedItemsWithoutALine() {
        val items =
            listOf(decision(1, pick = "yes"), decision(2, pick = "no"), decision(3), suggestion(1, pick = "Do it"))
        assertEquals(AddToMessage.Add(3), AddToMessage.of(items, none, canWrite = true))
        assertEquals(AddToMessage.Disabled, AddToMessage.of(items, none, canWrite = false))
        assertEquals(AddToMessage.Disabled, AddToMessage.of(listOf(decision(3)), none, canWrite = true))
    }

    @Test
    fun addToMessageIsDoneWhenEveryPickIsInTheMessageAsItStands() {
        val picked = decision(1, pick = "yes")
        assertEquals(AddToMessage.InMessage, AddToMessage.of(listOf(picked), { "yes" }, canWrite = true))
        assertEquals(AddToMessage.Update, AddToMessage.of(listOf(picked), { "no" }, canWrite = true))
        assertTrue(AddToMessage.Update.isEnabled)
        assertFalse(AddToMessage.InMessage.isEnabled)
    }

    @Test
    fun applyingPicksRewritesALineWhereItStandsAndAppendsTheRestBelowTypedText() {
        val items = listOf(decision(1, pick = "no"), suggestion(2, pick = "Do it"), decision(3, pick = "two\nlines"))
        val draft = "Please look:\nD1: yes\nand then some words"
        assertEquals(
            "Please look:\nD1: no\nand then some words\nS2: Do it\nD3: two lines\n",
            AddToMessage.apply(items, draft),
        )
    }

    @Test
    fun theSummaryCountsOpenItemsOnly() {
        val summary =
            OpenItemSummary.of(
                listOf(
                    decision(1, pick = "yes", blocks = true),
                    decision(2, state = OpenItemState.Dismissed),
                    suggestion(1),
                    suggestion(2),
                ),
            )
        assertEquals(OpenItemSummary(decisions = 1, suggestions = 2, picked = 1, blocking = 1), summary)
        assertEquals(3, summary.open)
    }

    @Test
    fun theListGroupsBySourceWithQuestionsFirstAndNewestFirst() {
        val report = OpenItemReport("r1", "Garden report", "2026-11-22T08:00:00+00:00")
        val older = sessionOwner(SESSION_B).copy(lastActivityAt = "2026-11-18T08:00:00+00:00")
        val slot = OpenItemOwner(OpenItemOwnerKind.New)
        val groups =
            OpenItemGroup.of(
                listOf(
                    suggestion(3, sessionOwner(SESSION_B)),
                    decision(2, older),
                    decision(1, report = report),
                    decision(3),
                    suggestion(1),
                    decision(1, slot),
                    decision(2),
                ),
            )

        assertEquals("report:r1", groups.first().key)
        assertEquals("Garden report", groups.first().title)
        assertNull(groups.first { it.key == "slot" }.title)
        assertEquals(
            listOf(decision(2).id, decision(3).id, suggestion(1).id),
            groups.first { it.key == "session:$SESSION_A" }.items.map { it.id },
        )
    }

    @Test
    fun aSessionsListingKeepsTheLiveStateOfItsItemsAndAppendsWhatItLacks() {
        val listed = listOf(decision(1), decision(2, state = OpenItemState.Answered))
        val live = listOf(decision(1, pick = "yes"), decision(3), decision(1, sessionOwner(SESSION_B)))
        val merged = mergedSessionItems(listed, live, SESSION_A)
        assertEquals(listOf("yes", null, null), merged.map { it.pick })
        assertEquals(listOf(decision(1).id, decision(2).id, decision(3).id), merged.map { it.id })
    }

    @Test
    fun theOwnerOfAnItemSaysWhereItsLinesGoAndWhetherAComposerIsThere() {
        assertEquals(SESSION_A, sessionOwner().draftKey)
        assertEquals("new", OpenItemOwner(OpenItemOwnerKind.New).draftKey)
        assertNull(OpenItemOwner().draftKey)
        assertTrue(sessionOwner().hasLiveComposer)
        assertFalse(sessionOwner(state = "closed").hasLiveComposer)
        assertTrue(OpenItemOwner(OpenItemOwnerKind.New).hasLiveComposer)
        assertFalse(OpenItemOwner().hasLiveComposer)
    }

    @Test
    fun theTransferSheetOffersConversationsMostRecentFirstWithoutTheOwnerAndAReportsItemsDoNotMove() {
        fun session(
            id: String,
            title: String,
            at: String,
            kind: SessionKind? = SessionKind.Conversation,
        ) = Session(
            id = id,
            sessionType = "home",
            status = SessionStatus.Active,
            title = title,
            kind = kind,
            lastActivityAt = at,
        )
        val sessions =
            listOf(
                session("a", "Garden plan", "2026-11-20T09:00:00+00:00"),
                session("b", "Garden beds", "2026-11-21T09:00:00+00:00"),
                session("c", "Garden helper", "2026-11-22T09:00:00+00:00", SessionKind.Subagent),
                session("d", "Taxes", "2026-11-23T09:00:00+00:00"),
            )

        assertEquals(listOf("d", "b"), TransferCandidates.list(sessions, excluding = "a", query = "").map { it.id })
        val matching = TransferCandidates.list(sessions, excluding = "a", query = " GARDEN ")
        assertEquals(listOf("b"), matching.map { it.id })

        val report = OpenItemReport("r1", "Weekly")
        assertTrue(TransferCandidates.canMove(decision(1)))
        assertFalse(TransferCandidates.canMove(suggestion(2, report = report)))
    }
}
