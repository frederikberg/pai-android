package com.frederikberg.pai.todos

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoView
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.todos.TagColors
import com.frederikberg.pai.kit.todos.TodoIdentity
import com.frederikberg.pai.kit.todos.TodoLook
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.ui.PlaceholderScreen
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.StateDot
import com.frederikberg.pai.ui.theme.PaiColors

// What the pages of Todos open that is built apart from them. Each is replaced by its own file; the signature stays.

/** The sheet that leads to every view, list and tag. [onPick] gets the page as the web app names it: `v/<id>`, `l/<id>`. */
@Composable
fun GoToSheet(
    graph: AppGraph,
    connection: Connection,
    onPick: (pageKey: String) -> Unit,
    nav: AppNavigator,
    onClose: () -> Unit,
) {
    val store = remember(graph, connection) { graph.todosStore(connection) }
    val state by store.state.collectAsState()
    val me = state.me
    val tags = remember(me?.tags) { TagColors(me?.tags.orEmpty()) }
    PaiSheet(onClose, title = stringResource(R.string.todos_go_to_title)) { sheet ->
        Column(Modifier.padding(horizontal = 16.dp)) {
            PaiGroup {
                me?.views.orEmpty().sortedWith(compareBy({ !it.pinned }, { it.rank })).forEach { view ->
                    PlaceRow(view.name, TodoLook.of(view, tags), "v/${view.id}") { sheet.close { onPick(it) } }
                }
            }
            SectionLabel(stringResource(R.string.todos_lists), inset = 4.dp)
            PaiGroup {
                me?.lists.orEmpty().filterNot { it.archived }.forEach { list ->
                    PlaceRow(list.name, TodoLook.of(list), "l/${list.id}", "${list.counts.open}") {
                        sheet.close { onPick(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceRow(
    name: String,
    look: TodoIdentity,
    key: String,
    count: String? = null,
    onPick: (String) -> Unit,
) = PaiRow(
    name,
    Modifier.testTag(TodosTags.page(key)),
    leading = { PaiIcon(todoIcon(look.icon), null, tint = look.color.onPage) },
    value = count,
    onClick = { onPick(key) },
)

/**
 * The rows of a view of days inside its page: the days ahead (`layout` agenda) or what is done (log). [padding] is the
 * room to leave free at the end of the list, [onOpen] opens a todo's sheet.
 */
@Composable
fun TodoDaysList(
    graph: AppGraph,
    connection: Connection,
    view: TodoView,
    padding: PaddingValues,
    onOpen: (Todo) -> Unit,
) {
    EmptyState(PaiIcons.calendarMonth, stringResource(R.string.not_available_yet), "", Modifier.padding(padding))
}

/** Finding a todo by words. */
@Composable
fun TodoSearchScreen(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    PlaceholderScreen(stringResource(R.string.todos_search_title), nav::back)
}

/** The settings of the Todos app, on [page] when one is named. */
@Composable
fun TodosSettingsScreen(
    graph: AppGraph,
    connection: Connection,
    page: String?,
    nav: AppNavigator,
) {
    val store = remember(graph, connection) { graph.todosStore(connection) }
    val state by store.state.collectAsState()
    val attention = state.me?.calendarAttention == true
    PaiScaffold(topBar = { PushedBar(stringResource(R.string.todos_settings_title), nav::back) }) { free ->
        Column(Modifier.padding(free).padding(horizontal = 16.dp)) {
            PaiGroup {
                PaiRow(
                    stringResource(R.string.todos_cal_title),
                    Modifier.testTag(TodosTags.CALENDAR),
                    leading = { PaiIcon(PaiIcons.calendarMonth, null) },
                    second =
                        stringResource(
                            if (attention) R.string.todos_cal_entry_attention else R.string.todos_cal_entry_hint,
                        ),
                    trailing = { if (attention) StateDot(PaiColors.current.red.solid) },
                    opens = RowOpens.Place,
                    onClick = { nav.open(Route.TodosCalendar) },
                )
            }
        }
    }
}
