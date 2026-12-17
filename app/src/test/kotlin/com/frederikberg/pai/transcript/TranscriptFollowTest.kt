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
import com.frederikberg.pai.attachments.AttachmentSource
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.Message
import com.frederikberg.pai.kit.fixtures.TranscriptFixtures
import com.frederikberg.pai.kit.net.RawBody
import com.frederikberg.pai.kit.transcript.FollowLatch
import com.frederikberg.pai.kit.transcript.Landing
import com.frederikberg.pai.kit.transcript.LandingTarget
import com.frederikberg.pai.kit.transcript.MessageRouting
import com.frederikberg.pai.kit.transcript.TimeLabels
import com.frederikberg.pai.kit.transcript.TranscriptPhase
import com.frederikberg.pai.kit.transcript.TranscriptRow
import com.frederikberg.pai.kit.transcript.TranscriptState
import com.frederikberg.pai.ui.theme.PaiTheme
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneOffset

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

    private val fixtureRows =
        ContractJson
            .decodeFromString(
                ListSerializer(Message.serializer()),
                TranscriptFixtures.patterns.getValue("GET /api/session/{id}/messages"),
            ).flatMap { MessageRouting.rows(it, TimeLabels(ZoneOffset.UTC)) }

    private val latch = FollowLatch()
    private lateinit var listState: LazyListState
    private var state by mutableStateOf(TranscriptState())

    private fun open() {
        state =
            TranscriptState(
                phase = TranscriptPhase.Ready,
                rows = fixtureRows,
                landing = Landing(LandingTarget.End, null, 1),
            )
        val source = AttachmentSource { RawBody(ByteArray(0), "image/png", null) }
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
        val context =
            RowContext("s1", emptySet(), null, source, {}, {}, { _, _ -> }, {}, null, {}, { _, _ -> }, {})
        listState = LazyListState(initialIndex(state, state.landing!!))
        compose.setContent {
            PaiTheme(dynamicColor = false) {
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
}
