package com.frederikberg.pai.transcript

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.api.ForkAction
import com.frederikberg.pai.kit.markdown.tables
import com.frederikberg.pai.kit.transcript.CardBody
import com.frederikberg.pai.kit.transcript.CardKind
import com.frederikberg.pai.kit.transcript.TranscriptRow
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiDialog
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.markdown.LocalOpenTable
import com.frederikberg.pai.ui.markdown.MarkdownBlocks
import com.frederikberg.pai.ui.markdown.ReaderText
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType

object TranscriptSheetTags {
    const val FORK = "transcript-fork"
    const val CLONE = "transcript-fork-clone"
    const val RESET = "transcript-fork-reset"
    const val RESET_CONFIRM = "transcript-fork-reset-confirm"
    const val CARD = "transcript-card-sheet"
}

/**
 * "From this message": clone the conversation up to here into a new session, or reset this one to
 * here. Reset removes what follows and cannot be undone, so it asks once more, with the full warning.
 * A refusal is shown here and the sheet stays.
 */
@Composable
fun ForkSheet(
    running: Boolean,
    busy: ForkAction?,
    error: String?,
    confirmReset: Boolean,
    onClone: () -> Unit,
    onReset: () -> Unit,
    onConfirmReset: () -> Unit,
    onKeep: () -> Unit,
    onDismiss: () -> Unit,
) {
    val working = stringResource(R.string.transcript_working)
    PaiSheet(
        { if (busy == null) onDismiss() },
        Modifier.testTag(TranscriptSheetTags.FORK),
        title = stringResource(R.string.transcript_fork_title),
    ) {
        PaiGroup(Modifier.padding(horizontal = 16.dp)) {
            PaiRow(
                if (busy == ForkAction.Clone) working else stringResource(R.string.transcript_clone),
                Modifier.testTag(TranscriptSheetTags.CLONE),
                leading = { PaiIcon(PaiIcons.contentCopy, null, tint = PaiColors.current.on2) },
                second = stringResource(R.string.transcript_clone_text),
                secondLines = Int.MAX_VALUE,
                opens = RowOpens.Place,
                onClick = onClone.takeIf { busy == null },
            )
            PaiRow(
                if (busy == ForkAction.Reset) working else stringResource(R.string.transcript_reset),
                Modifier.testTag(TranscriptSheetTags.RESET),
                leading = { PaiIcon(PaiIcons.history, null, tint = PaiColors.current.on2) },
                second = stringResource(R.string.transcript_reset_short),
                secondLines = Int.MAX_VALUE,
                opens = RowOpens.Place,
                onClick = onReset.takeIf { busy == null },
            )
        }
        error?.let {
            Text(
                it,
                style = PaiType.body2,
                color = PaiColors.current.red.text,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
    }
    if (confirmReset) {
        PaiDialog(
            stringResource(R.string.transcript_reset),
            stringResource(R.string.transcript_reset_text) +
                if (running) " " + stringResource(R.string.transcript_reset_running) else "",
            stringResource(R.string.transcript_reset),
            stringResource(R.string.transcript_cancel),
            onConfirmReset,
            onKeep,
            confirmModifier = Modifier.testTag(TranscriptSheetTags.RESET_CONFIRM),
        )
    }
}

/** What a line of the conversation opens to: a helper's report, a notification, the summary of what came before. */
@Composable
fun CardSheet(
    row: TranscriptRow.Card,
    actions: BodyActions,
    onOpenTable: (index: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val title =
        when (row.kind) {
            CardKind.AgentReport -> stringResource(R.string.transcript_report_from, row.label.orEmpty())
            CardKind.Notified -> row.headline
            CardKind.Compaction -> stringResource(R.string.transcript_summary_title)
            else -> stringResource(R.string.transcript_step_note)
        }
    PaiSheet(
        onDismiss,
        Modifier.testTag(TranscriptSheetTags.CARD),
        title = title,
        actions = { CloseButton(onDismiss) },
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (val body = row.body) {
                is CardBody.Markdown -> {
                    val tables = body.blocks.tables()
                    CompositionLocalProvider(
                        LocalOpenTable provides { table -> onOpenTable(tables.indexOfFirst { it === table }) },
                    ) { MarkdownBlocks(body.blocks, onLink = actions.onLink) }
                }
                is CardBody.Plain ->
                    ReaderText(AnnotatedString(body.text.shown), PaiType.body, color = PaiColors.current.on)
                null -> Unit
            }
            if (row.body?.cut == true) ShowAll { actions.onShowAll(row.key) }
            // A notification's own words are its body; the message behind it holds more than that.
            if (row.kind != CardKind.Notified) {
                PaiChip(
                    stringResource(R.string.transcript_copy),
                    icon = PaiIcons.contentCopy,
                    onClick = { actions.onCopy(row.key) },
                )
            }
        }
    }
}
