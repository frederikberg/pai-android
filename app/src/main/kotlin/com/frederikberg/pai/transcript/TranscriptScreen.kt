package com.frederikberg.pai.transcript

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.kit.transcript.DeliveryProblem
import com.frederikberg.pai.kit.transcript.SessionHeader
import com.frederikberg.pai.kit.transcript.TranscriptPhase
import com.frederikberg.pai.kit.transcript.TranscriptRow
import com.frederikberg.pai.kit.transcript.TranscriptSearch
import com.frederikberg.pai.kit.transcript.TranscriptState
import com.frederikberg.pai.sessions.KindMark
import com.frederikberg.pai.sessions.NoMemoryMark
import com.frederikberg.pai.sessions.StateSignMark
import com.frederikberg.pai.ui.AppsButton
import com.frederikberg.pai.ui.kit.CountBadge
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.PaiCircleButton
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiMenu
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.StateDot
import com.frederikberg.pai.ui.kit.StateRing
import com.frederikberg.pai.ui.kit.focusWhenShown
import com.frederikberg.pai.ui.kit.isLargeText
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import com.frederikberg.pai.usage.MonthSays
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant

object TranscriptTags {
    const val SCREEN = "transcript-screen"
    const val TITLE = "transcript-title"
    const val STATUS = "transcript-status"
    const val SEARCH = "transcript-search"
    const val SEARCH_FIELD = "transcript-search-field"
    const val SEARCH_OLDER = "transcript-search-older"
    const val SEARCH_NEWER = "transcript-search-newer"
    const val SEARCH_SUMMARY = "transcript-search-summary"
    const val NEW_BELOW = "transcript-new-below"
    const val MENU = "transcript-menu"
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
    /** Opens the sheet with everything that can be done with the session. */
    val onMenu: () -> Unit,
    val onCloseSearch: () -> Unit,
    val onSearchText: (String) -> Unit,
    val onSearchKind: (String?) -> Unit,
    val onSearchOlder: () -> Unit,
    val onSearchNewer: () -> Unit,
    val banners: BannerActions,
)

/** The pieces other areas draw on this screen. */
class TranscriptSlots(
    val itemsPin: @Composable () -> Unit = {},
    val composer: @Composable (Modifier) -> Unit = {},
)

/** One open session: its name and state, what it waits on, the conversation and, below it, the composer. */
@Composable
fun TranscriptScreen(
    title: String,
    state: TranscriptState,
    header: SessionHeader,
    moved: Moved?,
    /** A message of the person the session did not take. */
    delivery: DeliveryProblem? = null,
    listState: LazyListState?,
    list: ListCallbacks,
    rows: RowContext,
    actions: TranscriptActions,
    slots: TranscriptSlots,
    /** When the turn now being answered began; the bar counts from it. */
    turnBegan: Instant? = null,
    /** What a guest should know of their month in an ultra-fast session, beside the state. */
    month: MonthSays? = null,
) {
    BackHandler(enabled = state.search.open, onBack = actions.onCloseSearch)
    PaiScaffold(
        modifier = Modifier.testTag(TranscriptTags.SCREEN),
        topBar = {
            if (state.search.open) {
                SearchBar(state.search, actions)
            } else {
                PushedBar(
                    actions.onBack,
                    actions = {
                        AppsButton()
                        PaiIconButton(
                            PaiIcons.moreVert,
                            stringResource(R.string.transcript_more),
                            actions.onMenu,
                            Modifier.testTag(TranscriptTags.MENU),
                        )
                    },
                ) { Title(title, header, turnBegan, month, actions.onMenu) }
            }
        },
        // The keyboard belongs to the search while it is open, and the conversation gets the composer's room.
        bottomBar = if (state.search.open) null else ({ slots.composer(Modifier.fillMaxWidth()) }),
    ) { padding ->
        Column(Modifier.fillMaxSize()) {
            SessionBanners(header, delivery, moved, state.answeringKey, state.restarting, actions.banners)
            slots.itemsPin()
            Box(Modifier.weight(1f).fillMaxWidth()) {
                // What the person sent stays in sight while the conversation itself cannot be read.
                if (state.phase != TranscriptPhase.Ready) {
                    Column(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .fillMaxWidth()
                            .zIndex(1f)
                            .background(PaiColors.current.bg),
                    ) { state.rows.filterIsInstance<TranscriptRow.Pending>().forEach { TranscriptRowView(it, rows) } }
                }
                when (val phase = state.phase) {
                    TranscriptPhase.Loading -> LoadingText()
                    is TranscriptPhase.Failed ->
                        EmptyState(
                            PaiIcons.wifiOff,
                            stringResource(R.string.transcript_failed_title),
                            phase.message,
                            action = NoticeAction(stringResource(R.string.transcript_retry), actions.onRetry),
                        )
                    TranscriptPhase.Gone ->
                        EmptyState(
                            Sign.Session.icon,
                            stringResource(R.string.transcript_gone_title),
                            stringResource(R.string.transcript_gone),
                        )
                    TranscriptPhase.Ready ->
                        if (listState != null) {
                            TranscriptList(state, listState, list, rows, Modifier.fillMaxSize())
                            val room = if (state.search.open) padding.calculateBottomPadding() else 0.dp
                            NewBelow(
                                state,
                                actions.onJumpToEnd,
                                Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 8.dp + room),
                            )
                        }
                }
            }
        }
    }
}

