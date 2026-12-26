package com.frederikberg.pai.transcript

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import com.frederikberg.pai.kit.transcript.FollowLatch
import com.frederikberg.pai.kit.transcript.Landing
import com.frederikberg.pai.kit.transcript.LandingTarget
import com.frederikberg.pai.kit.transcript.TranscriptPhase
import com.frederikberg.pai.kit.transcript.TranscriptRow
import com.frederikberg.pai.kit.transcript.TranscriptState
import com.frederikberg.pai.ui.theme.PaiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Whether the list lets go of the live edge for every way a reader moves it: the accessibility
 * scroll action and the mouse wheel (a drag is covered by the flow test). A row that arrives afterwards must leave the reader where they are.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class TranscriptFollowTest {
    @get:Rule
    val compose = createComposeRule()

    private val fixtureRows = ConversationParts.rows(ConversationParts.trip)

    private val latch = FollowLatch()
    private lateinit var listState: LazyListState
    private var state by mutableStateOf(TranscriptState())

    private fun open(
        target: LandingTarget = LandingTarget.End,
        rowKey: String? = null,
    ) {
        if (target != LandingTarget.End) latch.restoredAwayFromEnd()
        state =
            TranscriptState(
                phase = TranscriptPhase.Ready,
                rows = fixtureRows,
                landing = Landing(target, rowKey, 1),
                following = latch.following,
            )
        val callbacks =
            ListCallbacks(
                readerBeganMoving = latch::readerBeganMoving,
                readerStoppedMoving = latch::readerStoppedMoving,
                appWillScroll = latch::appWillScroll,
                scrolled = { atEnd -> if (latch.sample(atEnd)) state = state.copy(following = latch.following) },
                reportPosition = { _, _ -> },
                landed = {},
                loadOlder = {},
                loadNewer = {},
            )
        val context = ConversationParts.rowContext()
        listState = LazyListState(initialIndex(state, state.landing!!))
        compose.setContent {
            PaiTheme {
                TranscriptList(state, listState, callbacks, context)
            }
        }
        compose.waitForIdle()
    }

    /** Rows arrive at the end while the reader is wherever they went. */
    private fun rowsArrive() {
        val template = fixtureRows.filterIsInstance<TranscriptRow.Bubble>().first()
        state = state.copy(rows = state.rows + (1..3).map { template.copy(key = "m90$it:text") })
        compose.waitForIdle()
    }

    private fun assertReaderStays(scrollAway: () -> Unit) {
        open()
        assertFalse("the list opens at its end", listState.canScrollForward)
        scrollAway()
        compose.waitForIdle()
        assertTrue("the reader scrolled away", listState.canScrollForward)
        val place = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        rowsArrive()
        assertEquals(place, listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset)
        assertFalse(latch.following)
    }

    @Test
    fun theAccessibilityScrollActionAwayFromTheEndHoldsThePlaceWhenRowsArrive() =
        assertReaderStays {
            compose.onNodeWithTag(TranscriptListTags.LIST).performSemanticsAction(SemanticsActions.ScrollBy) {
                it(0f, -600f)
            }
        }

    @Test
    fun theMouseWheelAwayFromTheEndHoldsThePlaceWhenRowsArrive() =
        assertReaderStays {
            compose.onNodeWithTag(TranscriptListTags.LIST).performMouseInput { scroll(-5f) }
        }

    @Test
    fun aRowArrivingAtTheEndIsFollowedWhileTheReaderHasNotMoved() {
        open()
        val before = state.rows.size
        rowsArrive()
        assertTrue(state.rows.size > before)
        assertFalse(listState.canScrollForward)
        assertTrue(latch.following)
    }

    @Test
    fun theRowLandedOnStaysPutWhileWhatStandsAboveItGrows() {
        val bubbles = fixtureRows.withIndex().filter { it.value is TranscriptRow.Bubble }
        val (index, target) = bubbles[bubbles.size / 2]
        open(LandingTarget.Target(TranscriptRow.messageIdOf(target.key)!!), target.key)
        val before = topOf(target.key)

        // The row above takes its height late, as a card does once it has been read.
        val above = index - 1
        val taller = fixtureRows.filterIsInstance<TranscriptRow.Bubble>().maxBy { it.text.shown.length }
        val grown = taller.copy(key = state.rows[above].key)
        state = state.copy(rows = state.rows.toMutableList().also { it[above] = grown })
        compose.waitForIdle()

        assertEquals(before, topOf(target.key))
        assertFalse(latch.following)
    }

    private fun topOf(key: String): Int =
        listState.layoutInfo.visibleItemsInfo
            .first { it.key == key }
            .offset
}
