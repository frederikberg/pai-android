package com.frederikberg.pai.reports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.composer.ComposerPanel
import com.frederikberg.pai.composer.ComposerTarget
import com.frederikberg.pai.composer.NotDrivable
import com.frederikberg.pai.composer.ResumeBar
import com.frederikberg.pai.composer.composerHub
import com.frederikberg.pai.composer.goesAlong
import com.frederikberg.pai.composer.newSessionStore
import com.frederikberg.pai.composer.sayTakenOff
import com.frederikberg.pai.contract.DynamicReport
import com.frederikberg.pai.contract.UserRole
import com.frederikberg.pai.dictation.dictation
import com.frederikberg.pai.kit.composer.CatalogState
import com.frederikberg.pai.kit.composer.GoingAlong
import com.frederikberg.pai.kit.composer.GuestSpaces
import com.frederikberg.pai.kit.composer.NewSessionRules
import com.frederikberg.pai.kit.composer.SessionActionResult
import com.frederikberg.pai.kit.composer.Thing
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.openitems.AddToMessage
import com.frederikberg.pai.kit.reports.ReportOwnerState
import com.frederikberg.pai.kit.reports.ReportViewerStore
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.openitems.AddToMessageButton
import com.frederikberg.pai.openitems.openItems
import com.frederikberg.pai.sessions.sessionDirectory
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.hairlineAbove
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object ReportBarTags {
    const val BAR = "report-bar"
    const val OWNER = "report-bar-owner"
    const val RESUME = "report-bar-resume"
    const val MOVE = "report-bar-move"
    const val NEW_SESSION = "report-bar-new-session"
    const val OPTIONS = "report-bar-options"
    const val TAKE_OFF = "report-bar-take-off"
    const val OTHERS = "report-bar-others"
    const val NO_SESSION = "report-bar-nobody"
    const val CLOSED_LINE = "report-bar-closed-line"
    const val SENT_WITHOUT = "report-bar-sent-without"
}

/**
 * The bar under a report: where it is, what can be done about it, and under it the field its questions are asked in.
 * In no session, the report joins the next new session's message the moment the person uses the field or presses Add
 * to message; the bar then says that a new session gets it, with a way to take it off again.
 */
