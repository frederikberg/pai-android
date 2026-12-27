package com.frederikberg.pai.transcript

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import com.frederikberg.pai.kit.markdown.MarkdownParser
import com.frederikberg.pai.kit.transcript.ActivityStep
import com.frederikberg.pai.kit.transcript.ActivitySummary
import com.frederikberg.pai.kit.transcript.Bounded
import com.frederikberg.pai.kit.transcript.CardBody
import com.frederikberg.pai.kit.transcript.ReplySegment
import com.frederikberg.pai.kit.transcript.StepKind
import com.frederikberg.pai.kit.transcript.StepPart
import com.frederikberg.pai.kit.transcript.TranscriptRow
import com.frederikberg.pai.ui.theme.PaiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class ActivitySheetFollowTest {
    @get:Rule
    val compose = createComposeRule()

    private fun step(number: Int): ActivityStep {
        val body = CardBody.Plain(Bounded.of("out $number\n".repeat(4), 24))
        return ActivityStep(
            "s$number",
            StepKind.Command,
            preview = "cmd $number",
            parts = listOf(StepPart("s$number", body)),
        )
    }

    private fun run(
        key: String,
        steps: IntRange,
    ) = TranscriptRow.Activity(key, null, steps.map(::step), ActivitySummary.Worked, trailing = true)

    private val wrote =
        TranscriptRow.Prose("w", null, listOf(ReplySegment.Markdown(MarkdownParser.parse("Half done."))), cut = false)

    private var rows by mutableStateOf<List<TranscriptRow>>(listOf(run("a", 1..2)))

    private fun open(key: String = "a") {
        compose.setContent { PaiTheme { ActivitySheet(rows, key, running = true, BodyActions({}, {}, {})) {} } }
        compose.waitForIdle()
    }

    private fun arrive(next: List<TranscriptRow>) {
        rows = next
        compose.waitForIdle()
    }

    private fun top(number: Int) = compose.onNodeWithTag(ActivityTags.step("s$number")).getUnclippedBoundsInRoot().top

    private fun shown(number: Int) =
        compose.onAllNodesWithTag(ActivityTags.step("s$number")).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun followsAcrossWhatPaiWritesUntilTheReaderMovesAndAgainAtTheEnd() {
        open()
        arrive(listOf(run("a", 1..2), wrote, run("b", 3..12)))
        assertEquals(true, shown(12))

        compose.onNodeWithTag(ActivityTags.STEPS).performTouchInput { swipeDown(startY = top + 200f) }
        compose.waitForIdle()
        val read = (1..12).first(::shown)
        val before = top(read)
        arrive(listOf(run("a", 1..2), wrote, run("b", 3..16)))
        assertEquals(before, top(read))
        assertEquals(false, shown(16))

        repeat(4) { compose.onNodeWithTag(ActivityTags.STEPS).performTouchInput { swipeUp() } }
        compose.waitForIdle()
        arrive(listOf(run("a", 1..2), wrote, run("b", 3..20)))
        assertEquals(true, shown(20))
    }

    @Test
    fun aStepOpenedByHandKeepsTheSheetAsItIsAndOlderWorkNeverMovesOn() {
        open()
        compose.onNodeWithText("cmd 1").performClick()
        compose.waitForIdle()
        val before = top(2)
        arrive(listOf(run("a", 1..5)))
        assertEquals(before, top(2))
        compose.onNodeWithText("out 5", substring = true).assertDoesNotExist()
    }

    @Test
    fun aSheetOnOlderWorkHoldsItsOwnStepsOnly() {
        rows = listOf(run("a", 1..2), wrote, run("b", 3..3))
        open()
        arrive(listOf(run("a", 1..2), wrote, run("b", 3..6)))
        assertEquals(false, shown(3))
    }
}
