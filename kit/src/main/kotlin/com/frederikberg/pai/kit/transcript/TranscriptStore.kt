package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.AnswerBlockerStatus
import com.frederikberg.pai.contract.ForkResponse
import com.frederikberg.pai.contract.ImageText
import com.frederikberg.pai.contract.Message
import com.frederikberg.pai.contract.MessageType
import com.frederikberg.pai.contract.PendingSend
import com.frederikberg.pai.contract.ResumeStatus
import com.frederikberg.pai.contract.SseStatusEvent
import com.frederikberg.pai.kit.api.ForkAction
import com.frederikberg.pai.kit.api.MessageWindow
import com.frederikberg.pai.kit.composer.PendingBubble
import com.frederikberg.pai.kit.live.ConnectionState
import com.frederikberg.pai.kit.live.SessionEvent
import com.frederikberg.pai.kit.live.SessionEventBus
import com.frederikberg.pai.kit.markdown.MarkdownBlock
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.net.RawBody
import com.frederikberg.pai.kit.openitems.AnswerLines
import com.frederikberg.pai.kit.openitems.ItemMarker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import java.time.ZoneId

sealed interface TranscriptPhase {
    data object Loading : TranscriptPhase

    data object Ready : TranscriptPhase

    /** The first page could not be read; [message] is in words for the person. */
    data class Failed(
        val message: String,
    ) : TranscriptPhase

    /** The session does not exist any more. */
    data object Gone : TranscriptPhase
}

/** Where the screen puts the list once; [serial] grows with every new landing, so the screen applies each exactly once. */
data class Landing(
    val target: LandingTarget,
    /** The first row of the target message; null for the end. */
    val rowKey: String?,
    val serial: Int,
)

/** What a session was opened to show besides the reader's own place. */
sealed interface Jump {
    data class ToMessage(
        val messageId: Long,
    ) : Jump

    /** The message a notification points at, read from the notification first. */
    data class ToNotification(
        val notificationId: String,
    ) : Jump
}

/** A search inside one session: the server's matching ids, ascending, and which one the reader is on. */
data class TranscriptSearch(
    val open: Boolean = false,
    val query: String = "",
    /** A kind of message instead of text: `user`, `agent`, `notification`, `boundary`, `agent_invocation`. */
    val kind: String? = null,
    val hits: List<Long> = emptyList(),
    /** Into [hits]; -1 while there are none. */
    val current: Int = -1,
    val total: Int = 0,
    val capped: Boolean = false,
    val loading: Boolean = false,
    /** A failed request, never shown as "no results". */
    val error: String? = null,
) {
    val currentId: Long? get() = hits.getOrNull(current)
}

/** Everything the transcript screen draws. */
data class TranscriptState(
    val phase: TranscriptPhase = TranscriptPhase.Loading,
    val rows: List<TranscriptRow> = emptyList(),
    val hasOlder: Boolean = false,
    val hasNewer: Boolean = false,
    val loadingOlder: Boolean = false,
    val olderFailed: Boolean = false,
    val loadingNewer: Boolean = false,
    val status: SseStatusEvent? = null,
    val processing: Boolean = false,
    /** The session's token count as the stream last reported it. */
    val sessionTokens: Long? = null,
    /** The list keeps itself at the live edge. */
    val following: Boolean = true,
    /** Messages that arrived while the reader was away from the live edge. */
    val newCount: Int = 0,
    /** The newest message held, whether or not a row of its own draws it. */
    val newestMessageId: Long? = null,
    /** Counts up each time the reader asks for the end; the list answers each count with one immediate scroll. */
    val endRequest: Int = 0,
    val landing: Landing? = null,
    /** The message the reader was sent to, marked until the next landing. */
    val marked: Long? = null,
    val link: ConnectionState = ConnectionState.Connected,
    /** A visit holds the live stream open; false before the first visit and after it ends, whatever [link] last said. */
    val streaming: Boolean = false,
    /** The blocker option being answered right now. */
    val answeringKey: String? = null,
    val restarting: Boolean = false,
    val search: TranscriptSearch = TranscriptSearch(),
    /** Words for the person about something that just happened; the screen shows each once and clears it. */
    val notice: String? = null,
)

