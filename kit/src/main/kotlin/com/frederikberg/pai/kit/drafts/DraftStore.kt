package com.frederikberg.pai.kit.drafts

import com.frederikberg.pai.contract.Draft
import com.frederikberg.pai.contract.DraftWriteResult
import com.frederikberg.pai.kit.api.DraftChoices
import com.frederikberg.pai.kit.api.listDrafts
import com.frederikberg.pai.kit.api.putDraft
import com.frederikberg.pai.kit.cache.DiskStore
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/** The draft key of the composer on the new-session screen; a session's own draft is keyed by its id. */
const val NEW_DRAFT_KEY = "new"

/** The session types whose models are named by wire id rather than alias, each with a default of its own. */
private val API_SESSION_KINDS = setOf("ultrafast", "mailverdict")

/** One composer's unsent state as this phone holds it. */
data class DraftEntry(
    val text: String = "",
    /** Launch choices; only the [NEW_DRAFT_KEY] draft carries them. */
    val sessionType: String? = null,
    val workingDir: String? = null,
    val model: String? = null,
    val thinking: String? = null,
    /**
     * The server `version` this entry was last reconciled with, or null when it never has been.
     * Ordered, never compared for equality: a row is adopted only when its version is strictly greater,
     * which is what stops an answer the server produced before this phone's own write but the network
     * delivered after it from replacing what is on screen.
     */
    val knownVersion: Long? = null,
    /** A local edit the server has not confirmed. While set, nothing from the server replaces [text]. */
    val dirty: Boolean = false,
    /** What the server row held before its current version, offered as "restore earlier version". */
    val previousText: String? = null,
    /** A text another device replaced, still here to bring back. */
    val overtaken: String? = null,
)

/** What the draft store needs from the server. */
interface DraftGateway {
    suspend fun list(): List<Draft>

    suspend fun put(
        key: String,
        entry: DraftEntry,
        deviceId: String,
    ): DraftWriteResult
}

class ApiDraftGateway(
    private val api: ApiClient,
) : DraftGateway {
    override suspend fun list(): List<Draft> = api.listDrafts()

    override suspend fun put(
        key: String,
        entry: DraftEntry,
        deviceId: String,
    ): DraftWriteResult =
        api.putDraft(
            key,
            entry.text,
            deviceId,
            DraftChoices(entry.sessionType, entry.workingDir, entry.model, entry.thinking),
        )
}

data class DraftTiming(
    /**
     * Idle time before a typed edit is written. Slow on purpose: drafts across devices are "pick up
     * where I left off", and every request saved on a poor link is one fewer answer that can arrive
     * out of order. Leaving a composer or the app writes at once.
     */
    val debounceMs: Long = 2_000,
    val retryBaseMs: Long = 2_000,
    val retryMaxMs: Long = 30_000,
)

/**
 * Every composer's unsent text and launch choices, held here and written to the server.
 *
 * The rules that keep typing safe:
 * - A key with a write pending (debounce armed, retry armed, a request in the air) or with an edit the
 *   server has not confirmed is never replaced by what a sync reads; only the server-owned
 *   `previousText` is taken.
 * - Server rows are adopted by version order, strictly greater, never by a field merely differing.
 * - At most one write per key is in flight; an edit arriving meanwhile writes once more when it
 *   settles, carrying whatever the text is by then.
 * - [revision] moves only when the text or the choices change from outside the keyboard (a sync, a
 *   pulled-back send, a restore), never on typing: a field that re-read itself per keystroke would lose
 *   characters to the round trip.
 */
