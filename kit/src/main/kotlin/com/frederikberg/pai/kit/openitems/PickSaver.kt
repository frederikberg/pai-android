package com.frederikberg.pai.kit.openitems

import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.kit.cache.DiskStore
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer

/**
 * Keeps a pick (a tapped option, or the words written under Other…) until the server has it.
 *
 * A save that fails because the server or the network is away is not given up: the latest text per
 * item is held and sent again after a growing pause, at once when [retryNow] is called (the stream
 * reconnected, the app came to the front) and at once when newer text arrives. A refusal the server
 * means (a closed item, a rejected value) ends the save with that error. Every card that shows an
 * item shares one saver, so all of them draw what is still on its way.
 *
 * The sends run in [scope], not in the caller's: a card that leaves the screen mid-save does not
 * abandon the pick. With a [disk], what is still on its way survives a process death and is taken up
 * again by [restore].
 */
class PickSaver(
    private val scope: CoroutineScope,
    private val send: suspend (itemId: String, pick: String?) -> OpenItem,
    /** Waits that many milliseconds; ends early when its job is cancelled. */
    private val pause: suspend (Long) -> Unit = { delay(it) },
    private val disk: DiskStore? = null,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /** What the saver still has to deliver for an item; [text] is null for a pick taken back. */
    data class Pending(
        val text: String?,
    )

    private class Entry(
        var pick: String?,
    ) {
        val waiters = mutableListOf<CompletableDeferred<OpenItem>>()
        var onWaiting: (() -> Unit)? = null
        var nap: Job? = null
    }

    private val lock = Any()
    private val entries = HashMap<String, Entry>()
    private val saves = Channel<Unit>(Channel.CONFLATED)

    init {
        if (disk != null) {
            scope.launch {
                for (ignored in saves) withContext(io) { saveWaiting(disk) }
            }
        }
    }

    /**
     * Stores [pick] on the item, however long that takes: answers the server's item once the newest
     * pick for it landed, or throws when the server refused it. Calls made while one is on its way
     * share its outcome, and only the newest text is sent last. [onWaiting] runs after each failed
     * attempt that will be tried again.
     */
    suspend fun save(
        itemId: String,
        pick: String?,
        onWaiting: (() -> Unit)? = null,
    ): OpenItem {
        val waiter = CompletableDeferred<OpenItem>()
        val starts: Boolean
        synchronized(lock) {
            val entry = entries[itemId]
            if (entry != null) {
                entry.pick = pick
                entry.waiters += waiter
                entry.onWaiting = onWaiting
                entry.nap?.cancel()
                starts = false
            } else {
                entries[itemId] =
                    Entry(pick).also {
                        it.waiters += waiter
                        it.onWaiting = onWaiting
                    }
                starts = true
            }
        }
        saves.trySend(Unit)
        if (starts) scope.launch { run(itemId) }
        return waiter.await()
    }

    /**
     * Takes up the picks an earlier process left undelivered and sends them. Answers, per item, what the
     * delivery will come to, so the caller can show the landed item or the refusal.
     */
    suspend fun restore(): Map<String, Deferred<OpenItem>> {
        val stored = disk?.let { withContext(io) { it.read(WAITING, WAITING_SERIALIZER) } }.orEmpty()
        val started = LinkedHashMap<String, Deferred<OpenItem>>()
        for ((itemId, pick) in stored) {
            val waiter = CompletableDeferred<OpenItem>()
            val fresh =
                synchronized(lock) {
                    // A pick taken since this process started is newer than the stored one.
                    if (itemId in entries) {
                        false
                    } else {
                        entries[itemId] = Entry(pick).also { it.waiters += waiter }
                        true
                    }
                }
            if (!fresh) continue
            started[itemId] = waiter
            scope.launch { run(itemId) }
        }
        return started
    }

    private fun saveWaiting(disk: DiskStore) {
        val waiting = synchronized(lock) { entries.mapValues { it.value.pick } }
        if (waiting.isEmpty()) disk.delete(WAITING) else disk.write(WAITING, WAITING_SERIALIZER, waiting)
    }

    /** The pick not yet stored for an item, if any. */
    fun pending(itemId: String): Pending? = synchronized(lock) { entries[itemId]?.let { Pending(it.pick) } }

    /** Ends every pause: the connection is back, or the app is in front again. */
    fun retryNow() {
        synchronized(lock) { entries.values.forEach { it.nap?.cancel() } }
    }

    private suspend fun run(itemId: String) {
        var failures = 0
        try {
            while (true) {
                val entry = synchronized(lock) { entries[itemId] } ?: return
                val sent = synchronized(lock) { entry.pick }
                try {
                    val item = send(itemId, sent)
                    val finished =
                        synchronized(lock) {
                            val current = entries[itemId] ?: return
                            if (current.pick == sent) entries.remove(itemId) else null
                        }
                    if (finished != null) {
                        saves.trySend(Unit)
                        finished.waiters.forEach { it.complete(item) }
                        return
                    }
                    failures = 0
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    val changed = synchronized(lock) { entries[itemId]?.pick != sent }
                    when {
                        changed -> failures = 0
                        !isTransient(error) -> return finish(itemId, error)
                        else -> {
                            failures += 1
                            val notify = synchronized(lock) { entry.onWaiting }
                            notify?.invoke()
                            val nap = scope.launch { pause(delayMs(failures)) }
                            synchronized(lock) { entry.nap = nap }
                            nap.join()
                            synchronized(lock) { entry.nap = null }
                        }
                    }
                }
            }
        } catch (error: CancellationException) {
            finish(itemId, error)
            throw error
        }
    }

    private fun finish(
        itemId: String,
        error: Throwable,
    ) {
        val entry = synchronized(lock) { entries.remove(itemId) } ?: return
        saves.trySend(Unit)
        entry.waiters.forEach { it.completeExceptionally(error) }
    }

    companion object {
        private const val WAITING = "waiting-picks"
        private val WAITING_SERIALIZER = MapSerializer(String.serializer(), String.serializer().nullable)

        /** Milliseconds to wait after the n-th failure in a row: 1, 2, 4 … up to 30 seconds. */
        fun delayMs(failures: Int): Long = minOf(30L, 1L shl (maxOf(failures, 1) - 1).coerceAtMost(5)) * 1000

        /**
         * Whether sending the same pick again can succeed: the server or the network was away, not the
         * server's verdict on the request.
         */
        fun isTransient(error: Throwable): Boolean =
            when (error) {
                is CancellationException -> false
                is ApiError.Transport -> true
                is ApiError.Detail -> error.statusCode.isRetryable()
                is ApiError.Http -> error.statusCode.isRetryable()
                is ApiError -> false
                else -> true
            }

        private fun Int.isRetryable(): Boolean = this >= 500 || this == 408 || this == 429
    }
}
