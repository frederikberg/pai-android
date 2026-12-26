package com.frederikberg.pai.composer

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.api.CLIENT_MODE_PLAYBACK
import com.frederikberg.pai.kit.composer.ApiGoesAlongRemote
import com.frederikberg.pai.kit.composer.CatalogState
import com.frederikberg.pai.kit.composer.ComposerHub
import com.frederikberg.pai.kit.composer.ComposerReport
import com.frederikberg.pai.kit.composer.GoesAlongStore
import com.frederikberg.pai.kit.composer.ModelCatalogStore
import com.frederikberg.pai.kit.composer.NewSessionStore
import com.frederikberg.pai.kit.composer.PendingSends
import com.frederikberg.pai.kit.drafts.DraftLines
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.live.NotificationEvent
import com.frederikberg.pai.kit.live.healSignals
import com.frederikberg.pai.kit.nav.DeepLink
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.newsession.PreferenceSpaceMemory
import com.frederikberg.pai.openitems.openItems
import com.frederikberg.pai.playback.playbackIsOn
import com.frederikberg.pai.sessions.sessionDirectory
import com.frederikberg.pai.transcript.transcriptFacts
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import java.util.UUID

/** What [connection]'s sessions have been sent that their transcripts do not show yet. */
fun AppGraph.pendingSends(connection: Connection): PendingSends = composerHub(connection)

/** Adds lines to a draft of [connection] from outside the composer. */
fun AppGraph.draftLines(connection: Connection): DraftLines = composerHub(connection)

/** The drafts, attachments and outbox of [connection], started once: what an earlier process left is sent now. */
fun AppGraph.composerHub(connection: Connection): ComposerHub =
    connectionStores.get(connection, ComposerHub::class) { scope ->
        ComposerHub
            .create(
                scope = scope,
                api = connection.api,
                deviceId = composeDeviceId(),
                files = filesStore(connection, ComposerHub.FILES_AREA),
                facts = transcriptFacts(connection),
                directory = sessionDirectory(connection),
                clientModeOf = { if (playbackIsOn(it)) CLIENT_MODE_PLAYBACK else null },
                report = { tell(connection, it) },
            ).also { hub ->
                hub.start(connection.sessionEvents.events, merge(connection.healSignals(), connection.pathRestored))
                scope.launch {
                    lifecycle.inFront.drop(1).collect { inFront ->
                        if (inFront) hub.onForeground() else hub.onBackground()
                    }
                }
            }
    }

/** What goes along with the next new session, read again when the account stream says reports changed. */
fun AppGraph.goesAlong(connection: Connection): GoesAlongStore =
    connectionStores.get(connection, GoesAlongStore::class) { scope ->
        val reportsChanged: Flow<Unit> =
            connection.streams.notifications.events
                .filterIsInstance<NotificationEvent.Signal>()
                .filter { it.name == "reports" }
                .map { }
        val directory = sessionDirectory(connection)
        val newSession = newSessionStore(connection)
        GoesAlongStore(
            remote = ApiGoesAlongRemote(connection.api),
            scope = scope,
            drafts = composerHub(connection).drafts,
            items = openItems(connection),
            session = { directory.session(it).value },
            types = { (newSession.state.value as? CatalogState.Loaded)?.types.orEmpty() },
            chooseSpace = newSession::chooseSpace,
            refreshOn = merge(reportsChanged, connection.healSignals()),
        )
    }

/** The session types, models, folders and Claude sign-in the new-session screen offers. */
fun AppGraph.newSessionStore(connection: Connection): NewSessionStore =
    connectionStores.get(connection, NewSessionStore::class) {
        NewSessionStore(connection.api, PreferenceSpaceMemory(prefs("compose")))
    }

/** The model catalogue for the screens that only read it: a session's header, the banner of a used-up Mistral share. */
fun AppGraph.modelCatalog(connection: Connection): ModelCatalogStore =
    connectionStores.get(connection, ModelCatalogStore::class) { ModelCatalogStore(connection.api) }

private fun AppGraph.tell(
    connection: Connection,
    report: ComposerReport,
) {
    val context = appContext
    when (report) {
        is ComposerReport.PulledBack -> {
            val summary = report.summary
            val text =
                when {
                    summary.unreachable -> context.getString(R.string.compose_pull_back_unreachable)
                    summary.restored > 0 && summary.delivered > 0 ->
                        context.getString(R.string.compose_pull_back_partly, summary.restored, summary.delivered)
                    summary.restored > 0 ->
                        context.resources.getQuantityString(
                            R.plurals.compose_pulled_back,
                            summary.restored,
                            summary.restored,
                        )
                    summary.delivered > 0 -> context.getString(R.string.compose_pull_back_too_late)
                    else -> null
                }
            text?.let { notices.show(it) }
        }
        is ComposerReport.SendFailed -> {
            // A refusal may be the Mistral share running out: what is on offer is read again.
            appScope.launch { modelCatalog(connection).refresh() }
            val text =
                report.reason?.let { context.getString(R.string.compose_send_failed_reason, it) }
                    ?: context.getString(R.string.compose_send_failed)
            notices.show(text, context.getString(R.string.compose_send_failed_edit)) {
                val key = report.draftKey
                val link = if (key == NEW_DRAFT_KEY) DeepLink.CreateSession(null) else DeepLink.Session(key)
                deepLinks.post(link)
            }
        }
    }
}

/** One id per install, sent with every draft write so the server knows which device wrote last. */
private fun AppGraph.composeDeviceId(): String {
    val prefs = prefs("compose")
    prefs.getString(DEVICE_ID, null)?.let { return it }
    return UUID.randomUUID().toString().also { prefs.edit().putString(DEVICE_ID, it).apply() }
}

private const val DEVICE_ID = "device_id"
