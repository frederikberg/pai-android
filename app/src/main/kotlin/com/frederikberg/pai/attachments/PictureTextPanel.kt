package com.frederikberg.pai.attachments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.ImageText
import com.frederikberg.pai.contract.ImageTextState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object PictureTextTags {
    const val PANEL = "picture-text-panel"
    const val TEXT = "picture-text"
    const val SHOW = "picture-text-show"
    const val COPY = "picture-text-copy"
}

/** What the viewer needs to say about a picture of the transcript that was to go to the model as text. */
class PictureTexts(
    /** What the message that carried the picture says became of it; null when it was never to go as text. */
    val sent: (messageId: Long?, path: String) -> ImageText?,
    /** Reads the picture's text now. */
    val readNow: suspend (path: String) -> ImageText,
)

/** A picture's text in a box of its own height, selectable, with a button that copies it. */
@Composable
fun PictureTextBlock(
    text: String,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var copied by remember(text) { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
            SelectionContainer {
                Text(
                    text,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(8.dp)
                            .testTag(PictureTextTags.TEXT),
                )
            }
        }
        OutlinedButton(
            onClick = {
                clipboard.setText(AnnotatedString(text))
                copied = true
                scope.launch {
                    delay(2_000)
                    copied = false
                }
            },
            modifier = Modifier.testTag(PictureTextTags.COPY),
        ) {
            Text(stringResource(if (copied) R.string.transcript_text_copied else R.string.transcript_text_copy))
        }
    }
}

/**
 * Under a picture of the transcript: the text that was sent in its place, or why the picture went as a picture, or a
 * button that reads its text now.
 */
@Composable
fun SentPictureText(
    texts: PictureTexts,
    messageId: Long?,
    path: String,
    modifier: Modifier = Modifier,
) {
    val sent = texts.sent(messageId, path)
    var read by remember(path) { mutableStateOf<ReadNow>(ReadNow.Idle) }
    val scope = rememberCoroutineScope()
    Column(
        modifier.fillMaxWidth().padding(12.dp).testTag(PictureTextTags.PANEL),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (sent != null && sent.state == ImageTextState.Ready) {
            Text(stringResource(R.string.transcript_sent_as_text), style = MaterialTheme.typography.titleSmall)
            PictureTextBlock(sent.text)
            return@Column
        }
        sent?.let {
            val why =
                if (it.state == ImageTextState.Empty) {
                    R.string.transcript_text_not_sent_empty
                } else {
                    R.string.transcript_text_not_sent_failed
                }
            Text(stringResource(why), style = MaterialTheme.typography.bodySmall)
        }
        when (val current = read) {
            ReadNow.Idle, ReadNow.Failed ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = {
                            read = ReadNow.Reading
                            scope.launch {
                                read =
                                    try {
                                        ReadNow.Done(texts.readNow(path))
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Exception) {
                                        ReadNow.Failed
                                    }
                            }
                        },
                        modifier = Modifier.testTag(PictureTextTags.SHOW),
                    ) { Text(stringResource(R.string.transcript_text_show)) }
                    if (current == ReadNow.Failed) {
                        Text(
                            stringResource(R.string.transcript_text_error),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            ReadNow.Reading ->
                Text(
                    stringResource(R.string.transcript_text_reading),
                    style = MaterialTheme.typography.bodySmall,
                )
            is ReadNow.Done ->
                if (current.text.state == ImageTextState.Ready) {
                    PictureTextBlock(current.text.text)
                } else {
                    Text(
                        stringResource(
                            if (current.text.state == ImageTextState.Empty) {
                                R.string.transcript_text_none
                            } else {
                                R.string.transcript_text_unavailable
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
        }
    }
}

private sealed interface ReadNow {
    data object Idle : ReadNow

    data object Reading : ReadNow

    data object Failed : ReadNow

    data class Done(
        val text: ImageText,
    ) : ReadNow
}

/** The mark words a sent picture carries under it: what the model got. */
@Composable
fun sentAsLabel(reading: ImageText?): String? =
    when (reading?.state) {
        null -> null
        ImageTextState.Ready -> stringResource(R.string.transcript_sent_as_text)
        ImageTextState.Empty -> stringResource(R.string.transcript_sent_no_text)
        else -> stringResource(R.string.transcript_sent_not_read)
    }
