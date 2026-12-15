package com.frederikberg.pai.transcript

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.transcript.BlockerBanner
import com.frederikberg.pai.kit.transcript.SessionHeader
import com.frederikberg.pai.kit.transcript.TranscriptPhase
import com.frederikberg.pai.kit.transcript.TranscriptSearch
import com.frederikberg.pai.kit.transcript.TranscriptState

object TranscriptTags {
    const val SCREEN = "transcript-screen"
    const val SEARCH = "transcript-search"
    const val SEARCH_FIELD = "transcript-search-field"
    const val SEARCH_OLDER = "transcript-search-older"
    const val SEARCH_NEWER = "transcript-search-newer"
    const val SEARCH_SUMMARY = "transcript-search-summary"
    const val NEW_BELOW = "transcript-new-below"
    const val FEEDBACK = "transcript-feedback"
    const val MENU = "transcript-menu"
    const val EXPORT = "transcript-export"
    const val RETRY = "transcript-retry"
    const val OPEN_TERMINAL = "transcript-open-terminal"
    const val SUBAGENTS = "transcript-subagents"
}

/** The kinds a search can step through instead of text, as the server names them. */
val SEARCH_KINDS =
    listOf(
        "user" to R.string.transcript_kind_user,
        "agent" to R.string.transcript_kind_agent,
        "notification" to R.string.transcript_kind_notification,
        "boundary" to R.string.transcript_kind_boundary,
        "agent_invocation" to R.string.transcript_kind_agent_invocation,
    )

/** What the screen can ask for besides the list's own callbacks. */
class TranscriptActions(
    val onBack: () -> Unit,
    val onRetry: () -> Unit,
    val onJumpToEnd: () -> Unit,
    val onAnswer: (String) -> Unit,
    val onRestart: () -> Unit,
    val onOpenMoved: () -> Unit,
    val onOpenSearch: () -> Unit,
    val onCloseSearch: () -> Unit,
    val onSearchText: (String) -> Unit,
    val onSearchKind: (String?) -> Unit,
    val onSearchOlder: () -> Unit,
    val onSearchNewer: () -> Unit,
    val onFeedback: () -> Unit,
    val onExport: () -> Unit,
    /** Opens the session's terminal; null for a session with no process of its own. */
    val onOpenTerminal: (() -> Unit)? = null,
    /** Opens the list of the subagents the session started; null while it has none. */
    val onOpenSubagents: (() -> Unit)? = null,
    /** Opens the model picker; null for a session with no model to switch. */
    val onOpenModel: (() -> Unit)? = null,
)

/** The pieces other areas draw on this screen. */
class TranscriptSlots(
    val dot: @Composable () -> Unit = {},
    val usage: @Composable () -> Unit = {},
    val itemsPin: @Composable () -> Unit = {},
    val composer: @Composable (Modifier) -> Unit = {},
)