@Composable
fun ReportOwnerBar(
    graph: AppGraph,
    connection: Connection,
    store: ReportViewerStore,
    report: DynamicReport,
    addToMessage: AddToMessage,
    ownerLoads: Boolean,
    nav: AppNavigator,
    onMove: () -> Unit,
) {
    val directory = remember(graph, connection) { graph.sessionDirectory(connection) }
    val ownerId = report.owner.sessionId
    val session by remember(ownerId) {
        ownerId?.let { directory.session(it) }
            ?: kotlinx.coroutines.flow.MutableStateFlow(null)
    }.collectAsState()
    val owned = session
    val reason = owned?.let(NotDrivable::of)
    val ownerState = store.ownerState(owned) { NotDrivable.of(it) != null }
    var sent by remember { mutableStateOf(false) }
    var resuming by remember { mutableStateOf(false) }
    var resumeError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val hub = graph.composerHub(connection)
    val resumeFailed = stringResource(R.string.reports_bar_resume_failed)

    val along = remember(graph, connection) { graph.goesAlong(connection) }
    val alongState by along.state.collectAsState()
    val items = remember(graph, connection) { graph.openItems(connection) }
    val itemState by items.state.collectAsState()
    val viewed by store.state.collectAsState()
    val me by connection.me.me.collectAsState()
    val drafts by hub.drafts.drafts.collectAsState()
    val written = drafts[NEW_DRAFT_KEY]?.text.orEmpty()
    // Taken off here: what is in the field goes without the report, until the field is empty.
    var without by rememberSaveable(report.id) { mutableStateOf(false) }
    // A refused join while typing changes nothing on screen: Send asks again and says why.
    var refused by remember(report.id) { mutableStateOf(false) }
    var queued by remember(report.id) { mutableStateOf(false) }
    // Set by "New session", so the field it brings up has the cursor.
    var focus by remember(report.id) { mutableStateOf(false) }
    val free = ownerState == ReportOwnerState.Nobody
    LaunchedEffect(written.isEmpty(), free) { if (written.isEmpty() || !free) without = false }
    LaunchedEffect(ownerState) { if (ownerState == ReportOwnerState.Slot) along.refresh() }

    // A message went out from the composer under the report: it is read again (a slot's report belongs to the
    // session the send created), and the bar says so for a moment.
    val onSent: () -> Unit = {
        sent = true
        scope.launch {
            store.refresh()
            delay(SENT_MS)
            sent = false
            queued = false
        }
    }
    val resume: () -> Unit = {
        if (ownerId != null) {
            resuming = true
            resumeError = null
            scope.launch {
                val result = hub.resume(ownerId)
                if (result is SessionActionResult.Refused || result is SessionActionResult.Failed) {
                    resumeError = (result as? SessionActionResult.Failed)?.message ?: resumeFailed
                }
                runCatching { directory.refresh(ownerId) }
                store.refresh()
                resuming = false
            }
        }
    }

    /** Puts the report into the message and writes its picks there; the labels exist only once it has joined. */
    fun joinAndWrite(then: () -> Unit = {}) {
        scope.launch {
            val failure = along.join(report).await()
            if (failure != null) {
                graph.notices.show(failure)
            } else {
                items.addToMessage(
                    items.state.value.slotItems
                        .filter { it.report?.id == report.id },
                )
                then()
            }
        }
    }

    val picked = viewed.openItems.count { !it.pick.isNullOrBlank() }
    val others =
        GoingAlong
            .of(alongState, itemState.slotItems, report.namespace.takeIf { me?.role == UserRole.Guest })
            .things
            .count { it.id != report.id }

    val closedWords =
        resumeError
            ?: if (picked > 0) {
                pluralStringResource(R.plurals.reports_bar_closed_answers, picked, picked)
            } else {
                stringResource(R.string.reports_bar_closed)
            }
    ReportOwnerBarContent(
        state = ownerState,
        ownerTitle =
            report.owner.sessionTitle ?: report.owner.taskName ?: stringResource(R.string.reports_bar_session_fallback),
        sent = sent,
        resumable = ownerState == ReportOwnerState.Closed && reason == NotDrivable.Resume,
        resuming = resuming,
        // A report in no session has no labels to write until it has joined, so its picks are counted here.
        addToMessage =
            if (free) {
                if (picked > 0) AddToMessage.Add(picked) else AddToMessage.Disabled
            } else {
                addToMessage
            },
        others = others,
        without = without && written.isNotEmpty(),
        starting = queued && written.isEmpty(),
        onOpenSession = { ownerId?.let { nav.openSession(it) } },
        onNewSession = {
            focus = true
            joinAndWrite()
        },
        onAddToMessage = { if (free) joinAndWrite() else store.addToMessage() },
        onResume = resume,
        onMove = onMove,
        note = closedWords.takeIf { ownerState == ReportOwnerState.Closed },
        noteIsError = resumeError != null,
        onOptions = { nav.open(Route.NewSession()) },
        onTakeOff = {
            graph.appScope.launch {
                val taken = along.takeOff(listOf(Thing(report.id, isReport = true))).await()
                graph.sayTakenOff(taken)
                store.refresh()
                if (taken.count > 0) without = true
            }
        },
    ) {
        when (ownerState) {
            ReportOwnerState.Live ->
                if (ownerId != null && ownerLoads) {
                    ComposerPanel(graph, connection, ComposerTarget.Session(ownerId), owned, onQueued = { onSent() })
                }
            ReportOwnerState.Closed ->
                if (reason != null && reason != NotDrivable.Resume) ResumeBar(reason, onResume = resume)
            ReportOwnerState.Slot, ReportOwnerState.Nobody -> {
                if (sent && free && written.isEmpty()) {
                    BarLine(stringResource(R.string.reports_bar_sent_without), ReportBarTags.SENT_WITHOUT)
                }
                SlotComposer(
                    graph,
                    connection,
                    focused = focus,
                    onUse = {
                        if (free && !refused && !(without && written.isNotEmpty())) {
                            scope.launch { if (along.join(report).await() != null) refused = true }
                        }
                    },
                    beforeSend = { along.settled(if (free && !without) along.join(report) else null) },
                    onQueued = { queued = true },
                    onSent = onSent,
                )
            }
        }
    }
}

private const val SENT_MS = 4000L

@Composable
private fun BarLine(
    text: String,
    tag: String,
) {
    Text(
        text,
        style = PaiType.body2,
        color = PaiColors.current.on2,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = EDGE)
                .padding(bottom = 8.dp)
                .testTag(tag),
    )
}

