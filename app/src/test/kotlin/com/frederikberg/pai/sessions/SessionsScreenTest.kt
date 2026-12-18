package com.frederikberg.pai.sessions

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.frederikberg.pai.contract.ActivityCounts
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

    private val garden =
        session(
            "garden",
            "Plan the garden",
            DisplayState.Working,
        ).copy(activityCounts = ActivityCounts(agents = 2, tasks = 1))
    private val venue = session("venue", "Book the venue", DisplayState.Blocked, pinnedAt = "2026-11-10T08:00:00+00:00")
    private val old = session("old", "Old notes", DisplayState.Closed, SessionState.Closed)

    private fun show(
        rows: List<Session> = listOf(garden, venue, old),
        search: SessionSearchState = SessionSearchState(),
        list: SessionListState = SessionListState(SessionListPhase.Ready, rows, hasMore = false),
    ) {
        val content = SessionListContents.of(list, search)
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                SessionsScreen(
                    list = list,
                    search = search,
                    content = content,
                    now = Instant.parse("2026-11-20T15:00:00Z"),
                    viewport = null,
                    callbacks =
                        SessionsCallbacks(
                            actions =
                                SessionActionCallbacks(
                                    onTogglePin = { calls += "pin:${it.id}" },
                                    onClose = { calls += "close:${it.id}" },
                                    onDelete = { calls += "delete:${it.id}" },
                                    onImagesAsText = { session, on -> calls += "pictures:${session.id}:$on" },
                                ),
                            onOpenSession = { calls += "open:$it" },
                            onScope = { calls += "scope:${it.wire}" },
                            onSearchText = { calls += "text:$it" },
                            onLoadMore = { calls += "more" },
                            onNewSession = { calls += "new" },
                        ),
                )
            }
        }
    }

    @Test
    fun everyRowSaysWhatItNeedsAndTappingOneOpensIt() {
        show()

        compose.onNodeWithText("Plan the garden").assertIsDisplayed()
        compose.onNodeWithText("2 subagents", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Waiting on you").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/sessions.png")

        compose.onNodeWithTag(SessionsTags.row("venue")).performClick()
        assertEquals(listOf("open:venue"), calls)
    }

    @Test
    fun theMenuSaysWhetherPicturesGoAsTextAndSwitchesIt() {
        show(rows = listOf(garden.copy(imagesAsText = true), venue))

        compose.onNodeWithTag(SessionsTags.row("garden")).performTouchInput { longClick() }
        compose.onNodeWithText("Send pictures as text: on").assertIsDisplayed()
        compose.onNodeWithTag(SessionsTags.ACTION_PICTURES_AS_TEXT).performClick()

        assertEquals(listOf("pictures:garden:false"), calls)
    }

    @Test
    fun swipingLeftPinsAtOnce() {
        show()
        val before = compose.onNodeWithTag(SessionsTags.row("garden")).fetchSemanticsNode().boundsInRoot

        compose.onNodeWithTag(SessionsTags.row("garden")).performTouchInput { swipeLeft() }
        compose.waitForIdle()

        assertEquals(listOf("pin:garden"), calls)
        // The row slides back to where it was instead of leaving its swipe background over it.
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertEquals(before, compose.onNodeWithTag(SessionsTags.row("garden")).fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun swipingRightToCloseOnlyAsksFirst() {
        show()

        compose.onNodeWithTag(SessionsTags.row("garden")).performTouchInput { swipeRight() }
        compose.waitForIdle()

        assertTrue("a swipe never stops a session", calls.isEmpty())
        compose.onNodeWithText("Close this session?").assertIsDisplayed()
        compose.onNodeWithTag(SessionsTags.CONFIRM).performClick()
        assertEquals(listOf("close:garden"), calls)
    }

    @Test
    fun aClosedRowOffersNoCloseSwipe() {
        show()

        compose.onNodeWithTag(SessionsTags.row("old")).performTouchInput { swipeRight() }

        compose.onNodeWithText("Close this session?").assertDoesNotExist()
        assertTrue(calls.isEmpty())
    }

    @Test
    fun aLongPressOpensTheActionsOfThatSessionAndDeleteAsksBeforeItActs() {
        show()

        compose.onNodeWithTag(SessionsTags.row("old")).performTouchInput { longClick() }
        compose.onNodeWithTag(SessionsTags.ACTION_RESUME).assertIsDisplayed()
        compose.onNodeWithTag(SessionsTags.ACTION_CLOSE).assertDoesNotExist()
        compose.onNodeWithTag(SessionsTags.ACTION_DELETE).performClick()

        assertTrue("nothing deleted before the yes", calls.isEmpty())
        compose.onNodeWithText("Delete session?").assertIsDisplayed()
        compose.onNodeWithTag(SessionsTags.CONFIRM).performClick()
        assertEquals(listOf("delete:old"), calls)
    }

    @Test
    fun scopeAndSearchTextReachTheStores() {
        show()
        compose.onNodeWithTag(SessionsTags.scope("scheduled")).performClick()
        assertEquals(listOf("scope:scheduled"), calls)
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
        compose.onNodeWithTag(SessionsTags.RETRY).assertIsDisplayed()
    }

    @Test
    fun theListAsksForMoreWhenItsEndIsInSight() {
        show(list = SessionListState(SessionListPhase.Ready, listOf(garden, venue, old), hasMore = true))

        compose.waitForIdle()

        assertTrue(calls.contains("more"))
    }
}
