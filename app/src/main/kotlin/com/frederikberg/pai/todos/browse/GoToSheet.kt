package com.frederikberg.pai.todos.browse

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.todos.TodoPlace
import com.frederikberg.pai.kit.todos.TodoPlaces
import com.frederikberg.pai.kit.todos.createList
import com.frederikberg.pai.kit.todos.mine
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.todos.onPage
import com.frederikberg.pai.todos.settings.NewNameSheet
import com.frederikberg.pai.todos.todoBrowseStore
import com.frederikberg.pai.todos.todoIcon
import com.frederikberg.pai.todos.todosStore
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written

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
    val browse = remember(graph, connection) { graph.todoBrowseStore(connection) }
    val state by store.state.collectAsState()
    val found by browse.state.collectAsState()
    LaunchedEffect(browse) { browse.loadCounts() }
    val places =
        remember(state.me, state.drawn, found.counts, found.broken) {
            TodoPlaces.of(state.mine, found.counts, found.broken)
        }
    var naming by rememberSaveable { mutableStateOf(false) }
    if (naming) {
        NewNameSheet(
            stringResource(R.string.todos_new_list),
            stringResource(R.string.todos_new_list_hint),
            stringResource(R.string.todos_new_list_text),
            stringResource(R.string.todos_new_list_make),
            {
                onPick("l/${store.createList(it)}")
                onClose()
            },
            onClose,
        )
        return
    }
    GoToContent(
        places,
        onPick,
        onNewList = { naming = true },
        onSettings = { nav.open(Route.TodosSettings()) },
        onClose,
    )
}

@Composable
internal fun GoToContent(
    places: TodoPlaces,
    onPick: (String) -> Unit,
    onNewList: () -> Unit,
    onSettings: () -> Unit,
    onClose: () -> Unit,
) {
    val typed = rememberTextFieldState()
    PaiSheet(onClose, title = stringResource(R.string.todos_go_to_title)) { sheet ->
        val pick = { place: TodoPlace -> sheet.close { onPick(place.key) } }
        val words = typed.text.toString()
        val hits = remember(places, words) { places.find(words) }
        val settings = stringResource(R.string.todos_settings_title)
        val settingsFit = settings.contains(words.trim(), ignoreCase = true)
        Column(Modifier.padding(horizontal = 16.dp).testTag(TodosTags.GO_TO)) {
            PaiField(
                typed,
                stringResource(R.string.todos_go_to_hint),
                Modifier.testTag(TodosTags.GO_TO_FIELD),
                leadingIcon = PaiIcons.search,
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Go,
                    ),
                onKeyboardAction = { if (words.isNotBlank()) hits.firstOrNull()?.let(pick) },
            )
            if (words.isBlank()) {
                Places(R.string.todos_favourites, places.favourites, pick)
                Places(R.string.todos_more_views, places.moreViews, pick)
                Places(R.string.todos_lists, places.lists, pick) {
                    PaiRow(
                        stringResource(R.string.todos_new_list),
                        Modifier.testTag(TodosTags.NEW_LIST),
                        leading = { PaiIcon(PaiIcons.add, null, tint = PaiColors.current.accentText) },
                        titleStyle = PaiType.row.copy(color = PaiColors.current.accentText),
                        onClick = onNewList,
                    )
                }
                Places(R.string.todos_tags, places.tags, pick, nested = true)
            } else if (hits.isNotEmpty()) {
                Places(null, hits, pick)
            } else if (!settingsFit) {
                Text(
                    stringResource(R.string.todos_go_to_none),
                    style = PaiType.body2,
                    color = PaiColors.current.on2,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 16.dp),
                )
            }
            if (settingsFit) {
                PaiGroup(Modifier.padding(vertical = 16.dp)) {
                    PaiRow(
                        settings,
                        leading = { PaiIcon(Sign.Settings.icon, null, tint = PaiColors.current.on2) },
                        opens = RowOpens.Place,
                        onClick = { sheet.close(onSettings) },
                    )
                }
            }
        }
    }
}

@Composable
private fun Places(
    title: Int?,
    places: List<TodoPlace>,
    onPick: (TodoPlace) -> Unit,
    nested: Boolean = false,
    last: (@Composable () -> Unit)? = null,
) {
    if (places.isEmpty() && last == null) return
    if (title != null) SectionLabel(stringResource(title), inset = 4.dp)
    PaiGroup(if (title == null) Modifier.padding(top = 12.dp) else Modifier) {
        places.forEach { place -> PlaceRow(place, nested) { onPick(place) } }
        last?.invoke()
    }
}

/** A view, a list or a tag with its symbol and how many open todos it holds. */
@Composable
internal fun PlaceRow(
    place: TodoPlace,
    nested: Boolean = false,
    onPick: () -> Unit,
) = PaiRow(
    if (nested) place.short else place.name,
    Modifier.testTag(TodosTags.page(place.key)),
    leading = {
        PaiIcon(
            todoIcon(place.look.icon),
            null,
            Modifier.padding(start = if (nested) 20.dp * place.depth else 0.dp),
            tint = place.look.color.onPage,
        )
    },
    titleIcon = if (place.locked) PaiIcons.lock else null,
    titleStyle = PaiType.row.written,
    second = place.broken?.let { stringResource(R.string.todos_view_broken) },
    value = place.count?.toString(),
    onClick = onPick,
)
