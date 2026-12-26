package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.BackgroundStatus
import com.frederikberg.pai.kit.api.cancelSession
import com.frederikberg.pai.kit.api.moveToBackground
import com.frederikberg.pai.kit.api.resumeSession
import com.frederikberg.pai.kit.api.sendQueuedNow
import com.frederikberg.pai.kit.cache.DiskStore
import com.frederikberg.pai.kit.cache.InMemoryDiskStore
import com.frederikberg.pai.kit.drafts.ApiAttachmentGateway
import com.frederikberg.pai.kit.drafts.ApiDraftGateway
import com.frederikberg.pai.kit.drafts.AttachmentStore
import com.frederikberg.pai.kit.drafts.DraftGateway
import com.frederikberg.pai.kit.drafts.DraftLines
import com.frederikberg.pai.kit.drafts.DraftStore
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.live.SessionBusEvent
import com.frederikberg.pai.kit.live.SessionEvent
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.sessions.SessionDirectory
import com.frederikberg.pai.kit.transcript.TranscriptFacts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** What a session action (send now, move to background, interrupt, resume) came to, for the one line the composer shows. */
sealed interface SessionActionResult {
    data object Done : SessionActionResult

    /** There was nothing to act on. */
    data object NothingToDo : SessionActionResult

    /** The session is in a state that refuses it; [reason] is the server's word. */
    data class Refused(
        val reason: String?,
    ) : SessionActionResult

    /** The machine's agent cannot do it, or the session kind has no process to do it in. */
    data object Unavailable : SessionActionResult

    data class Failed(
        val message: String,
    ) : SessionActionResult

    /** The message has not reached the server yet; it goes out in its turn. */
    data object Waiting : SessionActionResult
}

/** Something the composer wants the person told, wherever they are in the app. */
sealed interface ComposerReport {
    data class PulledBack(
        val summary: PullBackSummary,
    ) : ComposerReport

    /** The server refused a message for good; its text and files are back in the composer of [draftKey]. */
    data class SendFailed(
        val draftKey: String,
        val reason: String?,
    ) : ComposerReport
}

/**
 * Everything a composer shares for as long as one sign-in lasts: the drafts, the attachments, the
 * outbox and the session actions. It also is the app's [PendingSends] (what the transcript draws as
 * bubbles) and its [DraftLines] (lines added from outside the composer).
 */