/**
 * The bar drawn from what it is given, in a fixed order: a line that says where the report is, with the one small thing
 * that changes that at its end; a sentence where the place needs one; then what is done next, on a line of its own at
 * the end. Each line starts at the same edge, so the bar reads the same in every state and at every text size.
 */
@Composable
fun ReportOwnerBarContent(
    state: ReportOwnerState,
    ownerTitle: String,
    sent: Boolean,
    resumable: Boolean,
    resuming: Boolean,
    addToMessage: AddToMessage,
    onOpenSession: () -> Unit,
    onNewSession: () -> Unit,
    onAddToMessage: () -> Unit,
    onResume: () -> Unit,
    onMove: () -> Unit,
    others: Int = 0,
    without: Boolean = false,
    starting: Boolean = false,
    note: String? = null,
    noteIsError: Boolean = false,
    onOptions: () -> Unit = {},
    onTakeOff: () -> Unit = {},
    below: @Composable () -> Unit,
) {
    val adds = state != ReportOwnerState.Closed && !starting && addToMessage != AddToMessage.Disabled
    val options = state == ReportOwnerState.Slot && !starting
    Column(Modifier.fillMaxWidth().hairlineAbove().testTag(ReportBarTags.BAR)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = EDGE, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(Modifier.weight(1f), Alignment.CenterStart) {
                when (state) {
                    ReportOwnerState.Live, ReportOwnerState.Closed ->
                        OwnerLink(
                            if (sent) {
                                stringResource(R.string.reports_bar_sent)
                            } else {
                                stringResource(R.string.reports_bar_in_session, ownerTitle)
                            },
                            onOpenSession,
                        )
                    ReportOwnerState.Slot -> SlotStatus(starting, others, onOptions)
                    ReportOwnerState.Nobody ->
                        Text(
                            stringResource(
                                if (without) R.string.reports_bar_without else R.string.reports_bar_no_session,
                            ),
                            style = PaiType.body2,
                            color = PaiColors.current.on2,
                            modifier = Modifier.padding(vertical = 6.dp).testTag(ReportBarTags.NO_SESSION),
                        )
                }
            }
            if (options) {
                PaiIconButton(
                    Sign.TakeOff.icon,
                    Sign.TakeOff.title,
                    onTakeOff,
                    Modifier.testTag(ReportBarTags.TAKE_OFF),
                )
            } else if (state != ReportOwnerState.Slot) {
                PaiButton(
                    Sign.MoveTo.title,
                    onMove,
                    Modifier.testTag(ReportBarTags.MOVE),
                    style = PaiButtonStyle.Text,
                    icon = Sign.MoveTo.icon,
                )
            }
        }
        if (note != null) {
            Text(
                note,
                style = PaiType.body2,
                color = if (noteIsError) PaiColors.current.red.text else PaiColors.current.on2,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = EDGE)
                        .padding(bottom = 8.dp)
                        .testTag(ReportBarTags.CLOSED_LINE),
            )
        }
        if (adds || options || state == ReportOwnerState.Closed) {
            FlowRow(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (options) {
                    PaiButton(
                        stringResource(R.string.reports_bar_options),
                        onOptions,
                        Modifier.testTag(ReportBarTags.OPTIONS),
                        style = PaiButtonStyle.Text,
                        icon = Sign.Filter.icon,
                    )
                }
                if (state == ReportOwnerState.Closed) {
                    if (resumable) {
                        PaiButton(
                            stringResource(
                                if (resuming) R.string.reports_bar_resuming else R.string.reports_bar_resume,
                            ),
                            onResume,
                            Modifier.testTag(ReportBarTags.RESUME),
                            style = PaiButtonStyle.Tonal,
                            enabled = !resuming,
                        )
                    }
                    PaiButton(
                        stringResource(R.string.reports_bar_new_session),
                        onNewSession,
                        Modifier.testTag(ReportBarTags.NEW_SESSION),
                    )
                }
                if (adds) AddToMessageButton(addToMessage, onAddToMessage)
            }
        }
        below()
    }
}

/** Where every line of the bar starts: the message box's own edge. */
private val EDGE = 16.dp

