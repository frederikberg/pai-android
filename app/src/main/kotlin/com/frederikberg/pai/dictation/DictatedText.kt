package com.frederikberg.pai.dictation

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.TextRange

/**
 * Puts the words of a [RecordingBar] into [field]: at the cursor when the first ones come, then in place of the ones
 * before as they grow. What was typed around them stays, and words the person changed are left as they changed them.
 */
class DictatedText(
    private val field: TextFieldState,
    /** What stands in the field from the take that is running, spaces included. */
    private val written: MutableState<String>,
) {
    /** The bar's `onWords`: all words of the take so far, or nothing to take them out again. */
    fun write(words: String) {
        val text = field.text.toString()
        val before = written.value
        if (before.isEmpty()) {
            if (words.isEmpty()) return
            val at = field.selection.end.coerceIn(0, text.length)
            val lead = if (at > 0 && !text[at - 1].isWhitespace()) " " else ""
            val trail = if (at < text.length && !text[at].isWhitespace()) " " else ""
            put(at, at, lead + words + trail)
            return
        }
        // The cursor stands behind what was written last; the same words may stand elsewhere too.
        val behind = field.selection.end - before.length
        val at = if (text.startsWith(before, behind)) behind else text.indexOf(before)
        if (at < 0) return
        val lead = before.takeWhile { it == ' ' }
        val trail = before.takeLastWhile { it == ' ' }
        put(at, at + before.length, if (words.isEmpty()) "" else lead + words + trail)
    }

    /** The bar's `onEnd`: the next take writes at the cursor. */
    fun done() {
        written.value = ""
    }

    private fun put(
        from: Int,
        to: Int,
        text: String,
    ) {
        field.edit {
            replace(from, to, text)
            selection = TextRange(from + text.length)
        }
        written.value = text
    }
}

@Composable
fun rememberDictatedText(field: TextFieldState): DictatedText {
    val written = rememberSaveable { mutableStateOf("") }
    return remember(field) { DictatedText(field, written) }
}
