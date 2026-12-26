package com.frederikberg.pai.newsession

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
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.composer.ComposerPanel
import com.frederikberg.pai.composer.ComposerTarget
import com.frederikberg.pai.composer.composerHub
import com.frederikberg.pai.composer.newSessionStore
import com.frederikberg.pai.kit.composer.CatalogState
import com.frederikberg.pai.kit.composer.NewSessionRules
import com.frederikberg.pai.kit.composer.NewSessionStore
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.openitems.SlotItemsPin
import com.frederikberg.pai.usage.UsageBadge
import kotlinx.coroutines.launch

/** The new-session screen wired to the catalogue, the new-session draft and the outbox. */
@Composable
fun NewSessionRoute(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
    @Suppress("UNUSED_PARAMETER") asked: Route.NewSession = Route.NewSession(),
) {
    val hub = graph.composerHub(connection)
    val store = graph.newSessionStore(connection)
    val scope = rememberCoroutineScope()
    LaunchedEffect(store) { store.load() }

    val catalog by store.state.collectAsState()
    val noMemory by store.noMemory.collectAsState()
    val claude by store.claude.collectAsState()
    val drafts by hub.drafts.drafts.collectAsState()
    val draft = drafts[NEW_DRAFT_KEY] ?: hub.drafts.get(NEW_DRAFT_KEY)
    val loaded = catalog as? CatalogState.Loaded

    // What is shown is what is sent: a type the screen preselects is written into the draft.
    LaunchedEffect(loaded, draft.sessionType, draft.workingDir) {
        if (loaded == null || draft.workingDir != null) return@LaunchedEffect
        val wanted = NewSessionRules.typeToSelect(NewSessionRules.offeredTypes(loaded.types), draft.sessionType)
        if (wanted != draft.sessionType) hub.drafts.selectSessionType(wanted)
    }

    // The entry whose answer names the session to open.
    var waitingFor by rememberSaveable { mutableStateOf<String?>(null) }
    val entries by hub.outbox.entries.collectAsState()
    val waiting = entries.firstOrNull { it.id == waitingFor }
    LaunchedEffect(waiting?.result) {
        val created = waiting?.result?.sessionId ?: return@LaunchedEffect
        waitingFor = null
        nav.back()
        nav.openSession(created)
    }

    var picking by remember { mutableStateOf(false) }
    val folders by store.folders.collectAsState()

    NewSessionScreen(
        state =
            NewSessionState(
                pickers = loaded?.let { NewSessionRules.pickers(draft, it.types, it.models, noMemory) },
                loadError = (catalog as? CatalogState.Failed)?.message,
                workingDir = draft.workingDir,
                claudeSignedOut = NewSessionStore.claudeUnavailable(claude),
                starting = waiting != null,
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
        usageBadge = { UsageBadge(graph, connection) },
        composer = { modifier ->
            Column(modifier) {
                SlotItemsPin(graph, connection)
                ComposerPanel(
                    graph,
                    connection,
                    ComposerTarget.NewSession,
                    session = null,
                    sessionType = draft.sessionType,
                    newSessionTarget = { it.newSessionTarget(noMemory) },
                    onQueued = { waitingFor = it.id },
                )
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
