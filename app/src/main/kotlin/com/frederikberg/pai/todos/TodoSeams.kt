package com.frederikberg.pai.todos

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.ui.PlaceholderScreen
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiSheet

// What the pages of Todos open that is built apart from them. Each is replaced by its own file; the signature stays.

/** One todo over the page: [ref] is its number or id. [onOpen] opens another one (a subtask) over it. */
@Composable
fun TodoSheetHost(
    graph: AppGraph,
    connection: Connection,
    ref: String,
    onOpen: (ref: String) -> Unit,
    nav: AppNavigator,
    onClose: () -> Unit,
) {
    PaiSheet(onClose) {
        EmptyState(PaiIcons.checklist, stringResource(R.string.todos_sheet_unavailable), "", Modifier.padding(16.dp))
    }
}

/** The sheet that leads to every view, list and tag. [onPick] gets the page as the web app names it: `v/<id>`, `l/<id>`. */
@Composable
fun GoToSheet(
    graph: AppGraph,
    connection: Connection,
    onPick: (pageKey: String) -> Unit,
    nav: AppNavigator,
    onClose: () -> Unit,
) {
    PaiSheet(onClose, title = stringResource(R.string.todos_go_to_title)) { }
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
    PlaceholderScreen(stringResource(R.string.todos_settings_title), nav::back)
}