class DraftStore(
    private val scope: CoroutineScope,
    private val gateway: DraftGateway,
    private val deviceId: String,
    /** Where edits the server has not confirmed survive a process death; null keeps them in memory only. */
    private val disk: DiskStore? = null,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val timing: DraftTiming = DraftTiming(),
) {
    private val lock = Any()
    private val _drafts = MutableStateFlow<Map<String, DraftEntry>>(emptyMap())
    val drafts: StateFlow<Map<String, DraftEntry>> = _drafts.asStateFlow()

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private val _flushFailing = MutableStateFlow<Set<String>>(emptySet())

    /** Keys whose writes the server refuses (a text over its ceiling): retrying cannot help until the text changes. */
    val flushFailing: StateFlow<Set<String>> = _flushFailing.asStateFlow()

    private val debounce = HashMap<String, Job>()
    private val retry = HashMap<String, Job>()
    private val retryAttempts = HashMap<String, Int>()
    private val inFlight = HashSet<String>()
    private val wantsFlush = HashSet<String>()

    /** Bumped on every local change to a key, so a write can tell whether the text it carried is still the text on screen. */
    private val localRevision = HashMap<String, Int>()

    private val saves = Channel<Unit>(Channel.CONFLATED)

    /** Whether a draft listing has been adopted since this store was made; until then nothing is written. */
    private var listed = false

    /** Keys whose writes wait for the first listing. */
    private val awaitingListing = HashSet<String>()

    private class UnlistedRewrite(
        val change: (String) -> String,
        val result: String,
    )

    private val unlistedRewrites = HashMap<String, UnlistedRewrite>()

    private var pendingAsk: String? = null

    init {
        if (disk != null) {
            scope.launch {
                for (ignored in saves) withContext(io) { saveUnconfirmed(disk) }
            }
        }
    }

    fun get(key: String): DraftEntry = _drafts.value[key] ?: DraftEntry()

    /**
     * Takes back the edits an earlier process left unconfirmed and writes them, so what was typed
     * before the app was killed is on screen and on its way to the server.
     */
    suspend fun restore() {
        val stored =
            disk
                ?.let { withContext(io) { it.read(UNCONFIRMED, UNCONFIRMED_SERIALIZER) } }
                .orEmpty()
        if (stored.isEmpty()) return
        _drafts.update { current ->
            current + stored.filterKeys { it !in current }.mapValues { (_, saved) -> saved.toEntry() }
        }
        bumpRevision()
        stored.keys.forEach(::flush)
    }

    /** Lines added from outside the composer go below what is typed, each on its own line. */
    fun appendLines(
        key: String,
        lines: List<String>,
    ) {
        if (lines.isEmpty()) return
        val added = lines.joinToString("\n")
        rewriteText(key) { current -> if (current.isBlank()) added else current.trimEnd() + "\n" + added }
    }

    /**
     * Changes the text from outside the composer: [change] of what it holds now, shown in the field.
     * Before the first listing has answered, the text may be a blank copy of another device's draft,
     * so the change is also kept and applied again on top of the server's text when the listing
     * brings one, as long as nothing was typed meanwhile.
     */
    fun rewriteText(
        key: String,
        change: (String) -> String,
    ) {
        val rewritten = change(get(key).text)
        replaceText(key, rewritten)
        synchronized(lock) { if (!listed) unlistedRewrites[key] = UnlistedRewrite(change, rewritten) }
    }

    /** Typing. Leaves [revision] alone. */
    fun setText(
        key: String,
        text: String,
    ) {
        if (get(key).text == text) return
        edit(key) { it.copy(text = text) }
    }

    /** A text change the field must show (a send cleared it, a withdrawn message came back). */
    fun replaceText(
        key: String,
        text: String,
    ) {
        setText(key, text)
        bumpRevision()
    }

    /** Puts [text] in front of what is typed, separated by a blank line, as a pulled-back message returns. */
    fun prependText(
        key: String,
        text: String,
    ) {
        if (text.isEmpty()) return
        val current = get(key).text
        replaceText(key, if (current.isEmpty()) text else "$text\n\n$current")
    }

    /** Brings the text another device replaced back, and keeps the one it takes the place of. */
    fun restoreOvertaken(key: String) {
        val entry = get(key)
        val earlier = entry.overtaken ?: return
        replaceText(key, earlier)
        _drafts.update { map -> map + (key to get(key).copy(overtaken = entry.text.ifBlank { null })) }
    }

    fun forgetOvertaken(key: String) =
        _drafts.update { map -> map[key]?.let { map + (key to it.copy(overtaken = null)) } ?: map }

    /** A launch choice that makes a working directory moot: the directory only belongs to the custom type. */
    fun selectSessionType(id: String?) {
        edit(NEW_DRAFT_KEY) { it.ofType(id) }
        bumpRevision()
    }

    /**
     * The kind a tile, shortcut or link names. Before the first listing it is only shown: written now it would
     * stand ahead of the text another device left, so it is chosen again on top of that text once listed.
     */
    fun askSessionType(id: String) {
        val held = synchronized(lock) { if (listed) false else true.also { pendingAsk = id } }
        if (held) applyDefault { it.ofType(id) } else selectSessionType(id)
    }

    /**
     * A default of the new-session screen: shown and sent with the message, but never written by itself, and
     * no edit that would keep another device's draft from arriving.
     */
    fun applyDefault(change: (DraftEntry) -> DraftEntry) {
        _drafts.update { map -> map + (NEW_DRAFT_KEY to change(map[NEW_DRAFT_KEY] ?: DraftEntry())) }
        bumpRevision()
    }

    /** Back to the default kind, model and effort with no folder, for a new session nothing was put into. */
    fun resetChoices() = applyDefault { it.copy(sessionType = null, workingDir = null, model = null, thinking = null) }

    private fun DraftEntry.ofType(id: String?): DraftEntry {
        // Models of an API session kind are named by wire id and each kind has its own default, so a
        // choice never crosses from one of them to another type.
        val crossesApiKind = id != sessionType && (id in API_SESSION_KINDS || sessionType in API_SESSION_KINDS)
        return copy(
            sessionType = id,
            workingDir = null,
            model = if (crossesApiKind) null else model,
            thinking = if (crossesApiKind) null else thinking,
        )
    }

    /** A chosen directory is what makes a session custom, so the two move together. */
    fun selectWorkingDir(path: String?) {
        edit(NEW_DRAFT_KEY) { it.copy(workingDir = path, sessionType = if (path != null) "custom" else null) }
        bumpRevision()
    }

    /** The effort levels a model accepts belong to that model, so a level chosen for the previous one is cleared. */
    fun selectModel(id: String?) {
        edit(NEW_DRAFT_KEY) { it.copy(model = id, thinking = null) }
        bumpRevision()
    }

    fun selectThinking(level: String?) {
        edit(NEW_DRAFT_KEY) { it.copy(thinking = level) }
        bumpRevision()
    }

    /** Writes a key now, so leaving a composer cannot strand an edit mid-debounce. */
    fun flush(key: String) {
        scope.launch { write(key) }
    }

    /** Writes every key with an unconfirmed edit: the app is going to the background. */
    fun flushAll() {
        _drafts.value
            .filterValues { it.dirty }
            .keys
            .forEach(::flush)
    }

    /** Notes the version the server row now stands at without touching the text. Monotonic. */
    fun recordServerVersion(
        key: String,
        version: Long?,
    ) {
        if (version == null) return
        _drafts.update { map ->
            val current = map[key] ?: return@update map
            if ((current.knownVersion ?: -1) >= version) map else map + (key to current.copy(knownVersion = version))
        }
    }

    /** Takes what the server lists: the adoption rule above, applied to every row. */
    fun adopt(rows: List<Draft>) {
        reapplyUnlistedRewrites(rows)
        var changedFromOutside = false
        _drafts.update { current ->
            changedFromOutside = false
            val next = current.toMutableMap()
            for (row in rows) {
                val local = next[row.key]
                if (row.version <= (local?.knownVersion ?: -1)) continue
                if (local != null && (local.dirty || busy(row.key))) {
                    if (local.previousText !=
                        row.previousText
                    ) {
                        next[row.key] = local.copy(previousText = row.previousText)
                    }
                    continue
                }
                // A new-session draft with nothing in it is no session being started: its choices say nothing here.
                val chosen =
                    if (row.key == NEW_DRAFT_KEY && row.text.isBlank() && row.attachments.isEmpty()) {
                        local ?: DraftEntry()
                    } else {
                        DraftEntry(
                            sessionType = row.sessionType,
                            workingDir = row.workingDir,
                            model = row.model,
                            thinking = row.thinking,
                        )
                    }
                val adopted =
                    DraftEntry(
                        text = row.text,
                        sessionType = chosen.sessionType,
                        workingDir = chosen.workingDir,
                        model = chosen.model,
                        thinking = chosen.thinking,
                        knownVersion = row.version,
                        dirty = false,
                        previousText = row.previousText,
                        overtaken = overtakenBy(row.text, local?.text) ?: local?.overtaken,
                    )
                if (local == null) {
                    changedFromOutside = adopted.text.isNotEmpty() || adopted.hasChoices()
                } else if (local.copy(knownVersion = null, previousText = null, overtaken = null, dirty = false) !=
                    adopted.copy(knownVersion = null, previousText = null, overtaken = null)
                ) {
                    changedFromOutside = true
                }
                next[row.key] = adopted
            }
            next
        }
        if (changedFromOutside) bumpRevision()
        val waiting =
            synchronized(lock) {
                listed = true
                unlistedRewrites.clear()
                awaitingListing.toList().also { awaitingListing.clear() }
            }
        waiting.forEach(::flush)
        synchronized(lock) { pendingAsk.also { pendingAsk = null } }?.let(::selectSessionType)
    }

    /**
     * A rewrite made before the first listing sat on a text that may have been a blank copy of a row the
     * server holds: where that row has text and the field still shows the rewrite untouched, the change
     * is made again on top of the row's text.
     */
    private fun reapplyUnlistedRewrites(rows: List<Draft>) {
        val pending = synchronized(lock) { if (listed) emptyMap() else unlistedRewrites.toMap() }
        for ((key, rewrite) in pending) {
            val row = rows.firstOrNull { it.key == key } ?: continue
            val local = get(key)
            if (local.text != rewrite.result || row.text.isBlank() || row.text == local.text) continue
            if (row.version <= (local.knownVersion ?: -1)) continue
            replaceText(key, rewrite.change(row.text))
        }
    }

    /** [lost] when it says something [now] does not; an emptied draft was sent, so there is nothing to bring back. */
    private fun overtakenBy(
        now: String,
        lost: String?,
    ): String? = lost?.takeIf { it.isNotBlank() && now.isNotBlank() && !now.contains(it.trim()) }

    private fun DraftEntry.hasChoices() = sessionType != null || workingDir != null || model != null || thinking != null

    private fun bumpRevision() = _revision.update { it + 1 }

    private fun saveUnconfirmed(disk: DiskStore) {
        val unconfirmed = _drafts.value.filterValues { it.dirty }.mapValues { (_, entry) -> SavedDraft.of(entry) }
        if (unconfirmed.isEmpty()) {
            disk.delete(
                UNCONFIRMED,
            )
        } else {
            disk.write(UNCONFIRMED, UNCONFIRMED_SERIALIZER, unconfirmed)
        }
    }

    /** An edit the server has not confirmed, as it is kept on the phone. */
    @Serializable
    private class SavedDraft(
        val text: String,
        val sessionType: String? = null,
        val workingDir: String? = null,
        val model: String? = null,
        val thinking: String? = null,
        val knownVersion: Long? = null,
    ) {
        fun toEntry() = DraftEntry(text, sessionType, workingDir, model, thinking, knownVersion, dirty = true)

        companion object {
            fun of(entry: DraftEntry) =
                SavedDraft(
                    entry.text,
                    entry.sessionType,
                    entry.workingDir,
                    entry.model,
                    entry.thinking,
                    entry.knownVersion,
                )
        }
    }

    companion object {
        private const val UNCONFIRMED = "unconfirmed-drafts"
        private val UNCONFIRMED_SERIALIZER = MapSerializer(String.serializer(), SavedDraft.serializer())

        /** How many drafts with text [disk] holds that the server never confirmed, read without starting a store. */
        fun unconfirmedCount(disk: DiskStore): Int =
            disk
                .read(UNCONFIRMED, UNCONFIRMED_SERIALIZER)
                .orEmpty()
                .values
                .count { it.text.isNotBlank() }
    }

    private fun edit(
        key: String,
        change: (DraftEntry) -> DraftEntry,
    ) {
        _drafts.update { map -> map + (key to change(map[key] ?: DraftEntry()).copy(dirty = true)) }
        saves.trySend(Unit)
        synchronized(lock) {
            localRevision[key] = (localRevision[key] ?: 0) + 1
            // A retry armed for the previous text is superseded by this edit's own debounce; leaving it
            // would put an older text on the wire behind the newer one.
            retry.remove(key)?.cancel()
            retryAttempts.remove(key)
            _flushFailing.update { it - key }
            debounce.remove(key)?.cancel()
            debounce[key] =
                scope.launch {
                    delay(timing.debounceMs)
                    val me = currentCoroutineContext()[Job]
                    synchronized(lock) { if (debounce[key] === me) debounce.remove(key) }
                    write(key)
                }
        }
    }

    /** A write is under way for [key] in any sense: debounce armed, retry armed, or a request in the air. */
    private fun busy(key: String): Boolean = synchronized(lock) { key in debounce || key in retry || key in inFlight }

    private class Claim(
        val entry: DraftEntry,
        val revision: Int,
    )

    private suspend fun write(key: String) {
        val claim: Claim? =
            synchronized(lock) {
                debounce.remove(key)?.cancel()
                retry.remove(key)?.cancel()
                if (!listed) {
                    // Another device's text may be on the server: writing a blank or older copy would replace it.
                    awaitingListing += key
                    null
                } else if (key in inFlight) {
                    wantsFlush += key
                    null
                } else {
                    _drafts.value[key]?.let { entry ->
                        inFlight += key
                        Claim(entry, localRevision[key] ?: 0)
                    }
                }
            }
        if (claim == null) return
        try {
            val result = gateway.put(key, claim.entry, deviceId)
            val newerEditExists = synchronized(lock) { (localRevision[key] ?: 0) != claim.revision }
            _drafts.update { map ->
                val current = map[key] ?: return@update map
                map +
                    (
                        key to
                            current.copy(
                                knownVersion = maxOf(result.version, current.knownVersion ?: -1),
                                // What this write replaced. Only the writer ever learns it: its own next
                                // poll is a no-op, so no row read can tell it what it overwrote.
                                previousText = result.previousText,
                                // A version in between is another device's write, which this one has replaced.
                                overtaken =
                                    result.previousText
                                        ?.takeIf { result.version > (claim.entry.knownVersion ?: 0) + 1 }
                                        ?.let { overtakenBy(current.text, it) } ?: current.overtaken,
                                dirty = newerEditExists,
                            )
                    )
            }
            synchronized(lock) { retryAttempts.remove(key) }
            _flushFailing.update { it - key }
            saves.trySend(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            if (refusedForGood(e)) {
                synchronized(lock) { wantsFlush.remove(key) }
                _flushFailing.update { it + key }
            } else {
                armRetry(key)
            }
        } finally {
            val again =
                synchronized(lock) {
                    inFlight -= key
                    wantsFlush.remove(key)
                }
            if (again) write(key)
        }
    }

    /** A refusal the server repeats (a text over its ceiling): retrying forever would hide that nothing is saved. */
    private fun refusedForGood(error: ApiError): Boolean =
        error.statusCode?.let { it in 400..499 } == true && !error.isTransient

    private fun armRetry(key: String) {
        synchronized(lock) {
            val attempt = (retryAttempts[key] ?: 0) + 1
            retryAttempts[key] = attempt
            val wait = minOf(timing.retryBaseMs * (1L shl (attempt - 1).coerceAtMost(20)), timing.retryMaxMs)
            retry[key] =
                scope.launch {
                    delay(wait)
                    val me = currentCoroutineContext()[Job]
                    synchronized(lock) { if (retry[key] === me) retry.remove(key) }
                    write(key)
                }
        }
    }
}