/** The session the report is in, as the way into it. */
@Composable
private fun OwnerLink(
    text: String,
    onClick: () -> Unit,
) {
    val ink = PaiColors.current.accentText
    Row(
        Modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag(ReportBarTags.OWNER),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PaiIcon(Sign.Session.icon, null, tint = ink, size = 20.dp)
        Text(
            text,
            style = PaiType.label.written,
            color = ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        PaiIcon(PaiIcons.chevronRight, null, tint = ink, size = 18.dp)
    }
}

/** That a new session gets this report, and how many other things with it, which would otherwise go unseen. */
@Composable
private fun SlotStatus(
    starting: Boolean,
    others: Int,
    onOthers: () -> Unit,
) {
    Row(
        Modifier.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PaiIcon(Sign.Reports.icon, null, tint = Sign.Reports.tint, size = 20.dp)
        Column {
            Text(
                stringResource(
                    if (starting) R.string.reports_bar_starting else R.string.reports_bar_with_report,
                ),
                style = PaiType.body2,
                color = PaiColors.current.on,
                modifier = Modifier.testTag(ReportBarTags.OWNER),
            )
            if (!starting && others > 0) {
                Text(
                    stringResource(R.string.reports_bar_and_more, others),
                    style = PaiType.label,
                    color = PaiColors.current.accentText,
                    modifier =
                        Modifier
                            .clickable(role = Role.Button, onClick = onOthers)
                            .heightIn(min = 32.dp)
                            .testTag(ReportBarTags.OTHERS),
                )
            }
        }
    }
}

/** The New Session screen's composer, as the report's own: same draft, menu and attachments; the pickers stay on that screen. */
@Composable
private fun SlotComposer(
    graph: AppGraph,
    connection: Connection,
    focused: Boolean,
    onUse: () -> Unit,
    beforeSend: suspend () -> String?,
    onQueued: () -> Unit,
    onSent: () -> Unit,
) {
    val hub = graph.composerHub(connection)
    val store = graph.newSessionStore(connection)
    LaunchedEffect(store) { store.load() }
    val alongStore = remember(connection) { graph.goesAlong(connection) }
    val dictation = remember(connection) { graph.dictation(connection) }
    rememberSaveable {
        hub.openNewSession(store, dictation.state.value.isTaking(NEW_DRAFT_KEY), alongStore.holdsChoices)
        true
    }
    val catalog by store.state.collectAsState()
    val noMemory by store.noMemory.collectAsState()
    val chosenSpace by store.space.collectAsState()
    val me by connection.me.me.collectAsState()
    val drafts by hub.drafts.drafts.collectAsState()
    val draft = drafts[NEW_DRAFT_KEY] ?: hub.drafts.get(NEW_DRAFT_KEY)
    val loaded = catalog as? CatalogState.Loaded
    val noMemoryReturned by hub.outbox.noMemoryReturned.collectAsState()
    LaunchedEffect(noMemoryReturned) { if (hub.outbox.takeNoMemory()) store.setNoMemory(true) }

    // What is shown is what is sent: a type the screen would preselect stands in the draft.
    LaunchedEffect(loaded, draft.sessionType, draft.workingDir) {
        val now = hub.drafts.get(NEW_DRAFT_KEY)
        if (loaded == null || now.workingDir != null) return@LaunchedEffect
        val wanted = NewSessionRules.typeToSelect(NewSessionRules.offeredTypes(loaded.types), now.sessionType)
        if (wanted != now.sessionType) hub.drafts.applyDefault { it.copy(sessionType = wanted) }
    }
    val namespace =
        GuestSpaces
            .resolve(chosenSpace, loaded?.let { GuestSpaces.of(it.types) }.orEmpty())
            ?.slug
            ?.takeIf { me?.role == UserRole.Guest && draft.sessionType == GuestSpaces.ULTRAFAST_TYPE }
    var waitingFor by remember { mutableStateOf<String?>(null) }
    val entries by hub.outbox.entries.collectAsState()
    val created = entries.firstOrNull { it.id == waitingFor }?.result?.sessionId
    LaunchedEffect(created) {
        if (created != null) {
            waitingFor = null
            hub.followInto(created)
            onSent()
        }
    }
    ComposerPanel(
        graph,
        connection,
        ComposerTarget.NewSession,
        session = null,
        sessionType = draft.sessionType,
        newSessionTarget = { it.newSessionTarget(noMemory, namespace) },
        onQueued = {
            waitingFor = it.id
            onQueued()
        },
        placeholder = stringResource(R.string.reports_bar_ask),
        focused = focused,
        onUse = onUse,
        beforeSend = beforeSend,
    )
}
