package com.frederikberg.pai.kit.openitems

import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
 * abandon the pick.
 */
class PickSaver(
    private val scope: CoroutineScope,
    private val send: suspend (itemId: String, pick: String?) -> OpenItem,
    /** Waits that many milliseconds; ends early when its job is cancelled. */
    private val pause: suspend (Long) -> Unit = { delay(it) },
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
        if (starts) scope.launch { run(itemId) }
        return waiter.await()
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
        entry.waiters.forEach { it.completeExceptionally(error) }
    }

    companion object {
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