class ComposerHub(
    private val scope: CoroutineScope,
    private val api: ApiClient,
    val drafts: DraftStore,
    val attachments: AttachmentStore,
    val outbox: Outbox,
    private val draftGateway: DraftGateway,
    private val facts: TranscriptFacts,
    private val directory: SessionDirectory,
    private val clock: () -> Long = System::currentTimeMillis,
    private val report: (ComposerReport) -> Unit = {},
    /** How a message sent to a session is captured, asked once at Send: `playback` while it is read aloud, else null. */
    private val clientModeOf: (sessionId: String) -> String? = { null },
    /** What the person sent before, kept on this phone. */
    val sentMessages: SentMessages = SentMessages(InMemoryDiskStore()),
    val note: TemporaryNote = TemporaryNote(InMemoryDiskStore()),
) : PendingSends,
    DraftLines {
    private val _deliveries = MutableStateFlow<Map<String, SessionDelivery>>(emptyMap())

    /** What each session's last `status` event said about messages accepted and not yet delivered. */
    val deliveries: StateFlow<Map<String, SessionDelivery>> = _deliveries.asStateFlow()

    private val _refusals = MutableStateFlow<Map<String, String>>(emptyMap())

    /** Why the last message of a composer came back, by draft key, until it is sent again or dismissed. */
    val refusals: StateFlow<Map<String, String>> = _refusals.asStateFlow()

    /** The composer on screen, which shows its own refusal. */
    @Volatile var shown: String? = null

    fun dismissRefusal(key: String) = _refusals.update { it - key }

    private val counting = HashMap<String, Job>()

    /**
     * Reads what an earlier process left (draft text, queued messages) and sends it, then follows the
     * open session's events and every reconnect: a `draft` event or a reconnect reads the drafts again.
     */
    fun start(
        sessionEvents: Flow<SessionBusEvent>,
        heal: Flow<Unit>,
    ) {
        scope.launch {
            drafts.restore()
            outbox.hydrate()
        }
        scope.launch { sessionEvents.collect(::onSessionEvent) }
        scope.launch {
            heal.collect {
                outbox.pumpAll()
                sync()
            }
        }
        scope.launch { outbox.entries.collect { followCounts(it) } }
    }

    private fun onSessionEvent(event: SessionBusEvent) {
        when (val inner = event.event) {
            is SessionEvent.Status -> {
                val delivery = SessionDelivery.of(inner.status)
                _deliveries.update { it + (event.sessionId to delivery) }
                outbox.observePending(event.sessionId, delivery.pendingSends.map { it.id }.toSet())
            }
            is SessionEvent.Draft -> scope.launch { sync() }
            else -> Unit
        }
    }

    /** Counts each session that has an accepted message waiting to land, for as long as it has one. */
    private fun followCounts(entries: List<OutboxEntry>) {
        val waiting =
            entries
                .filter { it.result != null && it.landsAtUserCount > 0 }
                .mapNotNull { it.result?.sessionId }
                .toSet()
        synchronized(counting) {
            (counting.keys - waiting).forEach { counting.remove(it)?.cancel() }
            (waiting - counting.keys).forEach { sessionId ->
                counting[sessionId] =
                    scope.launch { facts.userEntryCount(sessionId).collect { outbox.observeUserCount(sessionId, it) } }
            }
        }
    }

    /**
     * Reads every draft the server holds and lets the stores adopt what is newer than they know. A failed
     * read changes nothing: the next poll tries again.
     */
    suspend fun sync() {
        val requestedAt = clock()
        val rows =
            try {
                draftGateway.list()
            } catch (e: CancellationException) {
                throw e
            } catch (_: ApiError) {
                return
            }
        attachments.adoptRemote(rows, requestedAt)
        drafts.adopt(rows)
    }

    /**
     * Turns the draft of [target] into a queued message and empties the composer at once. Answers the
     * queued entry, or null when there is nothing to send. The text is sent as typed apart from
     * surrounding blank space.
     *
     * While a first message waits for a connection, another one is not taken: written after it, it belongs to the
     * same conversation and would begin a second one.
     */
    fun send(target: OutboxTarget): OutboxEntry? {
        if (target is OutboxTarget.NewSession && Outbox.firstMessageWaiting(outbox.entries.value, null) != null) {
            return null
        }
        val key = target.draftKey
        val draft = drafts.get(key)
        val text = draft.text.trim()
        val claimed = attachments.claimableIds(key)
        val inline = attachments.inlineFiles(key)
        val superseded = attachments.supersededIds(key)
        if (text.isEmpty() && claimed.isEmpty() && inline.isEmpty()) return null
        val sessionId = (target as? OutboxTarget.Session)?.sessionId
        val seen = sessionId?.let(facts::newestMessageId)
        val landsAt =
            when {
                sessionId == null -> 1
                // A transcript that is not loaded on this phone cannot count: the server's list decides instead.
                seen == null -> 0
                else -> {
                    val ahead = Outbox.entriesFor(outbox.entries.value, sessionId).count { it.landsAtUserCount > 0 }
                    facts.userEntryCount(sessionId).value + ahead + 1
                }
            }
        val entry =
            outbox.enqueue(
                target,
                text,
                claimed,
                inline,
                superseded,
                draftVersion = draft.knownVersion,
                seenMessageId = seen,
                landsAtUserCount = landsAt,
                clientMode = sessionId?.let(clientModeOf),
            )
        attachments.clear(key)
        drafts.replaceText(key, "")
        drafts.forgetOvertaken(key)
        dismissRefusal(key)
        sentMessages.add(text, clock(), sessionId)
        sessionId?.let(directory::noteOwnSend)
        return entry
    }

    /** The target the new-session screen sends to, from the choices its draft holds. */
    fun newSessionTarget(
        noMemory: Boolean,
        namespace: String? = null,
    ): OutboxTarget.NewSession {
        val draft = drafts.get(NEW_DRAFT_KEY)
        return OutboxTarget.NewSession(
            draft.sessionType,
            draft.workingDir,
            draft.model,
            draft.thinking,
            noMemory,
            namespace,
        )
    }

    override fun pending(sessionId: String): Flow<List<PendingBubble>> =
        combine(outbox.entries, _deliveries.map { it[sessionId] ?: SessionDelivery() }) { entries, delivery ->
            pendingBubbles(sessionId, Outbox.entriesFor(entries, sessionId), delivery)
        }

    /**
     * The first message of [sessionId] was taken: what was typed after it goes into that conversation's message box.
     * With files it stays where it is, because they are filed under the draft they were added to.
     */
    fun followInto(sessionId: String) {
        val typed = drafts.get(NEW_DRAFT_KEY).text
        if (hasNewSessionFiles()) return
        if (typed.isNotBlank()) {
            drafts.prependText(sessionId, typed)
            drafts.replaceText(NEW_DRAFT_KEY, "")
        }
        // The session these choices were for has begun.
        drafts.resetChoices()
    }

    /**
     * The new-session screen or box is opened. Unless a session is being started there already (text, a file, a
     * recording running into it, or something that goes along with its first message), it starts from the defaults.
     */
    fun openNewSession(
        store: NewSessionStore,
        recording: Boolean,
        goesAlong: Boolean,
    ) {
        if (recording || goesAlong || drafts.get(NEW_DRAFT_KEY).text.isNotBlank() || hasNewSessionFiles()) return
        drafts.resetChoices()
        store.setNoMemory(false)
    }

    private fun hasNewSessionFiles() =
        attachments.state.value
            .chips(NEW_DRAFT_KEY)
            .isNotEmpty()

    /**
     * Takes a first message that waits for a connection back into the message box. There is no session yet the server
     * could be asked about, so one that may have arrived stays: it goes out again under its own id.
     */
    fun takeFirstMessageBack(id: String) {
        scope.launch {
            val settled =
                outbox.entries
                    .map { all -> all.firstOrNull { it.id == id } }
                    .first { it == null || it.state != OutboxState.Sending }
            if (settled != null && settled.result == null && !settled.mayHaveLeft) outbox.putBackInComposer(id)
        }
    }

    override fun retry(id: String) = outbox.retry(id)

    override fun pullBack(id: String) {
        val entry = outbox.entries.value.firstOrNull { it.id == id }
        if (entry != null && entry.result == null && !entry.mayHaveLeft) {
            // Nothing carrying it reached the server, so nothing there needs asking.
            outbox.putBackInComposer(id)
            return
        }
        val sessionId =
            entry
                ?.let { (it.target as? OutboxTarget.Session)?.sessionId ?: it.result?.sessionId }
                ?: id.substringBefore(SERVER_BUBBLE, missingDelimiterValue = "").ifEmpty { null }
                ?: return
        undoSend(sessionId)
    }

    /** Pulls every undelivered message of [sessionId] back into its composer and tells the person what came of it. */
    fun undoSend(sessionId: String) {
        scope.launch { report(ComposerReport.PulledBack(outbox.pullBackAll(sessionId))) }
    }

    override val texts: Flow<Map<String, String>> =
        drafts.drafts.map { entries -> entries.mapValues { it.value.text } }.distinctUntilChanged()

    override fun rewrite(
        draftKey: String,
        change: (String) -> String,
    ) = drafts.rewriteText(draftKey, change)

    suspend fun sendQueuedNow(sessionId: String): SessionActionResult =
        action {
            val answer: JsonObject = api.sendQueuedNow(sessionId)
            when (answer["status"]?.jsonPrimitive?.contentOrNull) {
                "sent" -> SessionActionResult.Done
                "nothing_queued" -> SessionActionResult.NothingToDo
                "refused" -> SessionActionResult.Refused(answer["reason"]?.jsonPrimitive?.contentOrNull)
                else -> SessionActionResult.Unavailable
            }
        }

    /**
     * Sends what the composer holds and has it reach the running turn at once instead of after it: the server takes
     * the message first, then hands over what waits.
     */
    suspend fun sendNow(target: OutboxTarget.Session): SessionActionResult {
        val entry = send(target) ?: return SessionActionResult.NothingToDo
        // It is out of the outbox once refused or landed, and has a result once the server took it.
        val taken =
            withTimeoutOrNull(SEND_NOW_WAIT_MS) {
                outbox.entries.first { all -> all.none { it.id == entry.id && it.result == null } }
            }
        return if (taken == null) SessionActionResult.Waiting else sendQueuedNow(target.sessionId)
    }

    suspend fun moveToBackground(sessionId: String): SessionActionResult =
        action {
            val answer = api.moveToBackground(sessionId)
            when (answer.status) {
                BackgroundStatus.Moved -> SessionActionResult.Done
                BackgroundStatus.NothingRunning -> SessionActionResult.NothingToDo
                BackgroundStatus.Refused -> SessionActionResult.Refused(answer.reason)
                else -> SessionActionResult.Unavailable
            }
        }

    /** Stops the turn Claude is running. */
    suspend fun interrupt(sessionId: String): SessionActionResult =
        action {
            api.cancelSession(sessionId)
            SessionActionResult.Done
        }

    private fun refused(refusal: ComposerReport.SendFailed) {
        refusal.reason?.let { reason -> _refusals.update { it + (refusal.draftKey to reason) } }
        if (refusal.reason == null || shown != refusal.draftKey) report(refusal)
    }

    /** Starts a closed session's process again here. */
    suspend fun resume(sessionId: String): SessionActionResult =
        action {
            api.resumeSession(sessionId)
            directory.refresh(sessionId)
            SessionActionResult.Done
        }

    /** The app is leaving the foreground: unconfirmed edits are written now rather than after their idle time. */
    fun onBackground() = drafts.flushAll()

    /** The app is back or the network returned: queued messages stop waiting out their backoff. */
    fun onForeground() = outbox.pumpAll()

    /** Polls the server's drafts while a composer is on screen; ends when the caller's coroutine does. */
    suspend fun pollWhileShown(intervalMs: Long = POLL_INTERVAL_MS) {
        while (true) {
            sync()
            outbox.sweep()
            delay(intervalMs)
        }
    }

    private suspend fun action(block: suspend () -> SessionActionResult): SessionActionResult =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            SessionActionResult.Failed(e.userMessage)
        }

    companion object {
        /** The area of the app's files that holds the outbox and the unconfirmed drafts. */
        const val FILES_AREA = "compose"

        const val POLL_INTERVAL_MS = 5_000L

        /** A connection that stumbles once or twice is no news; after this many attempts the bubble says so. */
        const val NOT_SENT_AFTER = 3

        /** How long "send now" waits for a slow connection before the message just goes in its turn. */
        const val SEND_NOW_WAIT_MS = 20_000L

        /** Separates the session id from the server's row id in the id of a bubble the server lists. */
        const val SERVER_BUBBLE = ":pending:"

        /**
         * The bubbles of one session, oldest first: this phone's own messages that the server has not
         * listed itself yet, then the server's lists. An entry the server already lists is drawn from
         * the server's row only, never twice.
         */
        fun pendingBubbles(
            sessionId: String,
            entries: List<OutboxEntry>,
            delivery: SessionDelivery,
        ): List<PendingBubble> {
            val listed = delivery.pendingSends.map { it.id }.toSet()
            val own =
                entries
                    .filter { it.result == null || it.result.messageId !in listed }
                    .map {
                        PendingBubble(
                            id = it.id,
                            text = it.text,
                            state =
                                when {
                                    it.result != null -> PendingState.Queued
                                    it.attempts >= NOT_SENT_AFTER -> PendingState.Failed
                                    else -> PendingState.Sending
                                },
                            canPullBack = true,
                            attachmentCount = it.draftAttachmentIds.size + it.inline.size,
                            outboxId = it.result?.messageId,
                        )
                    }
            val atServer =
                delivery.pendingSends.map {
                    PendingBubble(
                        "$sessionId$SERVER_BUBBLE${it.id}",
                        it.text,
                        PendingState.Queued,
                        canPullBack = true,
                        outboxId = it.id,
                    )
                }
            // Claude's own queue: it already holds these, so only "send now" moves them.
            val inClaude =
                delivery.queuedTexts.mapIndexed { index, text ->
                    PendingBubble("$sessionId:queued:$index", text, PendingState.Queued, canPullBack = false)
                }
            return own + atServer + inClaude
        }

        fun create(
            scope: CoroutineScope,
            api: ApiClient,
            deviceId: String,
            files: DiskStore,
            facts: TranscriptFacts,
            directory: SessionDirectory,
            clientModeOf: (sessionId: String) -> String? = { null },
            report: (ComposerReport) -> Unit,
        ): ComposerHub {
            val draftGateway = ApiDraftGateway(api)
            val drafts = DraftStore(scope, draftGateway, deviceId, files)
            val attachments = AttachmentStore(scope, ApiAttachmentGateway(api))
            val refusals = Channel<ComposerReport.SendFailed>(Channel.UNLIMITED)
            val outbox =
                Outbox(
                    scope,
                    ApiMessageGateway(api),
                    DiskOutboxStorage(files),
                    drafts,
                    attachments,
                    onFailed = { refusals.trySend(ComposerReport.SendFailed(it.draftKey, it.lastError)) },
                )
            val hub =
                ComposerHub(
                    scope,
                    api,
                    drafts,
                    attachments,
                    outbox,
                    draftGateway,
                    facts,
                    directory,
                    report = report,
                    clientModeOf = clientModeOf,
                    sentMessages = SentMessages(files),
                    note = TemporaryNote(files),
                )
            scope.launch { for (refused in refusals) hub.refused(refused) }
            return hub
        }
    }
}
