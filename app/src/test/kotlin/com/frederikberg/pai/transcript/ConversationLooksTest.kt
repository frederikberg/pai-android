package com.frederikberg.pai.transcript

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import com.frederikberg.pai.contract.Blocker
import com.frederikberg.pai.contract.BlockerKind
import com.frederikberg.pai.contract.BlockerOption
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.Message
import com.frederikberg.pai.contract.MessageType
import com.frederikberg.pai.contract.SessionState
import com.frederikberg.pai.contract.ToolCall
import com.frederikberg.pai.contract.ToolResult
import com.frederikberg.pai.contract.UsagePaceLevel
import com.frederikberg.pai.kit.composer.PendingState
import com.frederikberg.pai.kit.transcript.Bounded
import com.frederikberg.pai.kit.transcript.CardKind
import com.frederikberg.pai.kit.transcript.DeliveryProblem
import com.frederikberg.pai.kit.transcript.FullText
import com.frederikberg.pai.kit.transcript.TranscriptRow
import com.frederikberg.pai.kit.transcript.TranscriptSearch
import com.frederikberg.pai.kit.transcript.TranscriptState
import com.frederikberg.pai.ui.markdown.LocalSearchWords
import com.frederikberg.pai.ui.recordScreen
import com.frederikberg.pai.usage.MonthSays
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

