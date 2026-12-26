package com.frederikberg.pai.ui

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frederikberg.pai.ui.theme.PaiTheme
import com.frederikberg.pai.ui.theme.PaiType
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** German words on a phone whose own words are English, with the runtime's hyphenation patterns. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w411dp-h891dp")
class HyphenationTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `a word wider than its line breaks at a German syllable`() {
        val word = "Geburtstage"
        var lines = emptyList<String>()
        rule.setContent {
            PaiTheme {
                Text(
                    word,
                    Modifier.width(80.dp),
                    style = PaiType.row.copy(fontSize = 20.sp),
                    onTextLayout = { layout ->
                        lines =
                            (0 until layout.lineCount).map {
                                word.substring(layout.getLineStart(it), layout.getLineEnd(it))
                            }
                    },
                )
            }
        }
        rule.waitForIdle()

        val breaks = lines.runningFold(0) { at, line -> at + line.length }.drop(1).dropLast(1)
        // Ge-burts-ta-ge; the phone's English rules would offer "Geburt-stage".
        assertTrue("divided as $lines", breaks.isNotEmpty() && setOf(2, 7, 9).containsAll(breaks))
    }
}
