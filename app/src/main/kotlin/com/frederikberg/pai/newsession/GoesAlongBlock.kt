package com.frederikberg.pai.newsession

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.composer.Thing
import com.frederikberg.pai.kit.openitems.AddToMessage
import com.frederikberg.pai.openitems.AddToMessageButton
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiCard
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.fadesAtBottom
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written

/** A report or a question that goes along with the first message, with what its second line says. */
sealed interface GoesAlongRow {
    val id: String
    val title: String

    data class Report(
        override val id: String,
        override val title: String,
        val questions: Int = 0,
        val answered: Int = 0,
        val suggestions: Int = 0,
    ) : GoesAlongRow

    data class Question(
        override val id: String,
        override val title: String,
        val suggestion: Boolean = false,
        /** The session it came from, blank for an unnamed one, null where it came from none. */
        val from: String? = null,
        val answered: Boolean = false,
    ) : GoesAlongRow

    val thing: Thing get() = Thing(id, isReport = this is Report)
}

object GoesAlongTags {
    const val BLOCK = "goes-along"
    const val TAKE_ALL_OFF = "goes-along-take-all-off"

    fun row(id: String) = "goes-along-row-$id"

    fun takeOff(id: String) = "goes-along-take-off-$id"
}

/**
 * What goes along with the first message: a row per thing with its own way off. It never takes more than
 * [maxHeight] from what stands above the message box; the rest scrolls inside it, under an edge that fades.
 */
@Composable
fun GoesAlongBlock(
    rows: List<GoesAlongRow>,
    add: AddToMessage,
    maxHeight: Dp,
    onOpen: (Thing) -> Unit,
    onTakeOff: (List<Thing>) -> Unit,
    onAdd: () -> Unit,
) {
    PaiCard(Modifier.testTag(GoesAlongTags.BLOCK)) {
        Column(Modifier.heightIn(max = maxHeight)) {
            FlowRow(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.sessions_new_takes_over),
                    style = PaiType.label,
                    color = PaiColors.current.on2,
                    modifier = Modifier.weight(1f).widthIn(min = 160.dp).padding(vertical = 10.dp),
                )
                if (rows.size > 1) {
                    PaiButton(
                        stringResource(R.string.sessions_new_take_all_off),
                        { onTakeOff(rows.map { it.thing }) },
                        Modifier.testTag(GoesAlongTags.TAKE_ALL_OFF),
                        style = PaiButtonStyle.Text,
                    )
                }
            }
            val scroll = rememberScrollState()
            val aRow = with(LocalDensity.current) { 48.dp.toPx() }
            Column(
                Modifier
                    .weight(1f, fill = false)
                    // A thing below the edge is not cut without a sign: the edge fades while one is hidden. Less than
                    // a row is the end of the last one's lines, which a fade would only dim.
                    .fadesAtBottom { scroll.maxValue - scroll.value > aRow }
                    .verticalScroll(scroll),
            ) {
                rows.forEach { row ->
                    PaiRow(
                        title = row.title,
                        titleStyle = PaiType.row.written,
                        second = secondLine(row),
                        secondLines = 3,
                        leading = {
                            val sign = if (row is GoesAlongRow.Report) Sign.Reports else Sign.Question
                            PaiIcon(sign.icon, null)
                        },
                        trailing = {
                            PaiIconButton(
                                Sign.TakeOff.icon,
                                stringResource(R.string.sessions_new_take_off, row.title),
                                { onTakeOff(listOf(row.thing)) },
                                Modifier.testTag(GoesAlongTags.takeOff(row.id)),
                            )
                        },
                        modifier = Modifier.testTag(GoesAlongTags.row(row.id)),
                        onClick = { onOpen(row.thing) },
                    )
                }
                if (add != AddToMessage.Disabled) {
                    Box(Modifier.fillMaxWidth().padding(end = 12.dp, bottom = 4.dp), Alignment.CenterEnd) {
                        AddToMessageButton(add, onAdd)
                    }
                }
            }
        }
    }
}

@Composable
private fun secondLine(row: GoesAlongRow): String =
    when (row) {
        is GoesAlongRow.Report ->
            when {
                row.questions == 0 && row.suggestions == 0 -> stringResource(R.string.sessions_new_line_report)
                row.questions == 0 ->
                    pluralStringResource(
                        R.plurals.sessions_new_line_report_suggestions,
                        row.suggestions,
                        row.suggestions,
                    )
                row.answered == 0 ->
                    pluralStringResource(R.plurals.sessions_new_line_report_questions, row.questions, row.questions)
                else ->
                    pluralStringResource(
                        R.plurals.sessions_new_line_report_answered,
                        row.questions,
                        row.questions,
                        row.answered,
                    )
            }
        is GoesAlongRow.Question -> {
            val from = row.from?.ifBlank { stringResource(R.string.sessions_new_line_untitled) }
            val kind =
                when {
                    from == null && row.suggestion -> stringResource(R.string.sessions_new_line_suggestion)
                    from == null -> stringResource(R.string.sessions_new_line_question)
                    row.suggestion -> stringResource(R.string.sessions_new_line_suggestion_from, from)
                    else -> stringResource(R.string.sessions_new_line_question_from, from)
                }
            if (row.answered) stringResource(R.string.sessions_new_line_answered, kind) else kind
        }
    }
