package com.frederikberg.pai.kit.notifications

import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.dropWhile

/**
 * Tells the server whether the app is in use, so nothing is pushed to any of the person's devices while
 * they are already looking at it. In use means on screen ([inFront]); while it is, the report repeats
 * every [beatMs], because the server forgets one after 75 seconds. Leaving the screen says so at once.
 */
class PresenceReporter(
    private val inFront: StateFlow<Boolean>,
    private val report: suspend (active: Boolean) -> Unit,
    private val beatMs: Long = BEAT_MS,
) {
    /** Reports until the caller's scope ends. Nothing is sent before the app first comes to the front. */
    suspend fun run() {
        inFront.dropWhile { !it }.collectLatest { active ->
            if (!active) {
                send(false)
                return@collectLatest
            }
            while (true) {
                send(true)
                delay(beatMs)
            }
        }
    }

    private suspend fun send(active: Boolean) {
        try {
            report(active)
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiError) {
            // The next beat repeats it; a missed "inactive" only means the server pushes nothing for 75 s.
        }
    }

    companion object {
        const val BEAT_MS = 30_000L
    }
}
