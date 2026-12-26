package com.frederikberg.pai.sessions

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.attachments.AttachmentHandoff
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionModelsResponse
import com.frederikberg.pai.contract.UserRole
import com.frederikberg.pai.kit.api.exportSessionSince
import com.frederikberg.pai.kit.composer.ModelLabels
import com.frederikberg.pai.kit.composer.NewSessionRules
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.sessions.SessionRows
import com.frederikberg.pai.kit.transcript.ApiSessionModelRemote
import com.frederikberg.pai.kit.transcript.SessionModelSwitch
import com.frederikberg.pai.kit.transcript.SessionModelSwitchStore
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.playback.playback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class Page { Actions, Rename, Export, Idle, Model }

/**
 * Everything that can be done with one session, the same sheet from the list and from inside the conversation.
 * [onFind] starts the search in the conversation; from the list it opens the conversation with the search up.
 */
@Composable
fun SessionSheetHost(
    graph: AppGraph,
    connection: Connection,
    sessionId: String,
    nav: AppNavigator,
    onFind: () -> Unit,
    onClose: () -> Unit,
) {
    val directory = remember(connection) { graph.sessionDirectory(connection) }
    val session by remember(sessionId) { directory.session(sessionId) }.collectAsState()
    LaunchedEffect(sessionId) { if (directory.session(sessionId).value == null) directory.refresh(sessionId) }
    session?.let { SessionSheetPages(graph, connection, it, nav, onFind, onClose) }
}

@Composable
private fun SessionSheetPages(
    graph: AppGraph,
    connection: Connection,
    session: Session,
    nav: AppNavigator,
    onFind: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val actions = remember(connection) { SessionActions(graph, connection) }
    val models = remember(session.id) { SessionModelSwitchStore(session.id, ApiSessionModelRemote(connection.api)) }
    val catalog by models.state.collectAsState()
    LaunchedEffect(models) { models.load() }
    val player = remember(connection) { graph.playback(connection) }
    val playing by player.state.collectAsState()
    val me by connection.me.me.collectAsState()
    var page by rememberSaveable { mutableStateOf(Page.Actions) }
    var confirm by remember { mutableStateOf<SessionConfirmation?>(null) }
    val helpers = session.activityCounts?.agents ?: 0

    fun leaving(then: () -> Unit) {
        onClose()
        then()
    }

    when (page) {
        Page.Actions ->
            SessionActionsSheet(
                state =
                    SessionSheetState(
                        session = session,
                        model = sessionModelName(session, catalog.catalog),
                        readAloud = playing.isOn(session.id),
                        helpers = helpers,
                        terminal = me?.role != UserRole.Guest && SessionRows.isDrivable(session),
                    ),
                callbacks =
                    SessionSheetCallbacks(
                        onFind = { leaving(onFind) },
                        onPin = { leaving { actions.togglePin(session) } },
                        onHide = { leaving { actions.toggleHidden(session) } },
                        onRename = { page = Page.Rename },
                        onExport = { page = Page.Export },
                        onModel = { page = Page.Model },
                        onReadAloud = { player.setSessionPlayback(session.id, it) },
                        onPicturesAsText = { actions.setImagesAsText(session, it) },
                        onIdle = { page = Page.Idle },
                        onCopyLink = { copyLink(context, graph, connection, session.id) },
                        onDetails = { leaving { nav.open(Route.SessionDetails(session.id)) } },
                        onHelpers = { leaving { nav.open(Route.Subagents(session.id)) } },
                        onTerminal = { leaving { nav.open(Route.Terminal(session.id)) } },
                        onResume = { leaving { actions.resume(session) } },
                        onCompact = { leaving { actions.compactAndClose(session) } },
                        onClose = {
                            if (actions.closeNeedsYes(session)) {
                                confirm = SessionConfirmation.Close(session)
                            } else {
                                leaving { actions.close(session) }
                            }
                        },
                        onDelete = { confirm = SessionConfirmation.Delete(session) },
                    ),
                onDismiss = onClose,
            )
        Page.Rename ->
            SessionRenameSheet(
                session,
                onRename = { title, automatic -> actions.rename(session, title, automatic) },
                onDismiss = onClose,
            )
        Page.Export ->
            SessionExportSheet(
                onExport = { since -> graph.appScope.launch { export(context, graph, connection, session.id, since) } },
                onDismiss = onClose,
            )
        Page.Idle ->
            SessionIdleSheet(
                current = session.idleTimeoutMinutes ?: session.effectiveIdleTimeoutMinutes,
                onChoose = { actions.setIdleTimeout(session, it) },
                onDismiss = onClose,
            )
        Page.Model ->
            SessionModelPicker(
                sessionId = session.id,
                session = session,
                status = null,
                remote = remember(connection) { ApiSessionModelRemote(connection.api) },
                onNotice = graph.notices::show,
                onDismiss = onClose,
            )
    }
    confirm?.let { asked ->
        SessionConfirmDialog(
            asked,
            onYes = {
                leaving {
                    when (asked) {
                        is SessionConfirmation.Close -> actions.close(asked.session)
                        is SessionConfirmation.Delete -> actions.delete(asked.session)
                    }
                }
            },
            onDismiss = { confirm = null },
        )
    }
}

/** The model the session runs on as a person reads it; null while the catalogue is not there to say. */
fun sessionModelName(
    session: Session,
    catalog: SessionModelsResponse?,
): String? {
    if (catalog == null) return null
    if (SessionModelSwitch.isApiSession(session)) {
        val model = SessionModelSwitch.apiChoice(session, catalog.ultrafast).first ?: return null
        return NewSessionRules.apiModelName(catalog.ultrafast, model)
    }
    val alias = SessionModelSwitch.currentAlias(session, null) ?: catalog.defaultModel ?: return null
    val entry = catalog.models.firstOrNull { it.id == alias } ?: return alias
    return entry.versionLabel ?: ModelLabels.pickerLabel(entry)
}

private fun copyLink(
    context: Context,
    graph: AppGraph,
    connection: Connection,
    sessionId: String,
) {
    val link = "${connection.serverUrl.trimEnd('/')}/session/$sessionId"
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(ClipData.newPlainText(sessionId, link))
    // From Android 13 the phone says by itself what was copied.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        graph.notices.show(context.getString(R.string.sessions_link_copied))
    }
}

/** Fetches the transcript as a file and hands it to whatever the person shares it with. */
private suspend fun export(
    context: Context,
    graph: AppGraph,
    connection: Connection,
    sessionId: String,
    since: String?,
) {
    val failed = context.getString(R.string.sessions_export_failed)
    try {
        val body = connection.api.exportSessionSince(sessionId, since)
        val file = AttachmentHandoff.write(context, body, "session-$sessionId.json")
        if (file == null) {
            graph.notices.show(failed)
            return
        }
        val chooser = AttachmentHandoff.intent(context, file, body.contentType, send = true)
        context.startActivity(chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiError) {
        graph.notices.show("$failed. ${e.userMessage}")
    } catch (_: ActivityNotFoundException) {
        graph.notices.show(failed)
    }
}
