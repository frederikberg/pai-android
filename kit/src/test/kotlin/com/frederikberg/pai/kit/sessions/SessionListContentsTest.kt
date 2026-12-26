package com.frederikberg.pai.kit.sessions

import com.frederikberg.pai.contract.DisplayState
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class SessionListContentsTest {
    private val manual = session("manual", activity = "2026-11-03T00:00:00+00:00")
    private val scheduled = session("scheduled", activity = "2026-11-02T00:00:00+00:00", taskId = "digest")
    private val closed = session("closed", activity = "2026-11-01T00:00:00+00:00", display = null)

    private fun list(
        scope: SessionListScope = SessionListScope.Manual,
        hideClosed: Boolean = false,
        rows: List<com.frederikberg.pai.contract.Session> = listOf(manual, scheduled, closed),
        hasMore: Boolean = false,
        showHidden: Boolean = false,
    ) = SessionListState(SessionListPhase.Ready, rows, scope, hideClosed, showHidden = showHidden, hasMore = hasMore)

    private fun ids(content: SessionListContent) = content.items.map { it.id }

    @Test
    fun theThreeScopesAreExclusiveViewsOfTheSameSessions() {
        fun of(scope: SessionListScope) = ids(SessionListContents.of(list(scope), SessionSearchState()))

        assertEquals(listOf("manual", "closed"), of(SessionListScope.Manual))
        assertEquals(listOf("scheduled"), of(SessionListScope.Scheduled))
        assertEquals(listOf("manual", "scheduled", "closed"), of(SessionListScope.Both))
    }

    @Test
    fun hideClosedNarrowsTheListAndTheSearchResultsAlike() {
        val hits = listOf(SearchResult(closed, null), SearchResult(manual, null))
        val search = SessionSearchState(committed = "x", text = "x", results = hits)

        assertEquals(listOf("manual"), ids(SessionListContents.of(list(hideClosed = true), SessionSearchState())))
        assertEquals(listOf("manual"), ids(SessionListContents.of(list(hideClosed = true), search)))
        assertEquals(listOf("closed", "manual"), ids(SessionListContents.of(list(), search)))
    }

    @Test
    fun aSubagentThatSlippedIntoTheSourceIsNeverARow() {
        val sub = session("sub", kind = com.frederikberg.pai.contract.SessionKind.Subagent)

        val content = SessionListContents.of(list(rows = listOf(manual, sub)), SessionSearchState())

        assertEquals(listOf("manual"), ids(content))
    }

    @Test
    fun aTieredResultKeepsTheServersOrderAndMarksTheFirstLessLikelyRow() {
        val pinned = session("pinned", pinnedAt = "2026-11-01T00:00:00+00:00")
        val search =
            SessionSearchState(
                text = "x",
                committed = "x",
                semanticPhase = SemanticPhase.Ready,
                results = listOf(SearchResult(manual, 1), SearchResult(pinned, 2), SearchResult(closed, 2)),
            )

        val content = SessionListContents.of(list(), search)

        assertEquals(listOf("manual", "pinned", "closed"), ids(content))
        assertEquals(listOf(false, true, false), content.items.map { it.startsLessLikely })
    }

    @Test
    fun anIdQueryNarrowsWhatIsLoadedAndNeverAsksForMore() {
        val search = SessionSearchState(text = "scheduled")
        val withId = session("1f3a9c20-7b11")
        val content =
            SessionListContents.of(
                list(rows = listOf(manual, withId), hasMore = true),
                SessionSearchState(text = "1f3a9c20-7b"),
            )

        assertEquals(listOf("1f3a9c20-7b11"), ids(content))
        assertEquals(false, content.hasMore)
        val plain = SessionListContents.of(list(rows = listOf(manual)), search)
        assertEquals("plain words are not an id", listOf("manual"), ids(plain))
    }

    @Test
    fun emptinessTellsNoSessionsYetFromNothingMatching() {
        val none = SessionSearchState()
        assertEquals(ListEmpty.NoSessionsYet, SessionListContents.of(list(rows = emptyList()), none).empty)
        val hidden = list(SessionListScope.Scheduled, rows = listOf(manual))
        val hiddenEmpty = SessionListContents.of(hidden, none).empty
        assertEquals("rows exist but the view hides them", ListEmpty.NoMatchingSessions, hiddenEmpty)
        assertEquals(ListEmpty.Loading, SessionListContents.of(SessionListState(), none).empty)
        val searching = SessionSearchState(text = "x", committed = "x", semanticPhase = SemanticPhase.Searching)
        assertEquals(ListEmpty.SearchingByMeaning, SessionListContents.of(list(), searching).empty)
    }

    @Test
    fun aLiveRowsDotIsTheServersEvenWhenItIsPinned() {
        val pinned = manual.copy(pinnedAt = "2026-11-01T00:00:00+00:00", displayState = DisplayState.Blocked)

        val item = SessionListContents.of(list(rows = listOf(pinned)), SessionSearchState()).items.single()

        assertEquals(DisplayState.Blocked, item.session.displayState)
    }

    @Test
    fun theListIsHeadedByWhatWaitsThenPinnedTodayAndEarlier() {
        fun at(
            id: String,
            activity: String,
            pinnedAt: String? = null,
        ) = session(id, activity = activity, pinnedAt = pinnedAt)
        val rows =
            listOf(
                at("asks", "2026-11-02T09:00:00+00:00"),
                at("pin", "2026-11-20T09:00:00+00:00", pinnedAt = "2026-11-01T00:00:00+00:00"),
                at("today", "2026-11-20T08:00:00+00:00"),
                at("older", "2026-11-19T08:00:00+00:00"),
                // Active just now, and still held below until the list is quiet.
                at("held", "2026-11-20T10:00:00+00:00"),
            )
        val places = mapOf("asks" to SessionPlace.Waiting, "pin" to SessionPlace.Pinned)
        val today = Instant.parse("2026-11-20T00:00:00Z")

        fun heads(search: SessionSearchState) =
            SessionListContents
                .of(list(rows = rows).copy(places = places), search, today)
                .items
                .mapNotNull { item -> item.startsGroup?.let { item.id to it } }

        assertEquals(
            listOf(
                "asks" to SessionGroup.Waiting,
                "pin" to SessionGroup.Pinned,
                "today" to SessionGroup.Today,
                "older" to SessionGroup.Earlier,
            ),
            heads(SessionSearchState()),
        )
        assertEquals(
            "a search has its own order",
            emptyList<Any>(),
            heads(SessionSearchState(text = "x", committed = "x")),
        )
    }

    @Test
    fun aHiddenSessionLeavesTheListUntilAskedForAndASearchFindsItAnyway() {
        val hidden = manual.copy(id = "hidden", hiddenAt = "2026-11-04T00:00:00+00:00")
        val rows = listOf(manual, hidden)
        val search = SessionSearchState(committed = "x", text = "x", results = listOf(SearchResult(hidden, null)))

        assertEquals(listOf("manual"), ids(SessionListContents.of(list(rows = rows), SessionSearchState())))
        assertEquals(
            listOf("manual", "hidden"),
            ids(SessionListContents.of(list(rows = rows, showHidden = true), SessionSearchState())),
        )
        assertEquals(listOf("hidden"), ids(SessionListContents.of(list(rows = rows), search)))
    }
}
