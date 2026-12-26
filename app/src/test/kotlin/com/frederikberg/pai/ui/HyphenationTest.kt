package com.frederikberg.pai.ui

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frederikberg.pai.ui.theme.PaiTheme
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Where a word too wide for its line is divided, with the runtime's hyphenation patterns. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "de-rDE-w411dp-h891dp")
class HyphenationTest {
    @get:Rule
    val rule = createComposeRule()

    /** The places [word] is divided at in [width]: a little less than it needs, so the last place its rules allow is taken. */
    private fun breaks(
        word: String,
        width: Dp,
        style: @Composable () -> TextStyle,
    ): List<Int> {
        var lines = emptyList<Int>()
        rule.setContent {
            PaiTheme {
                Text(
                    word,
                    Modifier.width(width),
                    style = style().copy(fontSize = 20.sp),
                    onTextLayout = { layout -> lines = (1 until layout.lineCount).map(layout::getLineStart) },
                )
            }
        }
        rule.waitForIdle()
        return lines
    }

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h891dp")
    fun `a word somebody wrote breaks at a German syllable, also on an English phone`() {
        val breaks = breaks("Geburtstage", 80.dp) { PaiType.row.written }
        // Ge-burts-ta-ge; English rules would offer "Geburt-stage".
        assertTrue("divided at $breaks", breaks.isNotEmpty() && setOf(2, 7, 9).containsAll(breaks))
    }

    @Test
    fun `a word of the app breaks at an English syllable, also on a German phone`() {
        val breaks = breaks("Notifications", 104.dp) { PaiType.row }
        // No-ti-fi-ca-tions; German rules would offer "Notificati-ons".
        assertTrue("divided at $breaks", breaks.isNotEmpty() && setOf(2, 4, 6, 8).containsAll(breaks))
    }
}
