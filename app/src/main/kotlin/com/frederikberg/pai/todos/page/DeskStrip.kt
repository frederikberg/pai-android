package com.frederikberg.pai.todos.page

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.todos.DeskRow
import com.frederikberg.pai.todos.TodoRowItem
import com.frederikberg.pai.todos.TodoRowLook
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.MoreButton
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.ReorderHandle
import com.frederikberg.pai.ui.kit.ReorderState
import com.frederikberg.pai.ui.kit.RowMark
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.hairlineAbove
import com.frederikberg.pai.ui.kit.reorderable
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written

/** The keys of the desk's rows in the page's list, so a dragged one stays among them. */
internal const val DESK = "desk:"

private val ROUND = 20.dp

/** The desk above the rows of a page: one line, or open with its sections, in its own order. */
internal fun LazyListScope.desk(
    rows: List<DeskRow>,
    ui: TodosPageUi,
    look: TodoRowLook,
    acts: TodosPageActions,
    drag: ReorderState,
) {
    item(key = "desk-head") { DeskHead(rows, ui, acts, Modifier.animateItem()) }
    if (!ui.deskOpen) return
    items(rows, key = { DESK + it.key }) { row ->
        val key = DESK + row.key
        val place = Modifier.reorderable(drag, key).then(if (drag.dragged == key) Modifier else Modifier.animateItem())
        when (row) {
            is DeskRow.Section -> DeskHeading(row, ui.arranging, acts, place)
            is DeskRow.Item ->
                TodoRowItem(
                    row.row,
                    look.copy(onToday = false),
                    canTick = ui.canChange(row.row),
                    onTick = { acts.onTick(row.row) },
                    onOpen = { acts.onOpen(row.row) },
                    modifier = place.onDesk().hairlineAbove(),
                    trailing =
                        if (ui.arranging) {
                            ({ ReorderHandle(drag, key, row.row.title) })
                        } else {
                            null
                        },
                )
        }
    }
    item(key = "desk-foot") { DeskFoot(ui, acts, Modifier.animateItem()) }
}

@Composable
private fun Modifier.onDesk(shape: RoundedCornerShape = RoundedCornerShape(0.dp)) =
    padding(horizontal = 16.dp).clip(shape).background(PaiColors.current.card)

@Composable
private fun DeskHead(
    rows: List<DeskRow>,
    ui: TodosPageUi,
    acts: TodosPageActions,
    modifier: Modifier,
) {
    val colors = PaiColors.current
    val open = rows.filterIsInstance<DeskRow.Item>().filterNot { it.row.done }
    val shape =
        if (ui.deskOpen) RoundedCornerShape(topStart = ROUND, topEnd = ROUND) else RoundedCornerShape(ROUND)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .padding(bottom = if (ui.deskOpen) 0.dp else 8.dp)
                .onDesk(shape)
                .clickable(role = Role.Button, onClick = acts.onDesk)
                .heightIn(min = 48.dp)
                .padding(start = 12.dp, end = if (ui.deskOpen) 0.dp else 12.dp)
                .testTag(TodosTags.DESK),
    ) {
        PaiIcon(PaiIcons.keepFill, null, tint = colors.accentText)
        Text(stringResource(R.string.todos_desk), style = PaiType.label, color = colors.on)
        val first = open.firstOrNull()?.row?.title
        val words = if (first == null || ui.deskOpen) "${open.size}" else "${open.size} · $first"
        Text(
            words,
            style = PaiType.body2,
            color = colors.on2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (ui.arranging) {
            PaiButton(stringResource(R.string.todos_arrange_done), acts.onArrange, style = PaiButtonStyle.Text)
        } else {
            RowMark(RowOpens.Here(ui.deskOpen))
            if (ui.deskOpen) {
                MoreButton(Modifier.testTag(TodosTags.DESK_MORE)) {
                    Item(stringResource(R.string.todos_arrange), PaiIcons.swapHoriz, onClick = acts.onArrange)
                    Item(stringResource(R.string.todos_clear_done), PaiIcons.taskAlt, onClick = acts.onClearDone)
                    Item(stringResource(R.string.todos_desk_fold), PaiIcons.expandLess, onClick = acts.onDesk)
                }
            }
        }
    }
}

@Composable
private fun DeskHeading(
    row: DeskRow.Section,
    arranging: Boolean,
    acts: TodosPageActions,
    modifier: Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .onDesk()
                .hairlineAbove()
                .heightIn(min = 44.dp)
                .padding(start = 16.dp, end = 4.dp),
    ) {
        Text(
            row.title,
            style = PaiType.label.written,
            color = PaiColors.current.on2,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (arranging) {
            PaiIconButton(
                PaiIcons.close,
                stringResource(R.string.todos_section_remove, row.title),
                { acts.onRemoveSection(row.key) },
                tint = PaiColors.current.on3,
            )
        } else {
            PaiIconButton(
                PaiIcons.add,
                stringResource(R.string.todos_add_to_section, row.title),
                { acts.onAddToDesk(row.key) },
                tint = PaiColors.current.on2,
            )
        }
    }
}

@Composable
private fun DeskFoot(
    ui: TodosPageUi,
    acts: TodosPageActions,
    modifier: Modifier,
) {
    val last = ui.desk.lastOrNull()?.key
    ChipRow(
        modifier
            .padding(bottom = 8.dp)
            .onDesk(RoundedCornerShape(bottomStart = ROUND, bottomEnd = ROUND))
            .hairlineAbove()
            .padding(PaddingValues(vertical = 4.dp)),
    ) {
        PaiChip(stringResource(R.string.todos_add_here), icon = PaiIcons.add) { acts.onAddToDesk(last) }
        PaiChip(stringResource(R.string.todos_new_section), icon = PaiIcons.add) { acts.onNewSection() }
    }
}