/**
 * One session's transcript as the screen draws it: a bounded window of its messages turned into rows,
 * kept current by the live stream, with the rules for the reader's place around it.
 *
 * The first page is read over REST and the stream then opens after its newest entry: a stream
 * without a resume point replays the whole history, which a phone has no use for, and one resumed
 * there delivers exactly what followed. Older pages are read on demand and joined above. A message
 * arriving while the reader is away from the live edge joins the window below and is counted, never
 * scrolled to. What the stream says that other parts of the app need (status, draft, arc) is passed
 * on through [bus].
 */
class TranscriptStore(
    val sessionId: String,
    private val remote: TranscriptRemote,
    private val scope: CoroutineScope,
    private val positions: ReadPositions = ReadPositions(),
    private val facts: TranscriptFactsBook = TranscriptFactsBook(),
    private val bus: SessionEventBus? = null,
    private val ownPending: Flow<List<PendingBubble>> = emptyFlow(),
    private val saveDelayMs: Long = SAVE_DELAY_MS,
    /** Off where nothing serves a stream (canned data): the transcript then draws from REST alone. */
    private val live: Boolean = true,
) {
    private val lock = Any()
    private var window = TranscriptWindow()
    private val latch = FollowLatch()
    private val rowCache = HashMap<Long, List<TranscriptRow>>()
    private var opened = false
    private var openJob: Job? = null
    private var streamJob: Job? = null
    private var pendingJob: Job? = null
    private var olderJob: Job? = null
    private var newerJob: Job? = null
    private var saveJob: Job? = null
    private var searchJob: Job? = null
    private var landingSerial = 0
    private var own: List<PendingBubble> = emptyList()

    /** The newest entry id the stream or a tail read has delivered: where a stream resumes, whatever part of the history the window holds. */
    private var liveNewestId: Long? = null

    /** Messages that arrived below the reader while following was off. */
    private var pendingNew = 0

    private val _state = MutableStateFlow(TranscriptState())
    val state: StateFlow<TranscriptState> = _state.asStateFlow()

    /**
     * A visit begins: the first one reads the newest page, later ones keep the window this store
     * already holds. Either way the landing is worked out anew (the remembered read position, or
     * [jump]) and the stream opens.
     */
    fun start(
        persisted: PersistedReadPosition? = null,
        jump: Jump? = null,
    ) {
        positions.beginVisit(sessionId)
        // A screen shows the list from its landing on; the previous visit's landing is not this one's.
        publish(rebuild = false) { it.copy(landing = null, marked = null) }
        openJob?.cancel()
        openJob =
            scope.launch {
                val first = synchronized(lock) { !opened }
                if (first && !readTail()) return@launch
                land(persisted, jump)
                openStream()
            }
        pendingJob?.cancel()
        pendingJob =
            scope.launch {
                ownPending.collect { bubbles ->
                    synchronized(lock) { own = bubbles }
                    publish { it }
                }
            }
    }

    /**
     * The visit ends: the find bar closes, the stream closes and the position recorded since the last
     * save is saved. The store outlives the screen, so a bar left open would replace the composer of
     * the next visit.
     */
    fun stop() {
        positions.endVisit(sessionId)
        closeSearch()
        // The next screen lands anew; it must not apply this visit's landing before its own is worked out.
        publish(rebuild = false) { it.copy(landing = null, streaming = false) }
        openJob?.cancel()
        streamJob?.cancel()
        pendingJob?.cancel()
        saveJob?.cancel()
        scope.launch { saveNow() }
    }

    /** After a failed first page. */
    fun retry() {
        if (_state.value.phase !is TranscriptPhase.Failed) return
        publish(rebuild = false) { it.copy(phase = TranscriptPhase.Loading) }
        start()
    }

    private suspend fun readTail(): Boolean {
        val tail =
            try {
                remote.page(sessionId, MessageWindow.Tail, PAGE_SIZE)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                val phase =
                    if (e.statusCode == 404 ||
                        e.statusCode == 410
                    ) {
                        TranscriptPhase.Gone
                    } else {
                        TranscriptPhase.Failed(e.userMessage)
                    }
                publish(rebuild = false) { it.copy(phase = phase) }
                return false
            }
        synchronized(lock) {
            window = TranscriptWindow.opened(tail, PAGE_SIZE)
            rowCache.clear()
            opened = true
            liveNewestId =
                maxOf(liveNewestId ?: Long.MIN_VALUE, window.newestId ?: Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }
        }
        facts.opened(sessionId, window.newestId, tail.count(::isPersonsEntry))
        return true
    }

    private suspend fun land(
        persisted: PersistedReadPosition?,
        jump: Jump?,
    ) {
        val target = jump?.let { resolve(it) }
        val found = target != null && locate(target)
        val landing =
            if (found) {
                LandingTarget.Target(target)
            } else {
                val anchor = positions.seed(sessionId, persisted)
                anchor?.let { locate(it.lastSeen?.messageId ?: it.top.messageId) }
                LandingTarget.of(anchor, synchronized(lock) { window.messages.map { it.id } })
            }
        synchronized(lock) {
            if (landing == LandingTarget.End) {
                latch.engage()
                pendingNew = 0
            } else {
                latch.restoredAwayFromEnd()
            }
        }
        if (jump != null && !found) notice("That message could not be found in this session.")
        setLanding(landing)
    }

    private suspend fun resolve(jump: Jump): Long? =
        when (jump) {
            is Jump.ToMessage -> jump.messageId
            is Jump.ToNotification ->
                try {
                    remote.notificationMessageId(jump.notificationId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: ApiError) {
                    null
                }
        }

    /** Makes [messageId] part of the window: already held, or the page around it folded in or put in its place. False when it is not a message of this session. */
    private suspend fun locate(messageId: Long): Boolean {
        if (synchronized(lock) { window.holds(messageId) }) return true
        val page =
            try {
                remote.page(sessionId, MessageWindow.Around(messageId), PAGE_SIZE)
            } catch (e: CancellationException) {
                throw e
            } catch (_: ApiError) {
                return false
            }
        synchronized(lock) {
            val next = window.located(page, messageId, PAGE_SIZE)
            if (next.messages.firstOrNull()?.id != window.messages.firstOrNull()?.id ||
                next.messages.size != window.messages.size
            ) {
                val keep = next.messages.mapTo(HashSet()) { it.id }
                rowCache.keys.retainAll(keep)
            }
            window = next
            return window.holds(messageId)
        }
    }

    private fun setLanding(
        target: LandingTarget,
        row: String? = null,
    ) {
        publish { it }
        val key =
            row ?: when (target) {
                LandingTarget.End -> null
                is LandingTarget.Message ->
                    target.rowKey?.takeIf { key -> _state.value.rows.any { it.key == key } }
                        ?: firstRowKey(target.messageId)
                is LandingTarget.LastSeen -> lastRowKey(target.messageId)
                is LandingTarget.Target -> firstRowKey(target.messageId)
            }
        publish {
            it.copy(
                phase = TranscriptPhase.Ready,
                landing = Landing(target, key, ++landingSerial),
                marked = (target as? LandingTarget.Target)?.messageId,
            )
        }
    }

    /** The row that draws [messageId], or the next one when it draws nothing. */
    private fun firstRowKey(messageId: Long): String? {
        val rows = _state.value.rows
        val row =
            rows.firstOrNull { it.draws(messageId) }
                ?: rows.firstOrNull { (TranscriptRow.messageIdOf(it.key) ?: Long.MIN_VALUE) > messageId }
        return row?.key
    }

    /** The last row that draws [messageId] or, when it draws nothing, what came before it. */
    private fun lastRowKey(messageId: Long): String? {
        val rows = _state.value.rows
        val row =
            rows.lastOrNull { it.draws(messageId) }
                ?: rows.lastOrNull { (TranscriptRow.messageIdOf(it.key) ?: Long.MAX_VALUE) < messageId }
        return row?.key
    }

    private fun TranscriptRow.draws(messageId: Long): Boolean =
        if (this is TranscriptRow.Activity) holds(messageId) else TranscriptRow.messageIdOf(key) == messageId

    /** The screen wrote the landing to the list; from now on its scrolls are the reader's position. */
    fun landed() = positions.finishLanding(sessionId)

    private fun openStream() {
        if (!live) return
        val resume = synchronized(lock) { liveNewestId }
        publish(rebuild = false) { it.copy(streaming = true) }
        streamJob?.cancel()
        streamJob =
            scope.launch {
                remote.signals(sessionId, resume).collect { handle(it, freshStream = resume == null) }
            }
    }

    private fun handle(
        signal: TranscriptSignal,
        freshStream: Boolean,
    ) {
        when (signal) {
            is TranscriptSignal.Link -> publish(rebuild = false) { it.copy(link = signal.state) }
            is TranscriptSignal.Gone -> publish(rebuild = false) { it.copy(phase = TranscriptPhase.Gone) }
            is TranscriptSignal.Event -> handle(signal.event, freshStream)
        }
    }

    private fun handle(
        event: SessionEvent,
        freshStream: Boolean,
    ) {
        when (event) {
            is SessionEvent.Init -> {
                event.page.sessionTokens?.let { tokens -> publish(rebuild = false) { it.copy(sessionTokens = tokens) } }
                onInit(event.page.entries, freshStream)
            }
            is SessionEvent.Batch -> {
                event.batch.sessionTokens?.let { tokens ->
                    publish(rebuild = false) { it.copy(sessionTokens = tokens) }
                }
                arrived(event.batch.entries, opening = false)
            }
            is SessionEvent.Status -> {
                bus?.publish(sessionId, event)
                publish { it.copy(status = event.status) }
            }
            is SessionEvent.Processing -> publish(rebuild = false) { it.copy(processing = event.processing.processing) }
            is SessionEvent.Draft, is SessionEvent.Arc -> bus?.publish(sessionId, event)
            is SessionEvent.Unrecognised, is SessionEvent.Undecodable -> Unit
        }
    }

    private fun onInit(
        entries: List<Message>,
        freshStream: Boolean,
    ) {
        val (empty, newest) = synchronized(lock) { window.messages.isEmpty() to liveNewestId }
        // A stream without a resume point sends its newest page and then the whole history, older
        // pages last: only what follows the newest entry already read is new.
        if (freshStream && newest != null && entries.isNotEmpty() && entries.all { it.id <= newest }) {
            synchronized(lock) { window = window.copy(hasOlder = true) }
            publish { it }
            return
        }
        arrived(entries, opening = freshStream && empty)
    }

    private fun arrived(
        entries: List<Message>,
        opening: Boolean,
    ) {
        if (entries.isEmpty()) return
        synchronized(lock) {
            val before = liveNewestId ?: Long.MIN_VALUE
            val fresh = entries.filter { it.id > before }.distinctBy { it.id }
            if (fresh.isNotEmpty()) {
                val newest = fresh.maxOf { it.id }
                liveNewestId = newest
                facts.arrived(sessionId, newest, fresh.count(::isPersonsEntry))
            }
            if (opening) {
                window = TranscriptWindow.opened(entries, PAGE_SIZE)
            } else {
                val (next, added) = window.arrived(entries)
                entries.forEach { rowCache.remove(it.id) }
                window = next
                val shownNew = if (added > 0) fresh.count(MessageRouting::isRead) else 0
                if ((!latch.following || window.hasNewer) && shownNew > 0) pendingNew += shownNew
            }
            if (latch.following && window.messages.size > LIVE_WINDOW_LIMIT) trimLocked()
        }
        publish { it }
    }

    private fun trimLocked() {
        window = window.trimmedToNewest(LIVE_WINDOW_LIMIT)
        val keep = window.messages.mapTo(HashSet()) { it.id }
        rowCache.keys.retainAll(keep)
    }

    /** Reads the page before the oldest held message and joins it above. */
    fun loadOlder() {
        val before =
            synchronized(lock) {
                if (!window.hasOlder || olderJob?.isActive == true) return
                window.oldestId ?: return
            }
        publish(rebuild = false) { it.copy(loadingOlder = true, olderFailed = false) }
        olderJob =
            scope.launch {
                try {
                    val page = remote.page(sessionId, MessageWindow.Before(before), PAGE_SIZE)
                    synchronized(lock) { window = window.withOlder(page, PAGE_SIZE) }
                    publish { it.copy(loadingOlder = false) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: ApiError) {
                    publish(rebuild = false) { it.copy(loadingOlder = false, olderFailed = true) }
                }
            }
    }

    /** Reads the page after the newest held message, for a window opened further back than the live edge. */
    fun loadNewer() {
        val after =
            synchronized(lock) {
                if (!window.hasNewer || newerJob?.isActive == true) return
                window.newestId ?: return
            }
        publish(rebuild = false) { it.copy(loadingNewer = true) }
        newerJob =
            scope.launch {
                try {
                    val page = remote.page(sessionId, MessageWindow.After(after), PAGE_SIZE)
                    synchronized(lock) {
                        window = window.withNewer(page, PAGE_SIZE)
                        // Joined up with the live edge: what was counted as arrived is now in the window.
                        if (!window.hasNewer && !latch.following) pendingNew = 0
                    }
                    publish { it.copy(loadingNewer = false) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: ApiError) {
                    publish(rebuild = false) { it.copy(loadingNewer = false) }
                }
            }
    }

    /** A finger went down on the list, or a fling the reader started is carrying it. */
    fun readerBeganMoving() = synchronized(lock) { latch.readerBeganMoving() }

    fun readerStoppedMoving() = synchronized(lock) { latch.readerStoppedMoving() }

    /** Called before the app writes the scroll position itself. */
    fun appWillScroll() = synchronized(lock) { latch.appWillScroll() }

    /** A scroll sample; it re-arms or releases following only while the reader's own motion produced it. */
    fun scrolled(atEnd: Boolean) {
        val changed =
            synchronized(lock) {
                // A window without the live edge can never be at the end, whatever the geometry says.
                latch.sample(atEnd && !window.hasNewer)
            }
        if (!changed) return
        synchronized(lock) {
            if (latch.following) {
                pendingNew = 0
                if (window.messages.size > LIVE_WINDOW_LIMIT) trimLocked()
            }
        }
        publish { it.copy(marked = if (latch.following) null else it.marked) }
    }

    /** The reader asked for the end: following resumes and the list scrolls there once. A window without the live edge is replaced by the newest page first. */
    fun jumpToEnd() {
        val needsTail = synchronized(lock) { window.hasNewer }
        if (!needsTail) {
            synchronized(lock) {
                latch.engage()
                pendingNew = 0
                if (window.messages.size > LIVE_WINDOW_LIMIT) trimLocked()
            }
            publish { it.copy(endRequest = it.endRequest + 1, marked = null) }
            return
        }
        scope.launch {
            try {
                val tail = remote.page(sessionId, MessageWindow.Tail, PAGE_SIZE)
                synchronized(lock) {
                    window = TranscriptWindow.opened(tail, PAGE_SIZE)
                    rowCache.keys.retainAll(window.messages.mapTo(HashSet()) { it.id })
                    latch.engage()
                    pendingNew = 0
                }
                publish { it.copy(endRequest = it.endRequest + 1, marked = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                notice(e.userMessage)
            }
        }
    }

    /** Reads the newest page again in place of the window: a reset removed what followed a message. */
    fun reloadTail() {
        scope.launch {
            try {
                val tail = remote.page(sessionId, MessageWindow.Tail, PAGE_SIZE)
                synchronized(lock) {
                    window = TranscriptWindow.opened(tail, PAGE_SIZE)
                    rowCache.clear()
                    latch.engage()
                    pendingNew = 0
                }
                publish { it.copy(endRequest = it.endRequest + 1, marked = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: ApiError) {
                // A failed read leaves the window as it was.
            }
        }
    }

    /**
     * Where the reader is, reported by the screen as the list moves: the message at the top of the
     * viewport, and the newest message on screen when the list sits at its end. Taken only between the
     * landing and the end of the visit; saved after the list has rested a moment.
     */
    fun reportPosition(
        top: RowPosition,
        lastSeen: RowPosition?,
    ) {
        // Some messages draw no row and a run draws one for many: at the last row everything has been seen.
        val lastRow =
            _state.value.rows
                .lastOrNull { TranscriptRow.messageIdOf(it.key) != null }
                ?.key
        val newest = synchronized(lock) { window.newestId }
        val seen = if (newest != null && lastSeen?.rowKey == lastRow) lastSeen?.copy(messageId = newest) else lastSeen
        if (!positions.record(sessionId, ReadAnchor(top, seen))) return
        saveJob?.cancel()
        saveJob =
            scope.launch {
                delay(saveDelayMs)
                saveNow()
            }
    }

    private suspend fun saveNow() {
        val anchor = positions.takePendingSave(sessionId) ?: return
        val payload = anchor.payload(hasNewer = synchronized(lock) { window.hasNewer })
        try {
            val savedAt = remote.saveReadPosition(sessionId, payload.messageId, payload.offsetPx, payload.atBottom)
            ServerTime.instant(savedAt)?.let { positions.saved(sessionId, it) }
        } catch (e: CancellationException) {
            positions.saveFailed(sessionId)
            throw e
        } catch (_: ApiError) {
            positions.saveFailed(sessionId)
        }
    }

    /** Presses the option [key] of the question the session stops at; [onTaken] once the server has the answer. */
    fun answerBlocker(
        key: String,
        onTaken: suspend () -> Unit = {},
    ) {
        if (_state.value.answeringKey != null || _state.value.restarting) return
        publish(rebuild = false) { it.copy(answeringKey = key) }
        scope.launch {
            val failure =
                try {
                    remote.answerBlocker(sessionId, key).takeIf { it.status == AnswerBlockerStatus.Error }?.let {
                        it.detail ?: "Failed to send the answer."
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ApiError) {
                    e.userMessage
                }
            if (failure == null) onTaken()
            publish(rebuild = false) { it.copy(answeringKey = null, notice = failure ?: it.notice) }
        }
    }

    /** Stops the session's process and launches it again: what repairs a pane the server cannot reach. */
    fun restart() {
        if (_state.value.answeringKey != null || _state.value.restarting) return
        publish(rebuild = false) { it.copy(restarting = true) }
        scope.launch {
            val failure =
                try {
                    val answer = remote.restart(sessionId)
                    if (answer.status ==
                        ResumeStatus.Refused
                    ) {
                        answer.detail ?: "This session could not be resumed."
                    } else {
                        null
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ApiError) {
                    e.userMessage
                }
            publish(rebuild = false) { it.copy(restarting = false, notice = failure ?: it.notice) }
        }
    }

    // --- Search -------------------------------------------------------------------------------

    fun openSearch() = publish(rebuild = false) { it.copy(search = it.search.copy(open = true)) }

    fun closeSearch() {
        searchJob?.cancel()
        publish(rebuild = false) { it.copy(search = TranscriptSearch(), marked = null) }
    }

    /** Text to find; a search runs once typing pauses. Typing leaves a kind search. */
    fun searchText(query: String) {
        publish(rebuild = false) { it.copy(search = it.search.copy(query = query, kind = null, error = null)) }
        runSearch(query.trim().takeIf { it.isNotEmpty() }, null, debounce = true)
    }

    /** Steps through one kind of message instead of text; null goes back to text. */
    fun searchKind(kind: String?) {
        publish(rebuild = false) {
            it.copy(
                search =
                    it.search.copy(
                        kind = kind,
                        query =
                            if (kind !=
                                null
                            ) {
                                ""
                            } else {
                                it.search.query
                            },
                        error = null,
                    ),
            )
        }
        runSearch(null, kind, debounce = false)
    }

    private fun runSearch(
        text: String?,
        kind: String?,
        debounce: Boolean,
    ) {
        searchJob?.cancel()
        if (text == null && kind == null) {
            publish(rebuild = false) {
                it.copy(search = it.search.copy(hits = emptyList(), current = -1, total = 0, loading = false))
            }
            return
        }
        searchJob =
            scope.launch {
                if (debounce) delay(SEARCH_DELAY_MS)
                publish(rebuild = false) { it.copy(search = it.search.copy(loading = true)) }
                try {
                    val result = remote.find(sessionId, text, kind)
                    val hits = result.messageIds.sorted()
                    publish(rebuild = false) {
                        it.copy(
                            search =
                                it.search.copy(
                                    hits = hits,
                                    current = hits.lastIndex,
                                    total = maxOf(result.total, hits.size),
                                    capped = result.capped,
                                    loading = false,
                                ),
                        )
                    }
                    hits.lastOrNull()?.let { goTo(it) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ApiError) {
                    publish(rebuild = false) {
                        it.copy(
                            search =
                                it.search.copy(
                                    hits = emptyList(),
                                    current = -1,
                                    total = 0,
                                    loading = false,
                                    error = e.userMessage,
                                ),
                        )
                    }
                }
            }
    }

    /** The next older hit. */
    fun searchOlder() = step(-1)

    /** The next newer hit. */
    fun searchNewer() = step(+1)

    private fun step(by: Int) {
        val search = _state.value.search
        val next = (search.current + by).coerceIn(0, (search.hits.size - 1).coerceAtLeast(0))
        if (search.hits.isEmpty() || next == search.current) return
        publish(rebuild = false) { it.copy(search = it.search.copy(current = next)) }
        scope.launch { goTo(search.hits[next]) }
    }

    /** Takes the reader to an open item, or to its message when the item has no row of its own. */
    fun showItem(
        messageId: Long,
        marker: ItemMarker?,
    ) {
        scope.launch { goTo(messageId, marker) }
    }

    private suspend fun goTo(
        messageId: Long,
        marker: ItemMarker? = null,
    ) {
        if (!locate(messageId)) {
            notice("That message is not in this session any more.")
            return
        }
        synchronized(lock) { latch.restoredAwayFromEnd() }
        publish { it }
        val item =
            _state.value.rows.firstOrNull {
                it is TranscriptRow.Question && it.marker == marker && TranscriptRow.messageIdOf(it.key) == messageId
            }
        setLanding(LandingTarget.Target(messageId), item?.key)
    }

    // --- From a message, and about the session --------------------------------------------------

    /** Clones or resets the session from [messageId]; a reset reads the transcript again from its tail. */
    suspend fun fork(
        messageId: Long,
        action: ForkAction,
    ): ForkResponse {
        val answer = remote.fork(sessionId, messageId, action)
        if (action == ForkAction.Reset) reloadTail()
        return answer
    }

    /** A file the session's machine holds, for the pictures and chips in rows. */
    suspend fun attachment(path: String): RawBody = remote.attachment(sessionId, path)

    /** The text of a picture the session names, read now: for one that was not sent as text. */
    suspend fun attachmentText(path: String): ImageText = remote.attachmentText(sessionId, path)

    /** What became of the picture [path] of message [messageId] when it was to go as text, from the rows as they stand. */
    fun readingOf(
        messageId: Long?,
        path: String,
    ): ImageText? = TranscriptPictures.readingOf(_state.value.rows, messageId, path)

    /** The whole body behind a row's "show more", or null when its message cannot be read. */
    suspend fun fullText(rowKey: String): FullText? = messageOf(rowKey)?.let { FullText.of(it, rowKey) }

    /** The [index]th table of a row, for a screen of its own. */
    suspend fun table(
        rowKey: String,
        index: Int,
    ): MarkdownBlock.Table? = messageOf(rowKey)?.let { FullText.tables(it, rowKey).getOrNull(index) }

    /** The message behind a row; read again when the window does not hold it, as after the app was restarted on its page. */
    private suspend fun messageOf(rowKey: String): Message? {
        val id = TranscriptRow.messageIdOf(rowKey) ?: return null
        synchronized(lock) { window.messages.firstOrNull { it.id == id } }?.let { return it }
        return try {
            remote.page(sessionId, MessageWindow.Around(id), 1).firstOrNull { it.id == id }
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiError) {
            null
        }
    }

    /** Every picture the window shows, in transcript order, for the viewer to step through. */
    fun pictures(): List<TranscriptPicture> = TranscriptPictures.of(_state.value.rows)

    fun noticeShown() = publish(rebuild = false) { it.copy(notice = null) }

    private fun notice(text: String) = publish(rebuild = false) { it.copy(notice = text) }

    private fun publish(
        rebuild: Boolean = true,
        change: (TranscriptState) -> TranscriptState,
    ) {
        synchronized(lock) {
            val changed = change(_state.value)
            val next =
                if (rebuild) {
                    changed.copy(
                        rows = rows(changed.status, changed.rows),
                        newestMessageId = window.newestId,
                        hasOlder = window.hasOlder,
                        hasNewer = window.hasNewer,
                        following = latch.following,
                        newCount = pendingNew,
                    )
                } else {
                    changed.copy(following = latch.following, newCount = pendingNew)
                }
            _state.value = next
        }
    }

    private fun rows(
        status: SseStatusEvent?,
        shown: List<TranscriptRow>,
    ): List<TranscriptRow> {
        val drawn =
            window.messages
                .filter(MessageRouting::isShown)
                .flatMap { message -> rowCache.getOrPut(message.id) { MessageRouting.rows(message) } }
        val zone = ZoneId.systemDefault()
        val out =
            ActivityFold.withTimes(ActivityFold.fold(drawn, shown)) { it.atZone(zone).toLocalDate() }.toMutableList()
        // Pending sends sit below the newest message, so only a window that reaches it shows them.
        if (!window.hasNewer) out += pendingRows(status)
        return out
    }

    private fun pendingRows(status: SseStatusEvent?): List<TranscriptRow> {
        // A send the transcript already holds, or the server lists once more beside the phone's own
        // bubble of it, is drawn once: by its server id.
        val confirmed = window.messages.mapNotNullTo(HashSet()) { it.outboxId }
        val shown = own.filter { it.outboxId == null || it.outboxId !in confirmed }
        val mine =
            shown.map {
                TranscriptRow.Pending(
                    "o${it.id}",
                    Bounded.of(AnswerLines.withoutLabels(it.text), RowBounds.USER_LINES),
                    held = false,
                    ownId = it.id,
                    state = it.state,
                    canPullBack = it.canPullBack,
                    attachmentCount = it.attachmentCount,
                )
            }
        val known = own.mapNotNullTo(HashSet()) { it.outboxId }
        val theirs =
            status
                ?.pendingSends
                .orEmpty()
                .filter { it.id !in confirmed && it.id !in known }
                .map(::serverPending)
        return mine + theirs
    }

    private fun serverPending(send: PendingSend): TranscriptRow =
        TranscriptRow.Pending(
            "p${send.id}",
            Bounded.of(AnswerLines.withoutLabels(send.text), RowBounds.USER_LINES),
            send.held,
        )

    companion object {
        const val PAGE_SIZE = 100

        /** The window is trimmed to its newest page this far past, only while the reader follows the live edge. */
        const val LIVE_WINDOW_LIMIT = 600

        /** How long the list rests before its position is saved. */
        const val SAVE_DELAY_MS = 2_000L

        const val SEARCH_DELAY_MS = 300L

        /** What the composer counts to see a send arrive: the person's own entries, never machinery. */
        fun isPersonsEntry(message: Message): Boolean = message.type == MessageType.User && message.subtype == null
    }
}