/** The conversation in pictures: every kind of row, its sheets and the screens beside it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ConversationLooksTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val at = "2026-11-20T17:00:00+00:00"

    private fun call(
        id: Long,
        tool: String,
        key: String,
        value: String,
        thinking: String? = null,
    ) = Message(
        id,
        "s1",
        MessageType.Assistant,
        timestamp = at,
        thinking = thinking,
        toolCalls = listOf(ToolCall("c$id", tool, buildJsonObject { put(key, JsonPrimitive(value)) })),
    )

    private fun result(
        id: Long,
        callId: String,
        tool: String,
        text: String,
        error: Boolean = false,
    ) = Message(
        id,
        "s1",
        MessageType.ToolResult,
        timestamp = at,
        toolResult = ToolResult(callId, tool, text, isError = error),
    )

    private val recipe =
        listOf(
            Message(
                1,
                "s1",
                MessageType.User,
                timestamp = at,
                content = "Welche Gewürze kann man nehmen, um eine Fleisch-Gewürzmischung zu ersetzen?",
            ),
            call(
                2,
                "WebSearch",
                "query",
                "Gewürzmischung Braten vegan Ersatz",
                thinking =
                    "I'm thinking of a basic general blend with paprika, smoked paprika, garlic and marjoram. She " +
                        "asked in German and cooks vegan, so I should name the amounts for 500 g and say what each " +
                        "spice is for.",
            ),
            result(3, "c2", "WebSearch", "Chefkoch: Gewürze für den Braten\nEatSmarter: Vegan würzen"),
            call(4, "WebFetch", "url", "https://www.chefkoch.de/magazin/gewuerze-braten"),
            result(5, "c4", "WebFetch", "Paprika, Majoran, Kümmel."),
            call(6, "WebFetch", "url", "https://example.com/weg"),
            result(7, "c6", "WebFetch", "Page not found (404)", error = true),
            Message(
                8,
                "s1",
                MessageType.Assistant,
                timestamp = at,
                content =
                    """
                    Das kannst du ganz einfach selbst mischen 😊 Diese Grundmischung passt zu fast allem, auch zu veganem Hack, Seitan oder Tofu.

                    ## Grundmischung (für ca. 500 g)

                    | Gewürz | Menge | Wofür |
                    |---|---|---|
                    | Paprika edelsüß | 2 TL | Farbe und Süße |
                    | Geräuchertes Paprikapulver | 1 TL | „Grill“-Geschmack |
                    | Knoblauchpulver | ½ TL | Würze |
                    | Majoran oder Thymian | ½ TL | klassische Bratennote |

                    Dazu 1 TL Salz und ½ TL Pfeffer. **Für Braten und Gulasch** passt noch etwas Kümmel.
                    """.trimIndent(),
            ),
            Message(9, "s1", MessageType.System, subtype = "duration", timestamp = at, content = "19.3s"),
        )

    @Composable
    private fun Conversation(
        rows: List<TranscriptRow>,
        state: TranscriptState = ConversationParts.state(rows),
        display: DisplayState = DisplayState.Done,
        blocked: Boolean = false,
        failed: Boolean = blocked,
        marked: Long? = null,
        words: List<String> = emptyList(),
        ultrafast: Boolean = false,
        month: MonthSays? = null,
    ) = CompositionLocalProvider(LocalSearchWords provides words) {
        val header = ConversationParts.header(display).copy(ultrafast = ultrafast)
        TranscriptScreen(
            title = "Gewürze für veganen Braten",
            state = state,
            header =
                if (blocked) {
                    header.copy(
                        state = SessionState.Blocked,
                        blocker =
                            Blocker(
                                BlockerKind.PermissionPrompt,
                                "Darf ich die Fotos in Ordner verschieben?",
                                listOf(BlockerOption("1", "Ja"), BlockerOption("2", "Nein")),
                            ),
                    )
                } else {
                    header
                },
            moved = null,
            delivery =
                DeliveryProblem("The session did not start.", retries = false, text = "Und für Gulasch?")
                    .takeIf { failed },
            listState = rememberLazyListState(),
            list = ConversationParts.list(),
            rows = ConversationParts.rowContext(running = display == DisplayState.Working, marked = marked),
            actions = ConversationParts.actions(),
            slots = TranscriptSlots(),
            turnBegan = Instant.now().minusSeconds(12),
            month = month,
        )
    }

    @Test
    fun theBarSaysThatAChatIsUltraFast() =
        compose.recordScreen("conversation_ultrafast") {
            Conversation(ConversationParts.rows(recipe), ultrafast = true)
        }

    @Test
    fun theBarSaysWhatTheMonthSaysInTheMarksPlace() =
        compose.recordScreen("conversation_ultrafast_month") {
            Conversation(
                ConversationParts.rows(recipe),
                ultrafast = true,
                month = MonthSays("Ultra-fast: 84% used this month", UsagePaceLevel.SlightlyOver),
            )
        }

    @Test
    fun anAnswerWithATable() =
        compose.recordScreen(
            "conversation",
            prepare = { onNodeWithTag(TranscriptListTags.LIST).performScrollToIndex(0) },
        ) {
            Conversation(ConversationParts.rows(recipe))
        }

    @Test
    fun everyKindOfRow() {
        val rows = ConversationParts.rows(ConversationParts.trip)
        listOf(0, 3, 5, 9, 13).forEach { index ->
            compose.recordScreen(
                "conversation_rows_$index",
                prepare = { onNodeWithTag(TranscriptListTags.LIST).performScrollToIndex(index) },
            ) { Conversation(rows) }
        }
    }

    @Test
    fun sendsOnTheirWayAndATurnStillRunning() {
        val text = Bounded("Und wie lange muss der Braten in den Ofen?", false)
        val rows =
            ConversationParts.rows(recipe.take(3)) +
                listOf(
                    TranscriptRow.Pending("o1", text, false, "1", PendingState.Sending, true),
                    TranscriptRow.Pending("o2", text, false, "2", PendingState.Failed, true, 2),
                    TranscriptRow.Pending("p3", text, held = true),
                )
        compose.recordScreen("conversation_pending") { Conversation(rows, display = DisplayState.Working) }
    }

    @Test
    fun whatPaiIsDoingWhileItDoesIt() {
        listOf("thinking" to 0, "searching" to 2, "reading" to 4).forEach { (name, messages) ->
            val said = if (messages == 0) listOf(recipe[0], recipe[1].copy(toolCalls = null)) else recipe.take(messages)
            compose.recordScreen("conversation_$name") {
                Conversation(ConversationParts.rows(said), display = DisplayState.Working)
            }
        }
    }

    @Test
    fun aQuestionByItself() =
        compose.recordScreen("conversation_asks") {
            Conversation(ConversationParts.rows(recipe), display = DisplayState.Blocked, blocked = true, failed = false)
        }

    @Test
    fun whatKeepsTheSessionFromGoingOn() =
        compose.recordScreen(
            "conversation_banners",
            prepare = { onNodeWithTag(SessionBannerTags.option("1")).performScrollTo().performClick() },
        ) { Conversation(ConversationParts.rows(recipe), display = DisplayState.Blocked, blocked = true) }

    @Test
    fun aSearchMarksTheWords() {
        val rows = ConversationParts.rows(recipe)
        val search = TranscriptSearch(open = true, query = "gewürz", hits = listOf(1, 8), current = 0, total = 2)
        compose.recordScreen(
            "conversation_search",
            prepare = { onNodeWithTag(TranscriptListTags.LIST).performScrollToIndex(0) },
        ) {
            Conversation(
                rows,
                ConversationParts.state(rows).copy(search = search, following = false, newCount = 3),
                marked = 1,
                words = listOf("gewürz"),
            )
        }
    }

    @Test
    fun theMenuOfAnAnswer() =
        compose.recordScreen("conversation_press", prepare = {
            onNodeWithTag(TranscriptListTags.LIST).performScrollToIndex(0)
            onNodeWithTag(TranscriptRowTags.PROSE).performTouchInput { longClick(center.copy(y = 60f)) }
        }) { Conversation(ConversationParts.rows(recipe)) }

    private val sheet = BodyActions({}, {}, {})

    @Test
    fun whatPaiDid() {
        val run = ConversationParts.rows(recipe).filterIsInstance<TranscriptRow.Activity>().single()
        compose.recordScreen(
            "activity",
            prepare = { onNodeWithTag(ActivityTags.step(run.steps.first().key)).performClick() },
        ) { ActivitySheet(listOf(run), run.key, false, sheet) {} }
    }

    @Test
    fun aChangedFile() {
        val run =
            ConversationParts.rows(ConversationParts.trip).filterIsInstance<TranscriptRow.Activity>().first {
                it.steps.any { s ->
                    s.added >
                        0
                }
            }
        compose.recordScreen(
            "activity_change",
            prepare = { onNodeWithTag(ActivityTags.step(run.steps.first { it.added > 0 }.key)).performClick() },
        ) { ActivitySheet(listOf(run), run.key, false, sheet) {} }
    }

    @Test
    fun aHelpersReport() {
        val rows = ConversationParts.rows(ConversationParts.trip)
        val report = rows.filterIsInstance<TranscriptRow.Card>().first { it.kind == CardKind.AgentReport }
        compose.recordScreen("card_report") { CardSheet(report, sheet, {}) {} }
    }

    @Test
    fun goingOnFromAMessage() =
        compose.recordScreen("fork") { ForkSheet(true, null, null, false, {}, {}, {}, {}, {}) }

    @Test
    fun aTextAndATableOnTheirOwn() {
        val answer = ConversationParts.trip.first { it.content?.contains("| Verbindung") == true }
        val source = ConversationParts.rowContext().source
        val full = FullText.of(answer, "m${answer.id}:prose")!!
        compose.recordScreen("full_text") { FullTextScreen(Reading.Ready(full), "s1", source, {}, {}, {}) }
        val table = FullText.tables(answer, "m${answer.id}:prose").single()
        compose.recordScreen("table_viewer") { TableScreen(Reading.Ready(table), {}, {}) }
    }
}
