package com.frederikberg.pai.todos.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.TodosMe
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.todos.Settled
import com.frederikberg.pai.kit.todos.TodoBrowseStore
import com.frederikberg.pai.kit.todos.TodoColor
import com.frederikberg.pai.kit.todos.TodoIdentity
import com.frederikberg.pai.kit.todos.TodosStore
import com.frederikberg.pai.kit.todos.mine
import com.frederikberg.pai.todos.ICONS
import com.frederikberg.pai.todos.TodoActions
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.todos.colors
import com.frederikberg.pai.todos.onPage
import com.frederikberg.pai.todos.rememberTodoActions
import com.frederikberg.pai.todos.todoBrowseStore
import com.frederikberg.pai.todos.todosStore
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRadio
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiTimeInput
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.focusWhenShown
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.launch

/** What every page of Todos' settings works with. */
internal class Arranging(
    val graph: AppGraph,
    val store: TodosStore,
    val browse: TodoBrowseStore,
    /** The person's lists, tags, views and settings with their own changes in them. */
    val me: TodosMe?,
    val actions: TodoActions,
    private val waiting: String,
    /** Reads [me] again; null unless the first read failed. */
    val retry: (() -> Unit)?,
) {
    /** Says [words] with an Undo once the server took [changeId]; a refusal is said by the page. */
    fun said(
        words: String,
        changeId: String?,
    ) {
        if (changeId == null) return
        graph.appScope.launch {
            when (store.settle(changeId)) {
                is Settled.Taken -> actions.said(words, changeId)
                Settled.Waiting -> graph.notices.show(waiting)
                is Settled.Refused -> Unit
            }
        }
    }
}

/** [saysRefusals] is false for a page that shows the reason beside what was typed. */
@Composable
internal fun rememberArranging(
    graph: AppGraph,
    connection: Connection,
    saysRefusals: Boolean = true,
): Arranging {
    val store = remember(graph, connection) { graph.todosStore(connection) }
    val browse = remember(graph, connection) { graph.todoBrowseStore(connection) }
    val state by store.state.collectAsState()
    val actions = rememberTodoActions(graph, connection)
    val waiting = LocalResources.current.getString(R.string.todos_saved_here)
    LaunchedEffect(store) { store.loadMe() }
    if (saysRefusals) {
        LaunchedEffect(state.notice) {
            state.notice?.let {
                graph.notices.show(it)
                store.noticeShown()
            }
        }
    }
    val me = remember(state.me, state.drawn) { state.mine }
    val failed = me == null && state.meFailed
    return remember(me, actions, failed) {
        val retry = { graph.appScope.launch { store.loadMe() } }
        Arranging(graph, store, browse, me, actions, waiting, if (failed) ({ retry() }) else null)
    }
}

/** A page of Todos' settings; [ready] is false until the person's lists and settings were read once, [retry] set when that failed. */
@Composable
internal fun ArrangePage(
    title: String,
    onBack: () -> Unit,
    ready: Boolean = true,
    retry: (() -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) = PaiScaffold(
    topBar = { PushedBar(title, onBack, actions = actions) },
    bottomBar = bottomBar,
) { free ->
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(free)
            .padding(horizontal = 16.dp)
            .testTag(TodosTags.ARRANGE),
    ) { if (ready) content() else NotRead(retry) }
}

/** In place of a page whose content is still on its way, or did not come. */
@Composable
internal fun NotRead(retry: (() -> Unit)?) {
    if (retry == null) return LoadingText()
    EmptyState(
        PaiIcons.cloud,
        stringResource(R.string.todos_load_failed),
        stringResource(R.string.todos_failed_text),
        action = NoticeAction(stringResource(R.string.todos_retry), retry),
    )
}

/** A sentence under a group that says what it does. */
@Composable
internal fun Explained(text: String) =
    Text(
        text,
        style = PaiType.body2,
        color = PaiColors.current.on2,
        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 12.dp),
    )

/**
 * A name that is saved with Done on the keyboard and when the page is left. [id] is the thing it names: its text is
 * the person's from the first letter on, whatever arrives meanwhile.
 */
@Composable
internal fun NameField(
    id: String,
    name: String,
    placeholder: String,
    onName: (String) -> Unit,
) {
    val field = androidx.compose.runtime.key(id) { rememberTextFieldState(name) }
    val save by rememberUpdatedState(onName)
    DisposableEffect(id) { onDispose { save(field.text.toString()) } }
    PaiField(
        field,
        placeholder,
        Modifier.testTag(TodosTags.NAME),
        label = stringResource(R.string.todos_name),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        onKeyboardAction = {
            save(field.text.toString())
            it()
        },
    )
}

/** One of a few or of many: [options] are the values with their words. */
@Composable
internal fun <T> ChoiceSheet(
    title: String,
    options: List<Pair<T, String>>,
    chosen: T,
    onPick: (T) -> Unit,
    onClose: () -> Unit,
    hints: Map<T, String> = emptyMap(),
) = PaiSheet(onClose, title = title) { sheet ->
    PaiGroup(Modifier.padding(horizontal = 16.dp)) {
        options.forEach { (value, words) ->
            PaiRow(
                words,
                second = hints[value],
                secondLines = 4,
                trailing = { PaiRadio(value == chosen) },
                onClick = { sheet.close { onPick(value) } },
            )
        }
    }
}

