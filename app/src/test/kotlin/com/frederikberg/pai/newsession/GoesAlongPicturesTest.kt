package com.frederikberg.pai.newsession

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import com.frederikberg.pai.composer.ComposerActions
import com.frederikberg.pai.composer.ComposerBar
import com.frederikberg.pai.composer.ComposerView
import com.frederikberg.pai.contract.SessionType
import com.frederikberg.pai.kit.composer.NewSessionRules
import com.frederikberg.pai.kit.drafts.DraftEntry
import com.frederikberg.pai.kit.openitems.AddToMessage
import com.frederikberg.pai.kit.reports.ReportOwnerState
import com.frederikberg.pai.reports.ReportOwnerBarContent
import com.frederikberg.pai.reports.ReportViewerCallbacks
import com.frederikberg.pai.reports.ReportViewerHeader
import com.frederikberg.pai.reports.ReportViewerScreen
import com.frederikberg.pai.ui.theme.PaiTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What goes along and the bar under a report, on a narrow phone in both modes and with large text. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class GoesAlongPicturesTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private fun record(
        name: String,
        content: @Composable () -> Unit,
    ) = listOf("light" to 1f, "dark" to 1f, "large" to 1.5f).forEach { (look, scale) ->
        RuntimeEnvironment.setQualifiers("w360dp-h780dp-${if (look == "dark") "night" else "notnight"}-xhdpi")
        RuntimeEnvironment.setFontScale(scale)
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.enableEdgeToEdge()
                activity.setContent { PaiTheme(darkTheme = look == "dark", content = content) }
            }
            compose.waitForIdle()
            captureScreenRoboImage("build/outputs/roborazzi/goes-along-$name-$look.png")
        }
    }

    @Composable
    private fun Composer(
        text: String,
        placeholder: String = "Message PAI…",
    ) = ComposerBar(
        TextFieldState(text),
        ComposerView(canSend = text.isNotEmpty()),
        ComposerActions(),
        placeholder = placeholder,
    )

    private val report = GoesAlongRow.Report("r", "Der Garten vor dem Frühling: was jetzt dran ist", 5, 2)
    private val rows =
        listOf(
            report,
            GoesAlongRow.Question("q", "Buch für Lena oder das Puzzle?", from = "Gift ideas"),
            GoesAlongRow.Report("s", "Drei Unterkünfte bei Bozen im Vergleich", suggestions = 1),
        )

    private fun newSession(
        name: String,
        along: List<GoesAlongRow>,
        text: String,
        add: AddToMessage = AddToMessage.Disabled,
    ) = record(name) {
        val types = listOf(SessionType("ns-anja", "Anja", "home"), SessionType("ultrafast", "Ultra-fast", "bolt"))
        NewSessionScreen(
            state =
                NewSessionState(
                    pickers = NewSessionRules.pickers(DraftEntry(sessionType = "ns-anja"), types, null, false),
                    goesAlong = along,
                    addPicks = add,
                ),
            onBack = {},
            onType = {},
            onModel = {},
            onThinking = {},
            onNoMemory = {},
            onPickFolder = {},
            usageBadge = {},
            composer = { Composer(text) },
        )
    }

    @Test
    fun nothingGoesAlong() = newSession("0", emptyList(), "")

    @Test
    fun oneThingGoesAlong() =
        newSession(
            "1",
            listOf(report),
            "D1: South bed\nD2: Yes\nand mind the frost",
            AddToMessage.InMessage,
        )

    @Test
    fun threeThingsGoAlong() = newSession("3", rows, "Was davon zuerst?", AddToMessage.Add(1))

    private fun bar(
        name: String,
        state: ReportOwnerState,
        others: Int = 0,
        without: Boolean = false,
        starting: Boolean = false,
        text: String = "",
        closed: Boolean = false,
        owner: String = "Plan the garden",
    ) = record("bar-$name") {
        ReportViewerScreen(
            ReportViewerHeader("Session", "Der Garten vor dem Frühling"),
            null,
            ReportViewerCallbacks({}, {}, {}, {}, {}, {}, {}),
            page = { Text("  the page") },
            bar = {
                ReportOwnerBarContent(
                    state = state,
                    ownerTitle = owner,
                    sent = false,
                    resumable = closed,
                    resuming = false,
                    addToMessage = if (state == ReportOwnerState.Closed) AddToMessage.Disabled else AddToMessage.Add(2),
                    onOpenSession = {},
                    onNewSession = {},
                    onAddToMessage = {},
                    onResume = {},
                    onMove = {},
                    others = others,
                    without = without,
                    starting = starting,
                    note = "This session is closed. Send your 2 answers to a new one, or resume it.".takeIf { closed },
                    below = {
                        if (closed) {
                            // A closed session has no message box.
                        } else if (state != ReportOwnerState.Live) {
                            Composer(text, "Ask about this report…")
                        } else {
                            Composer(text)
                        }
                    },
                )
            },
        )
    }

    @Test
    fun inNoSession() = bar("none", ReportOwnerState.Nobody)

    @Test
    fun takenOffWithText() = bar("without", ReportOwnerState.Nobody, without = true, text = "Ist das noch richtig?")

    @Test
    fun joined() = bar("joined", ReportOwnerState.Slot, others = 2, text = "Ist das noch richtig?")

    @Test
    fun starting() = bar("starting", ReportOwnerState.Slot, starting = true)

    @Test
    fun live() = bar("live", ReportOwnerState.Live)

    @Test
    fun liveWithALongName() =
        bar("live-long", ReportOwnerState.Live, owner = "Widerspruch gegen den Grundsteuerbescheid der Gemeinde")

    @Test
    fun closed() = bar("closed", ReportOwnerState.Closed, closed = true)
}
