package com.frederikberg.pai.reports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.OpenItemOwnerKind
import com.frederikberg.pai.contract.ReportFacets
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.kit.api.ReportTransferTarget
import com.frederikberg.pai.kit.reports.ReportRow
import com.frederikberg.pai.kit.reports.TransferCandidates
import com.frederikberg.pai.kit.reports.reportTypeName

/** One type of the filter and how many reports of the whole list carry it. */
private data class TypeChoice(
    val type: String,
    val count: Int?,
)

private fun typeChoices(facets: ReportFacets?): List<TypeChoice> =
    listOf(
        TypeChoice("session", facets?.kinds?.session),
        TypeChoice("pai", facets?.kinds?.pai),
    ) + facets?.families.orEmpty().map { TypeChoice(it.family, it.total) }

/**
 * The type filter: Session reports, PAI reports, then every family with its count, ticked to show; a
 * report of any ticked type is shown. The ticks apply when the dialog closes.
 */
@Composable
fun ReportFilterDialog(
    facets: ReportFacets?,
    chosen: List<String>,
    onApply: (List<String>) -> Unit,
) {
    var ticked by remember { mutableStateOf(chosen) }
    var search by remember { mutableStateOf("") }
    val needle = search.trim().lowercase()
    val choices = typeChoices(facets).filter { needle.isEmpty() || needle in reportTypeName(it.type).lowercase() }
    AlertDialog(
        onDismissRequest = { onApply(ticked) },
        title = { Text(stringResource(R.string.reports_filter_title)) },
        text = {
            Column(Modifier.testTag(ReportsTags.FILTER_SHEET), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.reports_filter_search)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(choices, key = { it.type }) { choice ->
                        val on = choice.type in ticked
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { ticked = if (on) ticked - choice.type else ticked + choice.type }
                                .testTag(ReportsTags.type(choice.type)),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = on, onCheckedChange = null, modifier = Modifier.padding(end = 8.dp))
                            Text(reportTypeName(choice.type), Modifier.weight(1f))
                            choice.count?.let {
                                Text(
                                    it.toString(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { ticked = emptyList() }, enabled = ticked.isNotEmpty()) {
                Text(stringResource(R.string.reports_filter_none))
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(ticked) }) { Text(stringResource(R.string.reports_filter_done)) }
        },
    )
}

/** Delete is for good, so it asks first. */
@Composable
fun ReportDeleteDialog(
    row: ReportRow,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reports_delete_title)) },
        text = { Text(row.title) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag(ReportsTags.DELETE_CONFIRM)) {
                Text(stringResource(R.string.reports_delete_confirm))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.reports_cancel)) } },
    )
}

/**
 * Where a report moves: New session first, then the namespace's sessions most recently active first
 * (live ones marked, scheduled ones labelled, closed ones included), No session last. One tap moves it.
 */
@Composable
fun ReportTransferDialog(
    row: ReportRow,
    sessions: List<Session>,
    onMove: (ReportTransferTarget) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val candidates = TransferCandidates.list(sessions, row.ownerSessionId, query)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reports_transfer_title, row.title), maxLines = 2) },
        text = {
            Column(Modifier.testTag(ReportsTags.TRANSFER), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.reports_transfer_search)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    if (row.ownerKind != OpenItemOwnerKind.New) {
                        item(key = "~new") {
                            TargetRow(
                                stringResource(R.string.reports_transfer_new),
                                null,
                                ReportsTags.transferTo("new"),
                            ) { onMove(ReportTransferTarget.NewSession) }
                        }
                    }
                    items(candidates, key = { it.id }) { candidate ->
                        val scheduled = stringResource(R.string.reports_transfer_scheduled)
                        val liveness =
                            stringResource(
                                if (candidate.isLive) {
                                    R.string.reports_transfer_live
                                } else {
                                    R.string.reports_transfer_closed
                                },
                            )
                        val state =
                            listOfNotNull(
                                scheduled.takeIf { candidate.isScheduled },
                                liveness,
                            ).joinToString(" · ")
                        TargetRow(candidate.title, state, ReportsTags.transferTo(candidate.id)) {
                            onMove(ReportTransferTarget.Session(candidate.id))
                        }
                    }
                    if (row.ownerKind != OpenItemOwnerKind.None) {
                        item(key = "~none") {
                            TargetRow(
                                stringResource(R.string.reports_transfer_nobody),
                                null,
                                ReportsTags.transferTo("none"),
                            ) { onMove(ReportTransferTarget.Nobody) }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.reports_cancel)) } },
    )
}

@Composable
private fun TargetRow(
    title: String,
    detail: String?,
    tag: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
            .testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), maxLines = 1)
        detail?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
