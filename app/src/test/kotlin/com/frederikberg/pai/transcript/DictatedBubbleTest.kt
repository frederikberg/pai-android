package com.frederikberg.pai.transcript

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.Message
import com.frederikberg.pai.contract.MessageType
import com.frederikberg.pai.ui.markdown.LocalSearchWords
import com.frederikberg.pai.ui.recordScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The person's own message with dictation markers, drawn as microphone signs in the sent bubble. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class DictatedBubbleTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val at = "2026-11-20T17:00:00+00:00"

    private fun userMessage(
        id: Long,
        content: String,
    ) = Message(id, "s1", MessageType.User, timestamp = at, content = content)

    @Composable
    private fun Conversation(
        messages: List<Message>,
        words: List<String> = emptyList(),
    ) {
        val rows = ConversationParts.rows(messages)
        CompositionLocalProvider(LocalSearchWords provides words) {
            TranscriptScreen(
                title = "Dictated words",
                state = ConversationParts.state(rows),
                header = ConversationParts.header(DisplayState.Done),
                moved = null,
                delivery = null,
                listState = rememberLazyListState(),
                list = ConversationParts.list(),
                rows = ConversationParts.rowContext(),
                actions = ConversationParts.actions(),
                slots = TranscriptSlots(),
                turnBegan = null,
                month = null,
            )
        }
    }

    @Test
    fun aMessageWithOneMarker() =
        compose.recordScreen(
            "dictated-one",
            prepare = { onNodeWithTag(TranscriptListTags.LIST).performScrollToIndex(0) },
        ) {
            Conversation(listOf(userMessage(1, "stt-rec: hello world, this was spoken")))
        }

    @Test
    fun aMessageWithTwoMarkers() =
        compose.recordScreen(
            "dictated-two",
            prepare = { onNodeWithTag(TranscriptListTags.LIST).performScrollToIndex(0) },
        ) {
            Conversation(listOf(userMessage(1, "stt-rec: foo stt-rec: bar")))
        }

    @Test
    fun aMarkerInTheMiddleOfAWordStaysText() =
        compose.recordScreen(
            "dictated-midword",
            prepare = { onNodeWithTag(TranscriptListTags.LIST).performScrollToIndex(0) },
        ) {
            Conversation(listOf(userMessage(1, "afstt-rec: not a marker")))
        }

    @Test
    fun aMarkerInsideACodeBlockStaysText() =
        compose.recordScreen(
            "dictated-code",
            prepare = { onNodeWithTag(TranscriptListTags.LIST).performScrollToIndex(0) },
        ) {
            Conversation(listOf(userMessage(1, "before\n```\nstt-rec: code\n```\nafter")))
        }

    @Test
    fun aSearchMarkLandsAfterTheMarker() =
        compose.recordScreen(
            "dictated-search",
            prepare = { onNodeWithTag(TranscriptListTags.LIST).performScrollToIndex(0) },
        ) {
            Conversation(
                listOf(userMessage(1, "stt-rec: hello world")),
                words = listOf("hello"),
            )
        }
}