/** One open session: its header, what it waits on, its transcript and, below it, the composer or the search bar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranscriptScreen(
    title: String,
    state: TranscriptState,
    header: SessionHeader,
    movedText: String?,
    listState: LazyListState?,
    list: ListCallbacks,
    rows: RowContext,
    actions: TranscriptActions,
    slots: TranscriptSlots,
) {
    BackHandler(enabled = state.search.open, onBack = actions.onCloseSearch)
    Scaffold(
        modifier = Modifier.testTag(TranscriptTags.SCREEN),
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = actions.onOpenSearch) {
                        Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.transcript_search))
                    }
                    IconButton(onClick = actions.onFeedback, modifier = Modifier.testTag(TranscriptTags.FEEDBACK)) {
                        Icon(
                            Icons.Filled.FavoriteBorder,
                            contentDescription = stringResource(R.string.transcript_feedback),
                        )
                    }
                    Overflow(actions)
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            SessionHeaderStrip(header, slots.dot, slots.usage, onModel = actions.onOpenModel)
            movedText?.let { MovedMarker(it, actions.onOpenMoved) }
            BlockerBanner.of(header.state, header.blocker)?.let {
                BlockerBannerView(
                    it,
                    state.answeringKey,
                    state.restarting,
                    actions.onAnswer,
                    actions.onRestart,
                    actions.onOpenTerminal,
                )
            }
            header.deliveryFailure?.let { DeliveryFailureBanner(it, actions.onOpenTerminal) }
            slots.itemsPin()
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (val phase = state.phase) {
                    TranscriptPhase.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    is TranscriptPhase.Failed ->
                        Column(
                            Modifier.align(Alignment.Center).padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(phase.message)
                            Button(onClick = actions.onRetry, modifier = Modifier.testTag(TranscriptTags.RETRY)) {
                                Text(stringResource(R.string.transcript_retry))
                            }
                        }
                    TranscriptPhase.Gone ->
                        Text(
                            stringResource(R.string.transcript_gone),
                            Modifier.align(Alignment.Center).padding(24.dp),
                        )
                    TranscriptPhase.Ready ->
                        if (listState != null) {
                            TranscriptList(state, listState, list, rows, Modifier.fillMaxSize())
                            NewBelow(state, actions.onJumpToEnd, Modifier.align(Alignment.BottomEnd).padding(12.dp))
                        }
                }
            }
            if (state.search.open) {
                SearchBar(state.search, actions)
            } else {
                slots.composer(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Overflow(actions: TranscriptActions) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag(TranscriptTags.MENU)) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.transcript_more))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            actions.onOpenTerminal?.let { openTerminal ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.transcript_open_terminal)) },
                    onClick = {
                        open = false
                        openTerminal()
                    },
                    modifier = Modifier.testTag(TranscriptTags.OPEN_TERMINAL),
                )
            }
            actions.onOpenSubagents?.let { openSubagents ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.transcript_subagents)) },
                    onClick = {
                        open = false
                        openSubagents()
                    },
                    modifier = Modifier.testTag(TranscriptTags.SUBAGENTS),
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.transcript_export)) },
                onClick = {
                    open = false
                    actions.onExport()
                },
                modifier = Modifier.testTag(TranscriptTags.EXPORT),
            )
        }
    }
}

/** Away from the end, the way back to it, saying how much arrived meanwhile. */
@Composable
private fun NewBelow(
    state: TranscriptState,
    onJump: () -> Unit,
    modifier: Modifier,
) {
    if (state.following) return
    SmallFloatingActionButton(onClick = onJump, modifier = modifier.testTag(TranscriptTags.NEW_BELOW)) {
        Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.transcript_to_end))
            if (state.newCount > 0) Text(stringResource(R.string.transcript_new_below, state.newCount))
        }
    }
}

/** The find bar, in the composer's place while a search is open. */
@Composable
private fun SearchBar(
    search: TranscriptSearch,
    actions: TranscriptActions,
) {
    var kinds by remember { mutableStateOf(false) }
    // The field keeps its own text while it is typed into; the store only hears about it.
    var text by remember { mutableStateOf(search.query) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).testTag(TranscriptTags.SEARCH)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    actions.onSearchText(it)
                },
                singleLine = true,
                placeholder = {
                    val kind = SEARCH_KINDS.firstOrNull { it.first == search.kind }
                    Text(
                        if (kind != null) {
                            stringResource(R.string.transcript_search_showing, stringResource(kind.second))
                        } else {
                            stringResource(R.string.transcript_search_hint)
                        },
                    )
                },
                modifier = Modifier.weight(1f).testTag(TranscriptTags.SEARCH_FIELD),
            )
            Box {
                IconButton(onClick = { kinds = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.transcript_search_kinds))
                }
                DropdownMenu(expanded = kinds, onDismissRequest = { kinds = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.transcript_search_text)) }, onClick = {
                        kinds = false
                        text = ""
                        actions.onSearchKind(null)
                    })
                    SEARCH_KINDS.forEach { (kind, label) ->
                        DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = {
                            kinds = false
                            text = ""
                            actions.onSearchKind(kind)
                        })
                    }
                }
            }
            IconButton(onClick = actions.onCloseSearch) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.transcript_search_close))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val line =
                when {
                    search.loading -> stringResource(R.string.transcript_search_loading)
                    search.error != null -> search.error
                    else -> search.summary
                }
            Text(
                line.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color =
                    if (search.error !=
                        null
                    ) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                modifier = Modifier.weight(1f).padding(start = 8.dp).testTag(TranscriptTags.SEARCH_SUMMARY),
            )
            IconButton(
                onClick = actions.onSearchOlder,
                enabled = search.current > 0,
                modifier = Modifier.testTag(TranscriptTags.SEARCH_OLDER),
            ) {
                Icon(
                    Icons.Filled.KeyboardArrowUp,
                    contentDescription = stringResource(R.string.transcript_search_older),
                )
            }
            IconButton(
                onClick = actions.onSearchNewer,
                enabled = search.current in 0 until search.hits.lastIndex,
                modifier = Modifier.testTag(TranscriptTags.SEARCH_NEWER),
            ) {
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.transcript_search_newer),
                )
            }
        }
    }
}
