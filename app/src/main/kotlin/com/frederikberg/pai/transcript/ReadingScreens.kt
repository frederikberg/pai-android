package com.frederikberg.pai.transcript

import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.attachments.AttachmentPicture
import com.frederikberg.pai.attachments.AttachmentSource
import com.frederikberg.pai.attachments.FileChip
import com.frederikberg.pai.kit.markdown.MarkdownBlock
import com.frederikberg.pai.kit.markdown.PlainText
import com.frederikberg.pai.kit.transcript.FullText
import com.frederikberg.pai.kit.transcript.FullTextItem
import com.frederikberg.pai.kit.transcript.FullTextKind
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.markdown.MarkdownBlocks
import com.frederikberg.pai.ui.markdown.Monospaced
import com.frederikberg.pai.ui.markdown.WholeTable
import com.frederikberg.pai.ui.markdown.rememberCopy
import java.util.concurrent.atomic.AtomicLong

object ReadingTags {
    const val FULL_TEXT = "full-text"
    const val COPY_ALL = "full-text-copy-all"
    const val TABLE = "table-viewer"
}

/** A page of the conversation read on its own: still being fetched, not there any more, or there. */
sealed interface Reading<out T> {
    data object Loading : Reading<Nothing>

    data object Gone : Reading<Nothing>

    data class Ready<T>(
        val content: T,
    ) : Reading<T>
}

/**
 * Links of a text that is there to be selected in: a finger that rested on one was selecting, and lifting it opens
 * nothing. Returns the modifier that watches the finger, and the guarded [onLink].
 */
@Composable
private fun rememberTappedOnly(onLink: (String) -> Unit): Pair<Modifier, (String) -> Unit> {
    val down = remember { AtomicLong() }
    val longest = LocalViewConfiguration.current.longPressTimeoutMillis
    val watch =
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                down.set(SystemClock.uptimeMillis())
            }
        }
    return watch to { link -> if (SystemClock.uptimeMillis() - down.get() < longest) onLink(link) }
}

/** Below this a text is one selectable page; a longer one is a list, in which a selection spans what is on screen. */
private const val ONE_PAGE = 30_000

/** One message, answer or step in full, to read and to select in. */
@Composable
fun FullTextScreen(
    reading: Reading<FullText>,
    sessionId: String,
    source: AttachmentSource,
    onOpenFile: (String) -> Unit,
    onLink: (String) -> Unit,
    onBack: () -> Unit,
) {
    val copy = rememberCopy()
    val (watch, onTap) = rememberTappedOnly(onLink)
    val full = (reading as? Reading.Ready)?.content
    PaiScaffold(
        Modifier.testTag(ReadingTags.FULL_TEXT),
        topBar = {
            PushedBar(full?.let { title(it) } ?: stringResource(R.string.transcript_full_text_title), onBack) {
                if (full != null) {
                    PaiButton(
                        stringResource(R.string.transcript_copy_all),
                        { copy(full.copy) },
                        Modifier.testTag(ReadingTags.COPY_ALL),
                        PaiButtonStyle.Text,
                    )
                }
            }
        },
    ) { padding ->
        when (reading) {
            Reading.Loading -> LoadingText()
            Reading.Gone -> GoneText()
            is Reading.Ready ->
                SelectionContainer(watch.fillMaxSize()) {
                    val items = reading.content.items
                    if (reading.content.copy.length <= ONE_PAGE) {
                        Column(
                            Modifier.verticalScroll(rememberScrollState()).padding(padding).padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) { items.forEach { Item(it, sessionId, source, onOpenFile, onTap) } }
                    } else {
                        LazyColumn(
                            contentPadding =
                                PaddingValues(16.dp, 16.dp, 16.dp, 16.dp + padding.calculateBottomPadding()),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) { items(items) { Item(it, sessionId, source, onOpenFile, onTap) } }
                    }
                }
        }
    }
}

@Composable
private fun GoneText() =
    EmptyState(
        PaiIcons.article,
        stringResource(R.string.transcript_text_gone_title),
        stringResource(R.string.transcript_text_gone),
    )

@Composable
private fun title(full: FullText): String =
    when (full.kind) {
        FullTextKind.Answer -> stringResource(R.string.transcript_full_answer)
        FullTextKind.Message -> full.name ?: stringResource(R.string.transcript_full_message)
        FullTextKind.Thought -> stringResource(R.string.transcript_full_thought)
        FullTextKind.Report -> stringResource(R.string.transcript_report_from, full.name.orEmpty())
        FullTextKind.Summary -> stringResource(R.string.transcript_summary_title)
        FullTextKind.File -> full.name.orEmpty().substringAfterLast('/')
        FullTextKind.Step -> stringResource(R.string.transcript_full_result)
        FullTextKind.Note -> stringResource(R.string.transcript_step_note)
    }

@Composable
private fun Item(
    item: FullTextItem,
    sessionId: String,
    source: AttachmentSource,
    onOpenFile: (String) -> Unit,
    onLink: (String) -> Unit,
) {
    when (item) {
        is FullTextItem.Markdown -> MarkdownBlocks(listOf(item.block), onLink = onLink)
        is FullTextItem.Mono -> Monospaced(item.text)
        is FullTextItem.Picture ->
            AttachmentPicture(sessionId, item.path, source, null, { onOpenFile(item.path) })
        is FullTextItem.FileChip -> FileChip(item.path, { onOpenFile(item.path) })
    }
}

/** A table on the whole screen, which may be turned: every column as wide as it needs, moved in both directions. */
@Composable
fun TableScreen(
    reading: Reading<MarkdownBlock.Table>,
    onLink: (String) -> Unit,
    onBack: () -> Unit,
) {
    val copy = rememberCopy()
    val (watch, onTap) = rememberTappedOnly(onLink)
    PaiScaffold(
        Modifier.testTag(ReadingTags.TABLE),
        topBar = {
            PushedBar(stringResource(R.string.transcript_table_title), onBack) {
                if (reading is Reading.Ready) {
                    PaiButton(
                        stringResource(R.string.transcript_copy_all),
                        { copy(PlainText.of(reading.content)) },
                        Modifier.testTag(ReadingTags.COPY_ALL),
                        PaiButtonStyle.Text,
                    )
                }
            }
        },
    ) { padding ->
        when (reading) {
            Reading.Loading -> LoadingText()
            Reading.Gone -> GoneText()
            is Reading.Ready ->
                SelectionContainer(watch.fillMaxSize()) {
                    WholeTable(
                        reading.content,
                        onTap,
                        Modifier
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .padding(padding)
                            .padding(16.dp),
                    )
                }
        }
    }
}
