package com.frederikberg.pai.kit.openitems

import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemOwnerKind
import com.frederikberg.pai.contract.OpenItemState
import com.frederikberg.pai.contract.OpenItemsResponse
import com.frederikberg.pai.kit.api.dismissOpenItem
import com.frederikberg.pai.kit.api.getOpenItems
import com.frederikberg.pai.kit.api.getSessionOpenItems
import com.frederikberg.pai.kit.api.pickOpenItem
import com.frederikberg.pai.kit.api.reopenOpenItem
import com.frederikberg.pai.kit.api.todoOpenItem
import com.frederikberg.pai.kit.api.transferOpenItem
import com.frederikberg.pai.kit.cache.DiskStore
import com.frederikberg.pai.kit.drafts.DraftLines
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** The server calls the open items store needs, as an interface so a test can answer them. */
interface OpenItemsRemote {
    suspend fun list(): OpenItemsResponse

    /** One session's items in every state. */
    suspend fun listOfSession(sessionId: String): OpenItemsResponse

    suspend fun pick(
        id: String,
        pick: String?,
    ): OpenItem

    suspend fun dismiss(id: String): OpenItem

    suspend fun todo(id: String): OpenItem

    suspend fun reopen(id: String): OpenItem

    suspend fun transfer(
        id: String,
        to: TransferTarget,
    ): OpenItem
}

class ApiOpenItemsRemote(
    private val api: ApiClient,
) : OpenItemsRemote {
    override suspend fun list() = api.getOpenItems()

    override suspend fun listOfSession(sessionId: String) = api.getSessionOpenItems(sessionId)

    override suspend fun pick(
        id: String,
        pick: String?,
    ) = api.pickOpenItem(id, pick)

    override suspend fun dismiss(id: String) = api.dismissOpenItem(id)

    override suspend fun todo(id: String) = api.todoOpenItem(id)

    override suspend fun reopen(id: String) = api.reopenOpenItem(id)

    override suspend fun transfer(
        id: String,
        to: TransferTarget,
    ) = api.transferOpenItem(id, to)
}

/** What every surface of open items draws from. */
data class OpenItemsState(
    /** Every open item of the caller's namespaces, plus the ones just closed here that still show their Undo. */
    val items: List<OpenItem> = emptyList(),
    /** Each watched session's items in every state, as the server last listed them. */
    val listed: Map<String, List<OpenItem>> = emptyMap(),
    /** False until the first read answered, so an empty list is not mistaken for a loading one. */
    val loaded: Boolean = false,
    /** Why the last read failed; cleared by the next one that works. */
    val loadError: String? = null,
    /** Why the last write failed; stays until the next write works, a read never clears it. */
    val error: String? = null,
    /** The items whose close or reopen is in flight. */
    val busy: Set<String> = emptySet(),
    /** The text of every draft this phone holds, by draft key: the messages the items' lines are read from. */
    val draftTexts: Map<String, String> = emptyMap(),
) {
    val openItems: List<OpenItem> get() = items.filter { it.isOpen }
    val summary: OpenItemSummary get() = OpenItemSummary.of(items)

    /** One session's items as the pin shows them, in reading order. */
    fun itemsOfSession(sessionId: String): List<OpenItem> = items.filter { it.owner.sessionId == sessionId }

    /** The items the next new session takes over. */
    val slotItems: List<OpenItem> get() = items.filter { it.owner.kind == OpenItemOwnerKind.New }

    /** The line the owner's message holds for [item], null when it holds none. */
    fun lineOf(item: OpenItem): String? {
        val label = item.label ?: return null
        val text = item.owner.draftKey?.let(draftTexts::get) ?: return null
        return AnswerLines.itemAnswers(text)[label]
    }

    /** One session's items in every state, null before its first read. */
    fun listedOfSession(sessionId: String): List<OpenItem>? =
        listed[sessionId]?.let { mergedSessionItems(it, items, sessionId) }
}

