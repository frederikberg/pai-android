package com.frederikberg.pai.quickactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.quickactions.Placement
import com.frederikberg.pai.kit.quickactions.QuickActionArrangement
import com.frederikberg.pai.kit.quickactions.QuickItem
import com.frederikberg.pai.ui.kit.IconSquare
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.ReorderHandle
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.hairlineAbove
import com.frederikberg.pai.ui.kit.rememberReorderState
import com.frederikberg.pai.ui.kit.reorderable
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue

object QuickEditTags {
    const val DONE = "quick-done"
    const val ADD_LINK = "quick-add-link"
    const val ADD_PAGE = "quick-add-page"

    fun row(key: String) = "quick-row-$key"
}

/**
 * The tiles as three lists whose rows are dragged by their handles, also from one list into another.
 * [usable] leaves out what this person may not use.
 */
@Composable
fun QuickActionsEditScreen(
    arrangement: QuickActionArrangement,
    usable: (QuickItem) -> Boolean,
    onMove: (from: String, over: String) -> Unit,
    onEditLink: (QuickItem.Link) -> Unit,
    onRemovePage: (QuickItem.Page) -> Unit,
    onAddLink: () -> Unit,
    onAddPage: (() -> Unit)?,
    onDone: () -> Unit,
) {
    val items = arrangement.library().associateBy { it.key }
    val rows = arrangement.rows().filter { key -> items[key]?.let(usable) ?: true }
    val list = rememberLazyListState()
    val firstHeading = QuickActionArrangement.heading(Placement.Grid)
    val reorder =
        rememberReorderState(list, canMove = { _, over -> over != firstHeading && over in rows }) { from, over ->
            onMove(from as String, over as String)
        }
    PaiScaffold(
        topBar = {
            PushedBar(stringResource(R.string.quickactions_title), onDone) {
                PaiButton(
                    stringResource(R.string.quickactions_done),
                    onDone,
                    Modifier.testTag(QuickEditTags.DONE),
                    PaiButtonStyle.Text,
                )
            }
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = padding) {
            items(rows, key = { it }) { key ->
                val item = items[key]
                if (item == null) {
                    SectionLabel(
                        stringResource(sectionName(key)),
                        Modifier.testTag(QuickEditTags.row(key)),
                    )
                } else {
                    val look = item.look()
                    PaiRow(
                        title = look.title,
                        second = look.does,
                        leading = { IconSquare(look.icon, look.hue, size = 32.dp) },
                        trailing = { ReorderHandle(reorder, key, look.title) },
                        opens = if (item is QuickItem.Action) RowOpens.Nothing else RowOpens.Place,
                        modifier =
                            Modifier
                                .reorderable(reorder, key)
                                .background(PaiColors.current.card)
                                .hairlineAbove()
                                .testTag(QuickEditTags.row(key)),
                        onClick =
                            when (item) {
                                is QuickItem.Action -> null
                                is QuickItem.Link -> ({ onEditLink(item) })
                                is QuickItem.Page -> ({ onRemovePage(item) })
                            },
                    )
                }
            }
            item(key = "add-link") {
                SectionLabel("")
                PaiRow(
                    title = stringResource(R.string.quickactions_add_link),
                    leading = { IconSquare(R.drawable.ic_link_fill, PaiHue.Blue, size = 32.dp) },
                    opens = RowOpens.Place,
                    modifier = Modifier.background(PaiColors.current.card).testTag(QuickEditTags.ADD_LINK),
                    onClick = onAddLink,
                )
            }
            if (onAddPage != null) {
                item(key = "add-page") {
                    PaiRow(
                        title = stringResource(R.string.quickactions_add_page),
                        leading = { IconSquare(Sign.Todos.icon, PaiHue.Green, size = 32.dp) },
                        opens = RowOpens.Place,
                        modifier =
                            Modifier
                                .background(PaiColors.current.card)
                                .hairlineAbove()
                                .testTag(QuickEditTags.ADD_PAGE),
                        onClick = onAddPage,
                    )
                }
            }
        }
    }
}

private fun sectionName(heading: String): Int =
    when (heading) {
        QuickActionArrangement.heading(Placement.Grid) -> R.string.quickactions_section_grid
        QuickActionArrangement.heading(Placement.More) -> R.string.quickactions_section_more
        else -> R.string.quickactions_section_hidden
    }
