package com.frederikberg.pai.ui

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frederikberg.pai.ui.theme.PaiTheme
import com.frederikberg.pai.ui.theme.PaiType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/** German words on a phone whose own words are English, with the runtime's hyphenation patterns. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w411dp-h891dp")
class HyphenationTest {
    @get:Rule
    val rule = createComposeRule()

    private val lines = mutableMapOf<String, List<String>>()

    @Composable
    private fun Phone(
        key: String,
        text: String,
        width: Int,
        vararg languages: Locale,
    ) {
        val configuration = Configuration(LocalConfiguration.current).apply { setLocales(LocaleList(*languages)) }
        CompositionLocalProvider(LocalConfiguration provides configuration) {
            PaiTheme {
                Text(
                    text,
                    Modifier.width(width.dp),
                    style = PaiType.row.copy(fontSize = 20.sp),
                    onTextLayout = { layout ->
                        lines[key] =
                            (0 until layout.lineCount).map {
                                text.substring(layout.getLineStart(it), layout.getLineEnd(it))
                            }
                    },
                )
            }
        }
    }

    @Test
    fun `with German among the phone's languages a long word breaks at a German syllable`() {
        rule.setContent { Phone("word", "Geburtstage", 80, Locale.US, Locale.GERMANY) }
        rule.waitForIdle()

        val breaks =
            lines
                .getValue("word")
                .runningFold(0) { at, line -> at + line.length }
                .drop(1)
                .dropLast(1)
        // Ge-burts-ta-ge; the phone's English rules would offer "Geburt-stage".
        assertTrue("divided as ${lines["word"]}", breaks.isNotEmpty() && setOf(2, 7, 9).containsAll(breaks))
    }

    @Test
    fun `without German no word is divided while it fits a line`() {
        val widths = 130..200 step 10
        rule.setContent {
            Column { widths.forEach { Phone("$it", "Die Schornsteinfeger und Geburtstage", it + 40, Locale.US) } }
        }
        rule.waitForIdle()

        val words = lines.values.map { row -> row.flatMap { it.trim().split(" ") } }.toSet()
        assertEquals(setOf(listOf("Die", "Schornsteinfeger", "und", "Geburtstage")), words)
    }
}
