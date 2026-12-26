package com.frederikberg.pai.todos.sheet

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoQueryRequest
import com.frederikberg.pai.kit.api.listSessions
import com.frederikberg.pai.kit.api.queryTodos
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.todos.TodoParents
import com.frederikberg.pai.kit.todos.TodoRows
import com.frederikberg.pai.kit.todos.TodosState
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.todos.ring
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import kotlinx.coroutines.delay
import java.time.Instant

/** What a search on a sheet holds: null while the first answer is on its way. */
private class Found<T>(
    val items: List<T>? = null,
    val failed: Boolean = false,
)

/** Asks [ask] for what [words] find, a moment after the last key; what was found stays until the next answer. */
@Composable
private fun <T> found(
    words: String,
    ask: suspend (String) -> List<T>,
): Found<T> {
    var found by remember { mutableStateOf(Found<T>()) }
    LaunchedEffect(words) {
        if (found.items != null) delay(QUIET_MS)
        found =
            try {
                Found(ask(words))
            } catch (e: ApiError) {
                Found(found.items, failed = true)
            }
    }
    return found
}

private const val QUIET_MS = 250L

/** The todo another one goes under: those of its list first, any open one by its words. */
@Composable
fun ParentSheet(
    todo: Todo,
    state: TodosState,
    api: ApiClient,
    onPick: (Todo) -> Unit,
    onClose: () -> Unit,
) {
    val field = rememberTextFieldState()
    val words = field.text.toString().trim()
    val found =
        found(words) { typed ->
            api.queryTodos(TodoQueryRequest(TodoParents.query(typed, todo.listId), tree = "flat")).todos
        }
    PaiSheet(
        onClose,
        title = stringResource(R.string.todos_parent_title),
        subtitle = TodoRows.rowOf(todo, state).title,
        subtitleStyle = PaiType.body2.written,
    ) { sheet ->
        PaiField(
            field,
            stringResource(R.string.todos_parent_hint),
            Modifier.padding(horizontal = 16.dp).testTag(TodosTags.PARENT_FIELD),
            leadingIcon = PaiIcons.search,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        )
        val may = found.items?.filter { TodoParents.mayHold(it, todo, state) }
        Answer(found, may.isNullOrEmpty(), R.string.todos_parent_none)
        if (!may.isNullOrEmpty()) {
            if (words.isEmpty()) SectionLabel(stringResource(R.string.todos_parent_near))
            PaiGroup(Modifier.padding(start = 16.dp, end = 16.dp, top = if (words.isEmpty()) 0.dp else 12.dp)) {
                may.forEach { other ->
                    val row = TodoRows.rowOf(other, state)
                    val list =
                        state.me
                            ?.lists
                            ?.firstOrNull { it.id == other.listId }
                            ?.name
                    PaiRow(
                        row.title,
                        titleStyle = PaiType.row.written,
                        leading = { PaiIcon(PaiIcons.radioButtonUnchecked, null, tint = other.horizon.ring) },
                        second = row.parentTitle ?: list.takeIf { words.isNotEmpty() },
                        onClick = { sheet.close { onPick(other) } },
                    )
                }
            }
        }
    }
}

/** One of the person's sessions, the latest first or by its name. */
@Composable
fun SessionPickSheet(
    api: ApiClient,
    onPick: (Session) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val field = rememberTextFieldState()
    val found =
        found(field.text.toString().trim()) { typed ->
            api.listSessions(limit = SESSIONS, query = typed.ifEmpty { null }).sessions
        }
    PaiSheet(onClose, title = stringResource(R.string.todos_one_link_session)) { sheet ->
        PaiField(
            field,
            stringResource(R.string.todos_session_hint),
            Modifier.padding(horizontal = 16.dp),
            leadingIcon = PaiIcons.search,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        )
        Answer(found, found.items.isNullOrEmpty(), R.string.todos_session_none)
        found.items?.takeIf { it.isNotEmpty() }?.let { sessions ->
            PaiGroup(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                sessions.forEach { session ->
                    PaiRow(
                        session.title ?: stringResource(R.string.todos_session_untitled),
                        titleStyle = PaiType.row.written,
                        leading = { PaiIcon(Sign.Session.icon, null) },
                        second =
                            session.lastActivityAt
                                ?.let { runCatching { Instant.parse(it) }.getOrNull() }
                                ?.let { PaiTime.moment(context, it) },
                        onClick = { sheet.close { onPick(session) } },
                    )
                }
            }
        }
    }
}

private const val SESSIONS = 30

/** What stands in place of the rows: that they are on their way, that there are none, or that the server is away. */
@Composable
private fun Answer(
    found: Found<*>,
    empty: Boolean,
    none: Int,
) {
    val words =
        when {
            found.failed -> stringResource(R.string.todos_search_unreachable)
            found.items == null -> return LoadingText(Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
            empty -> stringResource(none)
            else -> return
        }
    Text(
        words,
        style = PaiType.body2,
        color = PaiColors.current.on2,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
    )
}