/** A time of day as `HH:mm`, typed as two numbers. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeSheet(
    title: String,
    time: String,
    onPick: (String) -> Unit,
    onClose: () -> Unit,
) {
    val state =
        rememberTimePickerState(
            time.substringBefore(':').toIntOrNull() ?: 0,
            time.substringAfter(':').take(2).toIntOrNull() ?: 0,
        )
    PaiSheet(
        onClose,
        title = title,
        footer = { sheet ->
            PaiButton(
                stringResource(R.string.todos_pick_done),
                { sheet.close { onPick("%02d:%02d".format(state.hour, state.minute)) } },
                Modifier.fillMaxWidth().testTag(TodosTags.PICK_DONE),
            )
        },
    ) {
        Box(
            Modifier.fillMaxWidth().padding(vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) { PaiTimeInput(state) }
    }
}

/** A name for something new; [onName] gets it once the sheet is gone. */
@Composable
internal fun NewNameSheet(
    title: String,
    hint: String,
    text: String,
    button: String,
    onName: (String) -> Unit,
    onClose: () -> Unit,
) {
    val name = rememberTextFieldState()
    PaiSheet(
        onClose,
        title = title,
        footer = { sheet ->
            PaiButton(
                button,
                { sheet.close { onName(name.text.toString()) } },
                Modifier.fillMaxWidth().testTag(TodosTags.PICK_DONE),
                enabled = name.text.isNotBlank(),
            )
        },
    ) { sheet ->
        Column(Modifier.padding(horizontal = 16.dp)) {
            PaiField(
                name,
                hint,
                Modifier.focusWhenShown().testTag(TodosTags.NAME),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                onKeyboardAction = { if (name.text.isNotBlank()) sheet.close { onName(name.text.toString()) } },
            )
            Explained(text)
        }
    }
}

/** The rows for how a list or a view looks; null chosen is what its name or kind gives. */
@Composable
internal fun LookRows(
    look: TodoIdentity,
    onColor: () -> Unit,
    onIcon: () -> Unit,
) {
    ColorRow(look.color, onColor)
    PaiRow(
        stringResource(R.string.todos_symbol),
        Modifier.testTag(TodosTags.SYMBOL),
        leading = { PaiIcon(ICONS[look.icon] ?: Sign.Todos.icon, null, tint = look.color.onPage) },
        value = iconName(look.icon),
        opens = com.frederikberg.pai.ui.kit.RowOpens.Place,
        onClick = onIcon,
    )
}

@Composable
internal fun ColorRow(
    color: TodoColor,
    onColor: () -> Unit,
) = PaiRow(
    stringResource(R.string.todos_colour),
    Modifier.testTag(TodosTags.COLOUR),
    leading = { Box(Modifier.size(24.dp).clip(CircleShape).background(color.colors.solid)) },
    value = colorName(color),
    opens = com.frederikberg.pai.ui.kit.RowOpens.Place,
    onClick = onColor,
)

@Composable
private fun colorName(color: TodoColor) = stringArrayResource(R.array.todos_colours)[color.ordinal]

@Composable
private fun iconName(key: String) =
    stringArrayResource(R.array.todos_symbols).getOrNull(ICONS.keys.indexOf(key)).orEmpty()

/** The colours the web app offers, in its order; [auto] says what happens without a choice. */
@Composable
internal fun ColorSheet(
    chosen: TodoColor?,
    auto: String,
    onPick: (TodoColor?) -> Unit,
    onClose: () -> Unit,
) = PaiSheet(onClose, title = stringResource(R.string.todos_colour)) { sheet ->
    PaiGroup(Modifier.padding(horizontal = 16.dp)) {
        PaiRow(auto, trailing = { PaiRadio(chosen == null) }, onClick = { sheet.close { onPick(null) } })
    }
    Swatches {
        TodoColor.entries.forEach { color ->
            Swatch(color == chosen, colorName(color), { sheet.close { onPick(color) } }) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(color.colors.solid))
            }
        }
    }
}

@Composable
internal fun IconSheet(
    chosen: String?,
    color: TodoColor,
    auto: String,
    onPick: (String?) -> Unit,
    onClose: () -> Unit,
) = PaiSheet(onClose, title = stringResource(R.string.todos_symbol)) { sheet ->
    PaiGroup(Modifier.padding(horizontal = 16.dp)) {
        PaiRow(auto, trailing = { PaiRadio(chosen == null) }, onClick = { sheet.close { onPick(null) } })
    }
    Swatches {
        ICONS.forEach { (key, icon) ->
            Swatch(key == chosen, iconName(key), { sheet.close { onPick(key) } }) {
                PaiIcon(icon, null, tint = color.onPage, size = 26.dp)
            }
        }
    }
}

@Composable
private fun Swatches(content: @Composable () -> Unit) =
    FlowRow(
        Modifier.fillMaxWidth().padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) { content() }

@Composable
private fun Swatch(
    chosen: Boolean,
    name: String,
    onPick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .size(52.dp)
            .clip(shape)
            .then(if (chosen) Modifier.border(2.dp, PaiColors.current.accentText, shape) else Modifier)
            .clickable(role = Role.RadioButton, onClick = onPick)
            .semantics {
                contentDescription = name
                selected = chosen
            },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** The margins of what stands in a sheet beside a group. */
internal fun Modifier.sheetMargin() = padding(horizontal = 16.dp)

internal fun Modifier.belowField() = padding(top = 12.dp)
