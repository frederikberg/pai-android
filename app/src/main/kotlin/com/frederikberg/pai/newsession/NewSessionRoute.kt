package com.frederikberg.pai.newsession

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.composer.ComposerPanel
import com.frederikberg.pai.composer.ComposerTarget
import com.frederikberg.pai.composer.composerHub
import com.frederikberg.pai.composer.newSessionStore
import com.frederikberg.pai.contract.OpenItemOwnerKind
import com.frederikberg.pai.contract.UserRole
import com.frederikberg.pai.kit.api.ReportTransferTarget
import com.frederikberg.pai.kit.api.listReports
import com.frederikberg.pai.kit.api.transferReport
import com.frederikberg.pai.kit.composer.CatalogState
import com.frederikberg.pai.kit.composer.GuestSpaces
import com.frederikberg.pai.kit.composer.NewSessionRules
import com.frederikberg.pai.kit.composer.NewSessionStore
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.openitems.TransferTarget
import com.frederikberg.pai.kit.openitems.isOpen
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.openitems.SlotItemsPin
import com.frederikberg.pai.openitems.openItems
import com.frederikberg.pai.usage.UsageBadge
import kotlinx.coroutines.launch

/** The new-session screen wired to the catalogue, the new-session draft and the outbox. */
@Composable
fun NewSessionRoute(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
    asked: Route.NewSession = Route.NewSession(),
) {
    val hub = graph.composerHub(connection)
    val store = graph.newSessionStore(connection)
    val items = remember(connection) { graph.openItems(connection) }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current

    val me by connection.me.me.collectAsState()
    val guest = me?.role == UserRole.Guest
    val catalog by store.state.collectAsState()
    val noMemory by store.noMemory.collectAsState()
    val claude by store.claude.collectAsState()
    val chosenSpace by store.space.collectAsState()
    val credit by store.credit.collectAsState()
    val drafts by hub.drafts.drafts.collectAsState()
    val draft = drafts[NEW_DRAFT_KEY] ?: hub.drafts.get(NEW_DRAFT_KEY)
    val loaded = catalog as? CatalogState.Loaded

    // What a guest is offered and what is left of their month are read on every visit: an admin may have changed both.
    LaunchedEffect(store) { store.load() }
    LaunchedEffect(store, guest) { if (guest) store.loadCredit() }

    // A link or a quick action names the kind, once, and only one the server offers.
    var askedType by rememberSaveable { mutableStateOf(asked.type) }
    // What is shown is what is sent: a type the screen preselects is written into the draft.
    LaunchedEffect(loaded, draft.sessionType, draft.workingDir) {
        if (loaded == null) return@LaunchedEffect
        val offered = NewSessionRules.offeredTypes(loaded.types)
        val wanted = askedType?.takeIf { id -> offered.any { it.id == id } }
        askedType = null
        if (wanted != null) {
            hub.drafts.selectSessionType(wanted)
        } else if (draft.workingDir == null) {
            val type = NewSessionRules.typeToSelect(offered, draft.sessionType)
            if (type != draft.sessionType) hub.drafts.selectSessionType(type)
        }
    }

    // The person's own start model goes into the untouched draft once, when the screen opens; Default stands in
    // where the server says it cannot start now.
    var startApplied by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(loaded, draft.sessionType) {
        if (startApplied || loaded == null || draft.sessionType == null) return@LaunchedEffect
        startApplied = true
        NewSessionRules.startChoice(loaded.models, draft)?.let {
            hub.drafts.selectModel(it.model)
            it.thinking?.let(hub.drafts::selectThinking)
        }
    }

    val spaces = remember(loaded) { loaded?.let { GuestSpaces.of(it.types) }.orEmpty() }
    val ultrafast = draft.sessionType == GuestSpaces.ULTRAFAST_TYPE
    val space = GuestSpaces.resolve(chosenSpace, spaces)
    val namespace = space?.slug?.takeIf { guest && ultrafast }

    // The entry whose answer names the session to open.
    var waitingFor by rememberSaveable { mutableStateOf<String?>(null) }
    var sentHere by rememberSaveable { mutableStateOf(false) }
    val entries by hub.outbox.entries.collectAsState()
    val waiting = entries.firstOrNull { it.id == waitingFor }
    LaunchedEffect(waiting?.result) {
        val created = waiting?.result?.sessionId ?: return@LaunchedEffect
        waitingFor = null
        hub.followInto(created)
        nav.back()
        nav.openSession(created)
    }
    // The message box says why; what is offered may have changed with it.
    val refused by hub.outbox.refusedNewSession.collectAsState()
    val refusal = refused.takeIf { sentHere }
    LaunchedEffect(refusal) {
        if (refusal != null) {
            store.load()
            if (guest) store.loadCredit()
        }
    }

    // What the first message would take with it: reports waiting for a new session, and questions of no report.
    val itemState by items.state.collectAsState()
    var parked by remember { mutableStateOf(emptyList<TakeOverRow>()) }
    var moved by remember { mutableStateOf(0) }
    LaunchedEffect(connection, moved) {
        items.refresh()
        parked =
            try {
                connection.api
                    .listReports(view = "inbox", owner = "new")
                    .reports
                    .map { TakeOverRow(it.id, it.title, isReport = true) }
            } catch (_: ApiError) {
                parked
            }
    }
    val free =
        itemState.items
            .filter { it.owner.kind == OpenItemOwnerKind.New && it.isOpen && it.report == null }
            .map { TakeOverRow(it.id, it.title, isReport = false) }

    var picking by rememberSaveable { mutableStateOf(false) }
    val folders by store.folders.collectAsState()
    val pickers = loaded?.let { NewSessionRules.pickers(draft, it.types, it.models, noMemory) }

    NewSessionScreen(
        state =
            NewSessionState(
                pickers = pickers,
                loadError = (catalog as? CatalogState.Failed)?.message,
                workingDir = draft.workingDir,
                claudeSignedOut = !ultrafast && NewSessionStore.claudeUnavailable(claude),
                starting = waiting != null,
                guest = guest,
                spaces = spaces,
                space = space,
                credit = credit?.takeIf { guest && ultrafast && it.enabled }?.share,
                takeOver = parked + free,
            ),
        onBack = nav::back,
        onType = hub.drafts::selectSessionType,
        onModel = hub.drafts::selectModel,
        onThinking = hub.drafts::selectThinking,
        onNoMemory = store::setNoMemory,
        onPickFolder = {
            picking = true
            scope.launch { store.browse(draft.workingDir.orEmpty()) }
        },
        usageBadge = { if (!(guest && ultrafast)) UsageBadge(graph, connection, pickers?.billing) },
        composer = { modifier ->
            Column(modifier) {
                SlotItemsPin(graph, connection)
                ComposerPanel(
                    graph,
                    connection,
                    ComposerTarget.NewSession,
                    session = null,
                    sessionType = draft.sessionType,
                    dictate = asked.dictate,
                    attachUris = remember(asked) { asked.attachUris.map(Uri::parse) },
                    // What the pickers show is what is sent: a model the screen no longer offers goes as Default.
                    newSessionTarget = {
                        val target = it.newSessionTarget(noMemory, namespace)
                        pickers?.let { shown ->
                            target.copy(model = shown.selectedModel, thinking = shown.selectedThinking)
                        }
                            ?: target
                    },
                    onQueued = {
                        waitingFor = it.id
                        sentHere = true
                    },
                )
            }
        },
        onSpace = store::chooseSpace,
        onLeaveOut = { row ->
            scope.launch {
                try {
                    if (row.isReport) {
                        connection.api.transferReport(row.id, ReportTransferTarget.Nobody)
                    } else {
                        itemState.items.firstOrNull { it.id == row.id }?.let {
                            items.transfer(it, TransferTarget.Nobody)
                        }
                    }
                    moved++
                } catch (e: ApiError) {
                    graph.notices.show(resources.getString(R.string.sessions_new_leave_failed, e.userMessage))
                }
            }
        },
    )
    if (picking) {
        FolderPicker(
            browser = folders,
            onOpen = { path -> scope.launch { store.browse(path) } },
            onChoose = { path ->
                hub.drafts.selectWorkingDir(path)
                picking = false
            },
            onFavorite = { path, favorite -> scope.launch { store.setFavorite(path, favorite) } },
            onDismiss = { picking = false },
        )
    }
}
