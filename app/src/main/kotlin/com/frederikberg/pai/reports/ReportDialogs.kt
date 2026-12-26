package com.frederikberg.pai.reports

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.OpenItemOwnerKind
import com.frederikberg.pai.contract.ReportFacets
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.kit.openitems.TransferCandidates
import com.frederikberg.pai.kit.openitems.TransferTarget
import com.frederikberg.pai.kit.reports.ReportRow
import com.frederikberg.pai.kit.reports.reportTypeName
import com.frederikberg.pai.openitems.SessionPickSheet
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiDialog
import com.frederikberg.pai.ui.kit.PaiSheet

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

/** The types to show: Session reports, PAI reports, then every family with its count; each tap applies at once. */
@Composable
fun ReportFilterSheet(
    facets: ReportFacets?,
    chosen: List<String>,
    onApply: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    PaiSheet(onDismiss = onDismiss, title = stringResource(R.string.reports_filter_title)) {
        Column(Modifier.testTag(ReportsTags.FILTER_SHEET)) {
            ChipRow(Modifier.padding(bottom = 8.dp)) {
                typeChoices(facets).forEach { choice ->
                    val on = choice.type in chosen
                    PaiChip(
                        reportTypeName(choice.type),
                        Modifier.testTag(ReportsTags.type(choice.type)),
                        selected = on,
                        count = choice.count,
                        onClick = { onApply(if (on) chosen - choice.type else chosen + choice.type) },
                    )
                }
            }
        }
    }
}

/** Delete is for good, so it asks first. */
@Composable
fun ReportDeleteDialog(
    row: ReportRow,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    PaiDialog(
        title = stringResource(R.string.reports_delete_title),
        text = row.title,
        confirm = stringResource(R.string.reports_delete),
        dismiss = stringResource(R.string.reports_cancel),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        confirmModifier = Modifier.testTag(ReportsTags.DELETE_CONFIRM),
    )
}

/**
 * Where a report moves: New session, No session, then the namespace's sessions most recently active first, without
 * the place it is in. One tap moves it.
 */
@Composable
fun ReportTransferSheet(
    row: ReportRow,
    sessions: List<Session>,
    onMove: (TransferTarget, sessionName: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable(row.id) { mutableStateOf("") }
    SessionPickSheet(
        candidates = TransferCandidates.list(sessions, row.ownerSessionId, query),
        query = query,
        onQuery = { query = it },
        onNewSession =
            if (row.ownerKind != OpenItemOwnerKind.New) ({ onMove(TransferTarget.NewSession, null) }) else null,
        onNobody =
            if (row.ownerKind != OpenItemOwnerKind.None) ({ onMove(TransferTarget.Nobody, null) }) else null,
        onSession = { onMove(TransferTarget.ToSession(it.id), it.title) },
        onDismiss = onDismiss,
    )
}
