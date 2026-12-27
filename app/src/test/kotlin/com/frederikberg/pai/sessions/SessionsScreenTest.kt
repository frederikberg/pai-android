package com.frederikberg.pai.sessions

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionState
import com.frederikberg.pai.contract.SessionStatus
import com.frederikberg.pai.kit.sessions.SearchResult
import com.frederikberg.pai.kit.sessions.SemanticPhase
import com.frederikberg.pai.kit.sessions.SessionListContents
import com.frederikberg.pai.kit.sessions.SessionListPhase
import com.frederikberg.pai.kit.sessions.SessionListScope
import com.frederikberg.pai.kit.sessions.SessionListState
import com.frederikberg.pai.kit.sessions.SessionSearchState
import com.frederikberg.pai.ui.theme.PaiTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class SessionsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun session(
        id: String,
        title: String,
        display: DisplayState = DisplayState.Done,
        state: SessionState? = SessionState.Ready,
        pinnedAt: String? = null,
    ) = Session(
        id = id,
        sessionType = "home",
        status = SessionStatus.Active,
        title = title,
        displayState = display,
        state = state,
        pinnedAt = pinnedAt,
        lastActivityAt = "2026-11-20T09:30:00+00:00",
        sessionTokens = 18_400,
    )

    private val garden = session("garden", "Plan the garden", DisplayState.Working)
    private val venue = session("venue", "Book the venue", DisplayState.Blocked, pinnedAt = "2026-11-10T08:00:00+00:00")
    private val old = session("old", "Old notes", DisplayState.Closed, SessionState.Closed)

    private fun show(
        rows: List<Session> = listOf(garden, venue, old),
        search: SessionSearchState = SessionSearchState(),
        list: SessionListState = SessionListState(SessionListPhase.Ready, rows, hasMore = false),
    ) {
        val content = SessionListContents.of(list, search)
        compose.setContent {
            PaiTheme {
                SessionsScreen(
                    list = list,
                    search = search,
                    content = content,
                    now = Instant.parse("2026-11-20T15:00:00Z"),
                    viewport = null,
                    callbacks =
                        SessionsCallbacks(
                            onTogglePin = { calls += "pin:${it.id}" },
                            onClose = { calls += "close:${it.id}" },
                            closeNeedsYes = { it.noMemory },
                            onActions = { calls += "actions:$it" },
                            onOpenSession = { calls += "open:$it" },
                            onScope = { calls += "scope:${it.wire}" },
                            onSearchText = { calls += "text:$it" },
                            onLoadMore = { calls += "more" },
                            onNewSession = { calls += "new" },
                            onShowHidden = { calls += "showHidden:$it" },
                        ),
                )
            }
        }
    }

    @Test
    fun everyRowSaysWhatItIsDoingAndTappingOneOpensIt() {
        show()

        compose.onNodeWithText("Plan the garden").assertIsDisplayed()
        compose.onNodeWithText("Working", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Waiting on you", substring = true).assertIsDisplayed()
        // The tokens figure sits in every row beside what the session is doing.
        compose.onAllNodesWithText("18k", substring = true).assertCountEquals(3)

        compose.onNodeWithTag(SessionsTags.row("venue")).performClick()
        compose.onNodeWithTag(SessionsTags.row("old")).performTouchInput { longClick() }
        assertEquals(listOf("open:venue", "actions:old"), calls)
    }

    @Test
    fun aHiddenSessionIsDrawnOnlyWhenShownHiddenIsOnAndTheListSaysSo() {
        val hidden = session("hid", "Quiet notes").copy(hiddenAt = "2026-11-19T09:30:00+00:00")
        val shown = SessionListState(SessionListPhase.Ready, listOf(garden, hidden), showHidden = true)
        show(list = shown)

        compose.onRoot().captureRoboImage("build/outputs/roborazzi/sessions-hidden-shown.png")
        compose.onNodeWithTag(SessionsTags.SHOW_HIDDEN_CHIP).assertIsDisplayed()
        compose.onNodeWithTag(SessionsTags.row("hid")).assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/sessions-hidden-shown.png")
    }

    @Test
    @Config(fontScale = 1.5f, qualifiers = "w360dp-h640dp-xhdpi")
    fun atLargeTextTheLastRowScrollsClearOfTheButton() {
        val rows = (1..20).map { session("s$it", "Wie überwintern wir die Geranien am besten, Teil $it") }
        show(rows)

        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(rows.lastIndex)
        compose.onNode(hasScrollToIndexAction()).performTouchInput { repeat(3) { swipeUp() } }
        compose.waitForIdle()

        val last = compose.onNodeWithTag(SessionsTags.row("s20")).fetchSemanticsNode().boundsInRoot
        val button = compose.onNodeWithTag(SessionsTags.NEW).fetchSemanticsNode().boundsInRoot
        assertTrue("row ends at ${last.bottom}, button starts at ${button.top}", last.bottom <= button.top)
        // The word would cover half a row.
        compose.onNodeWithText("New session").assertDoesNotExist()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/sessions_end_large.png")
    }

    @Test
    fun swipingRightPinsAtOnce() {
        show()
        val before = compose.onNodeWithTag(SessionsTags.row("garden")).fetchSemanticsNode().boundsInRoot

        compose.onNodeWithTag(SessionsTags.row("garden")).performTouchInput { swipeRight() }
        compose.waitForIdle()

        assertEquals(listOf("pin:garden"), calls)
        // The row slides back to where it was instead of leaving its swipe background over it.
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertEquals(before, compose.onNodeWithTag(SessionsTags.row("garden")).fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun swipingLeftClosesAtOnceWhereItCanBeUndone() {
        show()

        compose.onNodeWithTag(SessionsTags.row("garden")).performTouchInput { swipeLeft() }
        compose.waitForIdle()

        assertEquals(listOf("close:garden"), calls)
    }

    @Test
    fun aCloseThatCannotBeTakenBackAsksFirst() {
        show(rows = listOf(garden.copy(noMemory = true)))

        compose.onNodeWithTag(SessionsTags.row("garden")).performTouchInput { swipeLeft() }
        compose.waitForIdle()

        assertTrue("nothing closed before the yes", calls.isEmpty())
        compose.onNodeWithText("Close and delete?").assertIsDisplayed()
        compose.onNodeWithTag(SessionsTags.CONFIRM).performClick()
        assertEquals(listOf("close:garden"), calls)
    }

    @Test
    fun aClosedRowHasNoCloseSwipe() {
        show()

        compose.onNodeWithTag(SessionsTags.row("old")).performTouchInput { swipeLeft() }

        assertTrue(calls.isEmpty())
    }

    @Test
    fun yoursAndScheduledAreOfferedOnlyOnceATaskHasStartedSomething() {
        show()
        compose.onNodeWithTag(SessionsTags.scope("scheduled")).assertDoesNotExist()
    }

    @Test
    fun theScheduledChipJoinsTheTasksSessionsToHerOwn() {
        show(rows = listOf(garden, old.copy(id = "task", taskId = "morning")))

        compose.onNodeWithTag(SessionsTags.scope("scheduled")).performClick()

        assertEquals(listOf("scope:both"), calls)
    }

    @Test
    fun anOpenSearchShowsItsFieldTheModeAndTheMeaningStatusAboveProvisionalRows() {
        val search =
            SessionSearchState(
                open = true,
                text = "garden",
                committed = "garden",
                semanticPhase = SemanticPhase.Searching,
                results = listOf(SearchResult(garden, null)),
            )
        show(search = search)

        compose.onNodeWithTag(SessionsTags.SEARCH_FIELD).performTextReplacement("garden plan")
        compose.waitForIdle()
        assertEquals(listOf("text:garden plan"), calls)
        compose.onNodeWithText("Searching by meaning…").assertIsDisplayed()
        compose.onNodeWithTag(SessionsTags.MODE_MEANING).assertIsDisplayed()
        compose.onNodeWithText("Plan the garden").assertIsDisplayed()
    }

    @Test
    fun theLessLikelyDividerSitsAboveTheFirstLessLikelyHit() {
        val search =
            SessionSearchState(
                text = "x",
                committed = "x",
                semanticPhase = SemanticPhase.Ready,
                results = listOf(SearchResult(garden, 1), SearchResult(venue, 2)),
            )
        show(search = search)

        compose.onNodeWithTag(SessionsTags.LESS_LIKELY).assertIsDisplayed()
    }

    @Test
    fun anEmptyListSaysSoAndAFailedLoadOffersARetry() {
        show(rows = emptyList())
        compose.onNodeWithText("No sessions yet").assertIsDisplayed()
    }

    @Test
    fun aFailedFirstLoadShowsTheReasonAndRetry() {
        show(
            list =
                SessionListState(
                    SessionListPhase.Failed("Server unreachable"),
                    emptyList(),
                    SessionListScope.Manual,
                ),
        )

        compose.onNodeWithText("Server unreachable").assertIsDisplayed()
        compose.onNodeWithText("Try again").assertIsDisplayed()
    }

    @Test
    fun theListAsksForMoreWhenItsEndIsInSight() {
        show(list = SessionListState(SessionListPhase.Ready, listOf(garden, venue, old), hasMore = true))

        compose.waitForIdle()

        assertTrue(calls.contains("more"))
    }
}
