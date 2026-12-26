package com.frederikberg.pai.newsession

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.composer.ComposerPanel
import com.frederikberg.pai.composer.ComposerTarget
import com.frederikberg.pai.composer.composerHub
import com.frederikberg.pai.composer.goesAlong
import com.frederikberg.pai.composer.newSessionStore
import com.frederikberg.pai.composer.takeOffWithUndo
import com.frederikberg.pai.contract.OpenItemKind
import com.frederikberg.pai.contract.UserRole
import com.frederikberg.pai.dictation.dictation
import com.frederikberg.pai.kit.composer.CatalogState
import com.frederikberg.pai.kit.composer.GoingAlong
import com.frederikberg.pai.kit.composer.GuestSpaces
import com.frederikberg.pai.kit.composer.NewSessionRules
import com.frederikberg.pai.kit.composer.NewSessionStore
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.openitems.AddToMessage
import com.frederikberg.pai.kit.openitems.isOpen
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.openitems.OpenItemCardRoute
import com.frederikberg.pai.openitems.openItems
import com.frederikberg.pai.ui.kit.PaiSheet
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

    val alongStore = remember(connection) { graph.goesAlong(connection) }
    val dictation = remember(connection) { graph.dictation(connection) }
    // Once per opening and before the first frame reads the draft, so nothing of an earlier visit shows.
    rememberSaveable {
        hub.openNewSession(store, dictation.state.value.isTaking(NEW_DRAFT_KEY), alongStore.holdsChoices)
        true
    }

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

    val noMemoryReturned by hub.outbox.noMemoryReturned.collectAsState()
    LaunchedEffect(noMemoryReturned) { if (hub.outbox.takeNoMemory()) store.setNoMemory(true) }

    // A link or a quick action names the kind, once, and only one the server offers.
    var askedType by rememberSaveable { mutableStateOf(asked.type) }
    // What is shown is what is sent: a type the screen preselects stands in the draft.
    LaunchedEffect(loaded, draft.sessionType, draft.workingDir) {
        if (loaded == null) return@LaunchedEffect
        val offered = NewSessionRules.offeredTypes(loaded.types)
        val wanted = askedType?.takeIf { id -> offered.any { it.id == id } }
        askedType = null
        val now = hub.drafts.get(NEW_DRAFT_KEY)
        if (wanted != null) {
            hub.drafts.askSessionType(wanted)
        } else if (now.workingDir == null) {
            val type = NewSessionRules.typeToSelect(offered, now.sessionType)
            if (type != now.sessionType) hub.drafts.applyDefault { it.copy(sessionType = type) }
        }
    }

    // The person's own start model goes into the untouched draft once, when the screen opens; Default stands in
    // where the server says it cannot start now.
    var startApplied by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(loaded, draft.sessionType) {
        val now = hub.drafts.get(NEW_DRAFT_KEY)
        if (startApplied || loaded == null || now.sessionType == null) return@LaunchedEffect
        startApplied = true
        NewSessionRules.startChoice(loaded.models, now)?.let { choice ->
            hub.drafts.applyDefault { it.copy(model = choice.model, thinking = choice.thinking) }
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

    // What the first message would take with it: what the person put there.
    val alongState by alongStore.state.collectAsState()
    val itemState by items.state.collectAsState()
    LaunchedEffect(alongStore) { alongStore.refresh() }
    // A guest's new session is filed in one of their spaces, and only that space's things go along.
    val filedIn =
        if (!guest) {
            null
        } else {
            draft.sessionType
                ?.takeIf { type -> spaces.any { GuestSpaces.typeOf(it.slug) == type } }
                ?.removePrefix(GuestSpaces.typeOf(""))
                ?: space?.slug
        }
    val along = GoingAlong.of(alongState, itemState.slotItems, filedIn)
    val alongItems =
        along.questions + itemState.slotItems.filter { item -> along.reports.any { it.id == item.report?.id } }
    var reading by rememberSaveable { mutableStateOf<String?>(null) }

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
                goesAlong =
                    along.reports.map { report ->
                        val of = itemState.slotItems.filter { it.report?.id == report.id && it.isOpen }
                        val questions = of.filter { it.kind == OpenItemKind.Decision }
                        GoesAlongRow.Report(
                            report.id,
                            report.title,
                            questions = questions.size,
                            answered = questions.count { itemState.lineOf(it) != null },
                            suggestions = of.size - questions.size,
                        )
                    } +
                        along.questions.map { item ->
                            GoesAlongRow.Question(
                                item.id,
                                item.title,
                                suggestion = item.kind == OpenItemKind.Act,
                                from = item.cameFrom?.let { it.sessionTitle.orEmpty() },
                                answered = itemState.lineOf(item) != null,
                            )
                        },
                addPicks = AddToMessage.of(alongItems, itemState::lineOf, canWrite = true),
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
                ComposerPanel(
                    graph,
                    connection,
                    ComposerTarget.NewSession,
                    session = null,
                    sessionType = draft.sessionType,
                    dictate = asked.dictate,
                    placeholder =
                        stringResource(R.string.sessions_new_ask_quick)
                            .takeIf { ultrafast && draft.workingDir == null },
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
        onTakeOff = { graph.takeOffWithUndo(connection, it) },
        onOpenThing = { thing -> if (thing.isReport) nav.open(Route.Report(thing.id)) else reading = thing.id },
        onAddPicks = { items.addToMessage(alongItems) },
    )
    itemState.items.firstOrNull { it.id == reading }?.let { item ->
        PaiSheet(onDismiss = { reading = null }, title = stringResource(R.string.openitems_sheet_title)) {
            Box(Modifier.padding(horizontal = 16.dp)) { OpenItemCardRoute(graph, connection, item) }
        }
    }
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
