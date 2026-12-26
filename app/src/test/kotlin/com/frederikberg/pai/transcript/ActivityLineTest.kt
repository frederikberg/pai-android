package com.frederikberg.pai.transcript

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.height
import com.frederikberg.pai.kit.transcript.ActivityStep
import com.frederikberg.pai.kit.transcript.ActivitySummary
import com.frederikberg.pai.kit.transcript.StepKind
import com.frederikberg.pai.kit.transcript.TranscriptRow
import com.frederikberg.pai.ui.theme.PaiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class ActivityLineTest {
    @get:Rule
    val compose = createComposeRule()

    private fun run(
        vararg kinds: StepKind,
        trailing: Boolean = true,
    ) = TranscriptRow.Activity(
        "run",
        null,
        kinds.mapIndexed { index, kind -> ActivityStep("s$index", kind) },
        ActivitySummary.LookedUp,
        tookSeconds = 19.0.takeUnless { trailing },
        trailing = trailing,
    )

    @Test
    fun aRunningLineNamesItsStepSkipsQuickOnesAndSumsUpAtTheAnswer() {
        var row by mutableStateOf(run(StepKind.WebSearch))

        fun next(state: TranscriptRow.Activity) {
            row = state
            compose.waitForIdle()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent { PaiTheme { ActivityLine(row, running = true, onOpen = {}) } }
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText("Searching the web · 1 step").assertExists()
        val height = compose.onNodeWithTag(ActivityTags.LINE).getUnclippedBoundsInRoot().height

        next(run(StepKind.WebSearch, StepKind.WebPage))
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithText("Searching the web · 1 step").assertExists()
        next(run(StepKind.WebSearch, StepKind.WebPage, StepKind.Change))
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithText("Changing a file · 3 steps").assertExists()

        next(run(StepKind.WebSearch, StepKind.WebPage, StepKind.Change, trailing = false))
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText("Looked things up · 3 steps · 19\u00A0s").assertExists()
        compose.onNodeWithTag(ActivityTags.LINE).assertHeightIsEqualTo(height)
    }
}
