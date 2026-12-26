package com.frederikberg.pai.todos.page

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.ui.kit.ActionTile
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.hairlineAbove
import com.frederikberg.pai.ui.kit.isLargeText
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType

/** What can be done to every chosen todo at once. */
enum class BulkButton { Done, When, Move, Tags, Desk, Delete }

/** In place of the navigation bar while todos are chosen: how many, and what to do with them. */
@Composable
internal fun SelectionBar(
    count: Int,
    onAct: (BulkButton) -> Unit,
    onAll: () -> Unit,
    onEnd: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(PaiColors.current.card)
            .hairlineAbove()
            .padding(bottom = 12.dp)
            .testTag(TodosTags.SELECTION),
    ) {
        Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            PaiIconButton(PaiIcons.close, stringResource(R.string.todos_select_end), onEnd)
            Text(
                pluralStringResource(R.plurals.todos_selected, count, count),
                style = PaiType.row,
                color = PaiColors.current.on,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
            PaiButton(stringResource(R.string.todos_select_all), onAll, style = PaiButtonStyle.Text)
        }
        if (count > 0) {
            val tiles =
                listOf(
                    Triple(BulkButton.Done, PaiIcons.taskAlt, R.string.todos_bulk_done),
                    Triple(BulkButton.When, PaiIcons.calendarMonth, R.string.todos_when),
                    Triple(BulkButton.Move, PaiIcons.moveItem, R.string.todos_bulk_move),
                    Triple(BulkButton.Tags, PaiIcons.sell, R.string.todos_tags),
                    Triple(BulkButton.Desk, PaiIcons.keep, R.string.todos_desk),
                    Triple(BulkButton.Delete, PaiIcons.delete, R.string.todos_bulk_delete),
                ).map { (what, icon, words) ->
                    ActionTile(
                        icon,
                        stringResource(words),
                        { onAct(what) },
                        Modifier.testTag(TodosTags.bulk(what.name)),
                    )
                }
            SelectionTiles(tiles)
        }
    }
}

@Composable
private fun SelectionTiles(tiles: List<ActionTile>) {
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        maxItemsInEachRow = if (isLargeText()) 3 else 6,
    ) {
        tiles.forEach { tile ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier =
                    tile.modifier
                        .weight(1f)
                        .clip(PaiShapes.field)
                        .clickable(role = Role.Button, onClick = tile.onClick)
                        .heightIn(min = 56.dp)
                        .padding(vertical = 8.dp),
            ) {
                PaiIcon(tile.icon, null, tint = PaiColors.current.on)
                Text(tile.text, style = PaiType.meta, color = PaiColors.current.on, maxLines = 1)
            }
        }
    }
}