/** The session's name over its state; a tap opens what the three dots open. */
@Composable
private fun Title(
    title: String,
    header: SessionHeader,
    turnBegan: Instant?,
    month: MonthSays?,
    onOpen: () -> Unit,
) {
    Column(
        Modifier
            .clip(PaiShapes.chip)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .testTag(TranscriptTags.TITLE),
    ) {
        Text(
            title,
            style = PaiType.row.written.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
            color = PaiColors.current.on,
            maxLines = if (isLargeText()) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        Status(header, turnBegan, month)
    }
}

private class StatusLook(
    val dot: Color,
    val text: String,
    val ink: Color,
    val strong: Boolean = false,
)

@Composable
private fun Status(
    header: SessionHeader,
    turnBegan: Instant?,
    month: MonthSays?,
) {
    val colors = PaiColors.current
    val look =
        when (header.displayState) {
            DisplayState.Starting ->
                StatusLook(PaiColors.roles.dotStarting, stringResource(R.string.sessions_state_starting), colors.on2)
            DisplayState.Working -> {
                val word = stringResource(R.string.sessions_state_working)
                val time = turnBegan?.let { runningFor(it) }
                StatusLook(
                    PaiColors.roles.dotWorking,
                    time?.let { stringResource(R.string.transcript_joined, word, it) } ?: word,
                    colors.on2,
                )
            }
            DisplayState.Done ->
                StatusLook(colors.green.solid, stringResource(R.string.sessions_state_done), colors.on2)
            DisplayState.Blocked ->
                StatusLook(
                    colors.amber.solid,
                    stringResource(R.string.sessions_state_blocked),
                    colors.amber.text,
                    strong = true,
                )
            DisplayState.Error ->
                StatusLook(
                    colors.red.solid,
                    stringResource(R.string.sessions_state_error),
                    colors.red.text,
                    strong = true,
                )
            DisplayState.Closed ->
                StatusLook(colors.outline, stringResource(R.string.sessions_state_closed), colors.on2)
            else -> return
        }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.testTag(TranscriptTags.STATUS),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (header.displayState == DisplayState.Working) StateRing(look.dot) else StateDot(look.dot)
            StateSignMark(header.displayState, size = 14.dp)
            Text(
                look.text,
                style = if (look.strong) PaiType.meta.copy(fontWeight = FontWeight.SemiBold) else PaiType.meta,
                color = look.ink,
                maxLines = if (isLargeText()) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (header.ultrafast) {
            if (month == null) {
                KindMark()
            } else {
                val ink = PaiColors.roles.paceText(month.level)
                KindMark(month.words, ink, ink.copy(alpha = MARK_TINT), PaiShapes.chip)
            }
        }
        if (header.noMemory) NoMemoryMark()
    }
}

private const val MARK_TINT = 0.14f

/**
 * "0:12", "59:09": the time since [since], counted as text once a second; null from an hour on. Work that long went on
 * by itself since, and a clock of hours says nothing of what is being done now.
 */
@Composable
private fun runningFor(since: Instant): String? {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val seconds = Duration.between(since, Instant.ofEpochMilli(now)).seconds.coerceAtLeast(0)
    val counts = seconds < HOUR_S
    LaunchedEffect(since, counts) {
        while (counts) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }
    return if (counts) "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}" else null
}

private const val HOUR_S = 3_600L

/** Away from the end, the way back to it, with how much was said meanwhile. */
@Composable
private fun NewBelow(
    state: TranscriptState,
    onJump: () -> Unit,
    modifier: Modifier,
) {
    if (state.following) return
    val colors = PaiColors.current
    val name =
        if (state.newCount > 0) {
            stringResource(R.string.transcript_to_end_new, state.newCount)
        } else {
            stringResource(R.string.transcript_to_end)
        }
    Box(modifier) {
        PaiCircleButton(
            PaiIcons.arrowDownward,
            name,
            onJump,
            Modifier.testTag(TranscriptTags.NEW_BELOW),
            size = 40.dp,
            fill = colors.accentContainer,
            tint = colors.onAccentContainer,
        )
        if (state.newCount > 0) CountBadge(state.newCount, Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp))
    }
}