/**
 * Every open item of the caller's namespaces, decisions and suggestions alike: the Open items list,
 * the session's pin and the cards inside replies all read it. A pick is stored on the item on the
 * server (visible on every device, editable until sent); this store holds no pick of its own beyond
 * what its [PickSaver] still has to deliver. Refreshed on the account stream's `decisions` signal, on
 * every stream (re)connect ([refreshOn]) and when a surface of items appears.
 *
 * A Todo or Dismiss leaves the item in the list (state `todo` or `dismissed`) until [clearClosed], so
 * its card can show Undo where it stood. Writes run in [scope], so a card that leaves the screen
 * mid-save does not abandon its write.
 */
class OpenItemsStore(
    private val remote: OpenItemsRemote,
    private val scope: CoroutineScope,
    private val drafts: DraftLines,
    private val canDecide: () -> Boolean,
    /** Returns once `/api/me` has answered, so a read asked for at a cold start waits for the role. */
    private val awaitKnown: suspend () -> Unit = {},
    refreshOn: Flow<Unit> = emptyFlow(),
    retryOn: Flow<Unit> = emptyFlow(),
    private val pause: suspend (Long) -> Unit = { delay(it) },
    /** Where picks the server has not taken yet survive a process death; null keeps them in memory only. */
    disk: DiskStore? = null,
    io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val mutableState = MutableStateFlow(OpenItemsState())
    val state: StateFlow<OpenItemsState> = mutableState.asStateFlow()

    private val saver = PickSaver(scope, { id, pick -> remote.pick(id, pick) }, pause, disk, io)

    /** The saver every surface of items shares, so a report's page draws the picks still on their way too. */
    val pickSaver: PickSaver get() = saver

    /** Reads are numbered as they start; one applies only when newer than the last applied. */
    private val loadSequence = AtomicInteger()
    private var appliedLoad = 0
    private val sessionSequences = ConcurrentHashMap<String, Int>()
    private val appliedSessions = ConcurrentHashMap<String, Int>()
    private val pickSequences = ConcurrentHashMap<String, Int>()
    private val watchers = ConcurrentHashMap<String, Int>()
    private val keptClosed = ConcurrentHashMap<String, OpenItem>()

    /** What was answered by a message sent from this phone, by item, until the server's own reads say so. */
    private val sent = ConcurrentHashMap<String, String>()
    private val applyLock = Any()

    init {
        scope.launch { refreshOn.collect { refresh() } }
        scope.launch { retryOn.collect { saver.retryNow() } }
        scope.launch { drafts.texts.collect { texts -> mutableState.update { it.copy(draftTexts = texts) } } }
        scope.launch { saver.restore().forEach { (id, delivery) -> launch { settleRestored(id, delivery) } } }
    }

    /** A pick an earlier process left on its way: shown as picked from the start, then as the server answers. */
    private suspend fun settleRestored(
        id: String,
        delivery: Deferred<OpenItem>,
    ) {
        saver.pending(id)?.let { waiting -> replace(id) { if (it.isOpen) it.copy(pick = waiting.text) else it } }
        try {
            val saved = delivery.await()
            if (saver.pending(id) == null) replace(id) { saved }
        } catch (error: CancellationException) {
            throw error
        } catch (error: ApiError) {
            setError(message(error, "That pick could not be saved."))
            refresh()
        }
    }

    /** One session's items in every state: what the cards inside its replies draw. Null before its first read. */
    fun itemsOfSession(sessionId: String): Flow<List<OpenItem>?> =
        state.map { it.listedOfSession(sessionId) }.distinctUntilChanged()

    // region Reading

    /** Reads every open item, and every watched session's items, again. Best effort: a failed read keeps what was shown. */
    suspend fun refresh() {
        awaitKnown()
        if (!canDecide()) return
        val sequence = loadSequence.incrementAndGet()
        try {
            val response = remote.list()
            synchronized(applyLock) {
                if (sequence <= appliedLoad) return@synchronized
                appliedLoad = sequence
                val ids = response.items.map { it.id }.toSet()
                val merged =
                    response.items.map { asAnswered(withPendingPick(keptClosed[it.id] ?: it)) } +
                        keptClosed.values.filter { it.id !in ids }
                mutableState.update { it.copy(items = merged, loaded = true, loadError = null) }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: ApiError) {
            mutableState.update { it.copy(loadError = message(error, "The open items could not be loaded.")) }
        }
        watchers.keys.sorted().forEach { loadSession(it) }
    }

    /**
     * Keeps [sessionId]'s items in every state read while the caller lives: the first watcher reads them
     * now, again after a growing pause while the read fails, and every [refresh] reads them again.
     * Suspends until cancelled, so a screen runs it from its own effect.
     */
    suspend fun watch(sessionId: String): Nothing {
        val first = watchers.merge(sessionId, 1, Int::plus) == 1
        try {
            if (first) {
                var wait = SESSION_RETRY_FIRST_MS
                while (!loadSession(sessionId)) {
                    pause(wait)
                    wait = minOf(wait * 2, SESSION_RETRY_MAX_MS)
                }
            }
            awaitCancellation()
        } finally {
            watchers.compute(sessionId) { _, count -> count?.minus(1)?.takeIf { it > 0 } }
        }
    }

    /** Reads one session's items; false when the read failed and is worth trying again. */
    private suspend fun loadSession(sessionId: String): Boolean {
        awaitKnown()
        if (!canDecide()) return true
        val sequence = sessionSequences.merge(sessionId, 1, Int::plus)!!
        val response =
            try {
                remote.listOfSession(sessionId)
            } catch (error: CancellationException) {
                throw error
            } catch (_: ApiError) {
                return false
            }
        synchronized(applyLock) {
            if (sequence <= (appliedSessions[sessionId] ?: 0)) return true
            appliedSessions[sessionId] = sequence
            mutableState.update { it.copy(listed = it.listed + (sessionId to response.items.map(::asAnswered))) }
        }
        return true
    }

    // endregion

    // region Writing

    /**
     * Stores [text] as the pick of [item] at once on screen, then on the server; null or blank clears
     * it. A save the server or the network cannot take now is tried again until it lands.
     */
    fun pick(
        item: OpenItem,
        text: String?,
    ) {
        val save = beginPick(item, text)
        scope.launch { save() }
    }

    /**
     * Draws the pick at once, on the caller's thread so two picks keep their order, and answers the save to
     * run: true once the server has the pick, false when it refused it.
     */
    private fun beginPick(
        item: OpenItem,
        text: String?,
    ): suspend () -> Boolean {
        val stored = text?.trim()?.takeIf { it.isNotEmpty() }
        val sequence = pickSequences.merge(item.id, 1, Int::plus)!!
        val current = { pickSequences[item.id] == sequence }
        replace(item.id) { it.copy(pick = stored) }
        return {
            try {
                val saved =
                    saver.save(item.id, stored) {
                        if (current()) setError("Not saved yet: trying again.")
                    }
                // Later keystrokes already replaced the pick; the answer to an older write must not undo them.
                if (current()) {
                    replace(item.id) { saved }
                    setError(null)
                }
                true
            } catch (error: CancellationException) {
                throw error
            } catch (error: ApiError) {
                if (current()) {
                    setError(message(error, "That pick could not be saved."))
                    refresh()
                }
                false
            }
        }
    }

    /** A tap on an offered answer: it becomes the pick, or the pick goes when it already says it. */
    fun choose(
        item: OpenItem,
        option: String,
    ) = pick(item, if (item.isPicked(option)) null else option)

    /**
     * The message holding [item]'s answer [text] is on its way: the item reads as answered at once, and keeps
     * reading so while the server has not caught up.
     */
    fun markSent(
        item: OpenItem,
        text: String,
    ) {
        sent[item.id] = text
        replace(item.id) { asAnswered(it) }
    }

    private fun asAnswered(item: OpenItem): OpenItem {
        val answer = sent[item.id]
        return if (answer != null && item.isOpen) {
            item.copy(state = OpenItemState.Answered, answer = answer, pick = null)
        } else {
            item
        }
    }

    enum class Closing { Dismissed, Todo }

    /** Todo or Dismiss: the item closes on the server and stays in the list for its Undo. Answers whether it closed. */
    fun close(
        item: OpenItem,
        closing: Closing,
    ): Deferred<Boolean> =
        scope.async {
            write(item.id, "That could not be saved.") {
                val closed = if (closing == Closing.Todo) remote.todo(item.id) else remote.dismiss(item.id)
                keptClosed[item.id] = closed
                closed
            }
        }

    /** Undo of a Todo or Dismiss. */
    fun reopen(item: OpenItem) {
        scope.launch {
            write(item.id, "That could not be undone.") {
                remote.reopen(item.id).also { keptClosed.remove(item.id) }
            }
        }
    }

    /** Dismisses every open item of [items], one after the other. */
    fun dismissAll(items: List<OpenItem>): Deferred<Unit> =
        scope.async { items.filter { it.isOpen }.forEach { close(it, Closing.Dismissed).await() } }

    /** Drops the closed-here items from the list: call when the surface that showed their Undo leaves. */
    fun clearClosed() {
        keptClosed.clear()
        mutableState.update { state -> state.copy(items = state.items.filter { it.isOpen }) }
    }

    /**
     * Writes the line of every picked item in [items] into its owner's message: a line already there is
     * rewritten where it stands, a new one goes at the end. An item without a draft to write into is left out.
     */
    fun addToMessage(items: List<OpenItem>) {
        AddToMessage
            .picked(items)
            .groupBy { it.owner.draftKey }
            .forEach { (key, group) -> key?.let { drafts.rewrite(it) { text -> AddToMessage.apply(group, text) } } }
    }

    /**
     * Moves a free item to [target]; the item reads from its new owner after the next read. Answers
     * whether it moved, the reason is in [OpenItemsState.error] when it did not.
     */
    suspend fun transfer(
        item: OpenItem,
        target: TransferTarget,
    ): Boolean {
        mutableState.update { it.copy(busy = it.busy + item.id) }
        try {
            remote.transfer(item.id, target)
            setError(null)
            refresh()
            return true
        } catch (error: CancellationException) {
            throw error
        } catch (error: ApiError) {
            setError(message(error, "That could not be moved."))
            return false
        } finally {
            mutableState.update { it.copy(busy = it.busy - item.id) }
        }
    }

    /** Sends every pick that is waiting for the connection again now. */
    fun retryPicks() = saver.retryNow()

    // endregion

    private suspend fun write(
        id: String,
        fallback: String,
        call: suspend () -> OpenItem,
    ): Boolean {
        mutableState.update { it.copy(busy = it.busy + id) }
        try {
            val result = call()
            replace(id) { result }
            setError(null)
            return true
        } catch (error: CancellationException) {
            throw error
        } catch (error: ApiError) {
            setError(message(error, fallback))
            refresh()
            return false
        } finally {
            mutableState.update { it.copy(busy = it.busy - id) }
        }
    }

    /** The item as the reader last left it: a pick still on its way to the server stays shown. */
    private fun withPendingPick(item: OpenItem): OpenItem {
        val pending = saver.pending(item.id)
        return if (item.isOpen && pending != null) item.copy(pick = pending.text) else item
    }

    private fun replace(
        id: String,
        change: (OpenItem) -> OpenItem,
    ) {
        mutableState.update { state ->
            state.copy(
                items = state.items.map { if (it.id == id) change(it) else it },
                listed = state.listed.mapValues { (_, list) -> list.map { if (it.id == id) change(it) else it } },
            )
        }
    }

    private fun setError(text: String?) = mutableState.update { it.copy(error = text) }

    companion object {
        private const val SESSION_RETRY_FIRST_MS = 2_000L
        private const val SESSION_RETRY_MAX_MS = 30_000L

        /** The server's own words for a refusal, else [fallback]. */
        fun message(
            error: ApiError,
            fallback: String,
        ): String =
            when {
                error.statusCode == 409 -> "This item was answered, closed or changed meanwhile."
                error is ApiError.Decoding -> fallback
                else -> error.userMessage
            }
    }
}
