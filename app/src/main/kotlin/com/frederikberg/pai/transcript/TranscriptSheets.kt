package com.frederikberg.pai.transcript

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frederikberg.pai.R
import com.frederikberg.pai.attachments.AttachmentPicture
import com.frederikberg.pai.attachments.AttachmentSource
import com.frederikberg.pai.attachments.FileChip
import com.frederikberg.pai.kit.api.ForkAction
import com.frederikberg.pai.kit.transcript.FeedbackWords
import com.frederikberg.pai.kit.transcript.FullText
import com.frederikberg.pai.kit.transcript.FullTextItem
import com.frederikberg.pai.kit.transcript.MessageFork
import com.frederikberg.pai.ui.markdown.MarkdownBlocks
import com.frederikberg.pai.ui.markdown.Monospaced

object TranscriptSheetTags {
    const val FORK = "transcript-fork"
    const val CLONE = "transcript-fork-clone"
    const val RESET = "transcript-fork-reset"
    const val FEEDBACK = "transcript-feedback-sheet"
    const val FEEDBACK_FIELD = "transcript-feedback-field"
    const val FEEDBACK_SEND = "transcript-feedback-send"
    const val FULL_TEXT = "transcript-full-text"
}

/**
 * "From this message": clone the conversation up to here into a new session, or reset this one to
 * here. Reset removes what follows and cannot be undone, so it is the second step of its own button
 * press, with the full warning in front of it. A refusal is shown here and the dialog stays.
 */
@Composable
fun ForkDialog(
    running: Boolean,
    busy: ForkAction?,
    error: String?,
    confirmReset: Boolean,
    onClone: () -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (busy == null) onDismiss() },
        modifier = Modifier.testTag(TranscriptSheetTags.FORK),
        title = { Text(if (confirmReset) MessageFork.RESET_TITLE else MessageFork.TITLE) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (confirmReset) {
                    Text(MessageFork.resetText(running))
                } else {
                    Text(MessageFork.CLONE_TEXT)
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            if (confirmReset) {
                Button(
                    onClick = onReset,
                    enabled = busy == null,
                    modifier = Modifier.testTag(TranscriptSheetTags.RESET),
                ) {
                    Text(
                        if (busy ==
                            ForkAction.Reset
                        ) {
                            stringResource(R.string.transcript_working)
                        } else {
                            MessageFork.RESET_TITLE
                        },
                    )
                }
            } else {
                Button(
                    onClick = onClone,
                    enabled = busy == null,
                    modifier = Modifier.testTag(TranscriptSheetTags.CLONE),
                ) {
                    Text(
                        if (busy ==
                            ForkAction.Clone
                        ) {
                            stringResource(R.string.transcript_working)
                        } else {
                            MessageFork.CLONE_TITLE
                        },
                    )
                }
            }
        },
        dismissButton = {
            Row {
                if (!confirmReset) {
                    TextButton(onClick = onReset, enabled = busy == null) { Text(MessageFork.RESET_TITLE + "…") }
                }
                TextButton(
                    onClick = onDismiss,
                    enabled = busy == null,
                ) { Text(stringResource(R.string.transcript_cancel)) }
            }
        },
    )
}

/**
 * What the person liked or did not like, about this session or the system. The text stays here until
 * the server has taken it; a failed send keeps it and says why.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackSheet(
    text: String,
    isGuest: Boolean,
    sending: Boolean,
    error: String?,
    onText: (String) -> Unit,
    onSend: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, modifier = Modifier.testTag(TranscriptSheetTags.FEEDBACK)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(FeedbackWords.TITLE, style = MaterialTheme.typography.titleMedium)
            Text(
                FeedbackWords.explanation(isGuest),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = text,
                onValueChange = onText,
                placeholder = { Text(FeedbackWords.PLACEHOLDER) },
                minLines = 4,
                modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp).testTag(TranscriptSheetTags.FEEDBACK_FIELD),
            )
            error?.let {
                Text(
                    stringResource(R.string.transcript_feedback_failed, it),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.End)) {
                OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.transcript_feedback_keep)) }
                Button(
                    onClick = onSend,
                    enabled = text.isNotBlank() && !sending,
                    modifier = Modifier.testTag(TranscriptSheetTags.FEEDBACK_SEND),
                ) {
                    Text(
                        stringResource(if (sending) R.string.transcript_working else R.string.transcript_feedback_send),
                    )
                }
            }
        }
    }
}

/** The whole of what a row only shows part of: a list of its pieces, so a megabyte of output never becomes one text. */
@Composable
fun FullTextDialog(
    sessionId: String,
    full: FullText,
    source: AttachmentSource,
    pictureVersion: (String) -> Long?,
    onOpenFile: (String) -> Unit,
    onLink: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().testTag(TranscriptSheetTags.FULL_TEXT)) {
            Column {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        full.title,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f).padding(start = 8.dp),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.transcript_close))
                    }
                }
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                    itemsIndexed(full.items, key = { index, _ -> index }) { _, item ->
                        Column(Modifier.padding(vertical = 4.dp)) {
                            when (item) {
                                is FullTextItem.Markdown -> MarkdownBlocks(listOf(item.block), onLink = onLink)
                                is FullTextItem.Mono -> Monospaced(item.text)
                                is FullTextItem.Picture ->
                                    AttachmentPicture(
                                        sessionId,
                                        item.path,
                                        source,
                                        pictureVersion(item.path),
                                        { onOpenFile(item.path) },
                                    )
                                is FullTextItem.FileChip -> FileChip(item.path, { onOpenFile(item.path) })
                            }
                        }
                    }
                }
            }
        }
    }
}