/** The bar while a search is open: the field, the way through what was found, and which of it is shown. */
@Composable
private fun SearchBar(
    search: TranscriptSearch,
    actions: TranscriptActions,
) {
    var kinds by remember { mutableStateOf(false) }
    val kind = SEARCH_KINDS.firstOrNull { it.first == search.kind }
    Column(Modifier.testTag(TranscriptTags.SEARCH)) {
        PushedBar(
            actions.onCloseSearch,
            actions = {
                Box {
                    PaiIconButton(PaiIcons.tune, stringResource(R.string.transcript_search_kinds), { kinds = true })
                    PaiMenu(kinds, { kinds = false }) {
                        Item(
                            stringResource(R.string.transcript_search_text),
                            PaiIcons.search,
                        ) { actions.onSearchKind(null) }
                        SEARCH_KINDS.forEach { (id, label) ->
                            Item(stringResource(label), if (id == search.kind) PaiIcons.check else Sign.Session.icon) {
                                actions.onSearchKind(id)
                            }
                        }
                    }
                }
            },
        ) {
            PaiField(
                search.query,
                actions.onSearchText,
                kind?.let { stringResource(R.string.transcript_search_showing, stringResource(it.second)) }
                    ?: stringResource(R.string.transcript_search_hint),
                Modifier.focusWhenShown().testTag(TranscriptTags.SEARCH_FIELD),
                revision = search.kind,
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val line =
                when {
                    search.loading -> stringResource(R.string.transcript_search_loading)
                    search.error != null -> search.error
                    search.query.isBlank() && search.kind == null -> null
                    search.hits.isEmpty() -> stringResource(R.string.transcript_search_none)
                    search.capped ->
                        stringResource(R.string.transcript_search_place_capped, search.current + 1, search.total)
                    else -> stringResource(R.string.transcript_search_place, search.current + 1, search.total)
                }
            Text(
                line.orEmpty(),
                style = PaiType.body2,
                color = if (search.error != null) PaiColors.current.red.text else PaiColors.current.on2,
                modifier = Modifier.weight(1f).testTag(TranscriptTags.SEARCH_SUMMARY),
            )
            PaiIconButton(
                PaiIcons.expandLess,
                stringResource(R.string.transcript_search_older),
                actions.onSearchOlder,
                Modifier.testTag(TranscriptTags.SEARCH_OLDER),
                enabled = search.current > 0,
            )
            PaiIconButton(
                PaiIcons.expandMore,
                stringResource(R.string.transcript_search_newer),
                actions.onSearchNewer,
                Modifier.testTag(TranscriptTags.SEARCH_NEWER),
                enabled = search.current in 0 until search.hits.lastIndex,
            )
        }
    }
}
