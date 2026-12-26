package com.frederikberg.pai.todos.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.ReportProblemEntry
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType

/** How Todos works, in one page of words; it needs no network. */
@Composable
internal fun HelpPage(nav: AppNavigator) =
    ArrangePage(stringResource(R.string.todos_help), nav::back) {
        Explained(stringResource(R.string.todos_help_intro))
        Topic(
            R.string.todos_help_todo,
            R.array.todos_help_todo_terms,
            R.array.todos_help_todo_texts,
            listOf(
                PaiIcons.draft,
                Sign.Todos.icon,
                PaiIcons.sell,
                PaiIcons.calendarMonth,
                PaiIcons.bedtime,
                PaiIcons.flag,
                Sign.Reminder.icon,
                PaiIcons.repeat,
                PaiIcons.subdirectoryArrowRight,
                PaiIcons.attachFile,
            ),
        )
        Topic(
            R.string.todos_help_places,
            R.array.todos_help_places_terms,
            R.array.todos_help_places_texts,
            listOf(PaiIcons.wbSunny, PaiIcons.keep, PaiIcons.calendarMonth, PaiIcons.taskAlt, PaiIcons.star),
        )
        Topic(
            R.string.todos_help_rings,
            R.array.todos_help_rings_terms,
            R.array.todos_help_rings_texts,
            listOf(PaiIcons.radioButtonUnchecked, PaiIcons.checkCircle, PaiIcons.block, PaiIcons.delete),
        )
        Topic(
            R.string.todos_help_search,
            R.array.todos_help_search_terms,
            R.array.todos_help_search_texts,
            icons = null,
        )
        PaiGroup(Modifier.padding(vertical = 20.dp)) { ReportProblemEntry() }
    }

/** [icons] is null for terms that are typed as they stand. */
@Composable
private fun Topic(
    title: Int,
    terms: Int,
    texts: Int,
    icons: List<Int>?,
) {
    SectionLabel(stringResource(title), inset = 4.dp)
    val said = stringArrayResource(texts)
    PaiGroup {
        stringArrayResource(terms).forEachIndexed { index, term ->
            PaiRow(
                term,
                leading = icons?.getOrNull(index)?.let { ({ PaiIcon(it, null, tint = PaiColors.current.on2) }) },
                second = said.getOrNull(index),
                secondLines = Int.MAX_VALUE,
                titleStyle = if (icons == null) PaiType.mono.copy(color = PaiColors.current.on) else PaiType.row,
            )
        }
    }
}
