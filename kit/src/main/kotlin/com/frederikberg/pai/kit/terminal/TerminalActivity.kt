package com.frederikberg.pai.kit.terminal

/** What the status line says about the stream: a quiet stretch is normal, a long one is worth a word. */
sealed interface TerminalActivityState {
    data object Disconnected : TerminalActivityState

    data object Receiving : TerminalActivityState

    data class Idle(
        val quietMs: Long,
    ) : TerminalActivityState

    data class Stalled(
        val quietMs: Long,
    ) : TerminalActivityState
}

/**
 * When the stream last connected and last carried anything. "Connected" alone misleads: the failure
 * is a green dot over a screen nothing has reached for minutes, and only the time since the last byte
 * tells quiet from dead. [now] is always passed in, so the thresholds are provable without a clock.
 */
data class TerminalActivity(
    private val connectedAtMs: Long? = null,
    private val lastEventAtMs: Long? = null,
) {
    fun connected(nowMs: Long) = TerminalActivity(connectedAtMs = nowMs, lastEventAtMs = null)

    fun disconnected() = TerminalActivity()

    fun event(nowMs: Long) = copy(lastEventAtMs = nowMs)

    fun state(
        nowMs: Long,
        idleAfterMs: Long = IDLE_AFTER_MS,
        stalledAfterMs: Long = STALLED_AFTER_MS,
    ): TerminalActivityState {
        val since = connectedAtMs?.let { lastEventAtMs ?: it } ?: return TerminalActivityState.Disconnected
        val quiet = nowMs - since
        return when {
            quiet > stalledAfterMs -> TerminalActivityState.Stalled(quiet)
            quiet > idleAfterMs -> TerminalActivityState.Idle(quiet)
            else -> TerminalActivityState.Receiving
        }
    }

    companion object {
        /** The server pings every 15 s, so a healthy stream is normally silent between pings: below this nothing is said. */
        const val IDLE_AFTER_MS = 12_000L

        /** A full ping interval plus slack, under the stream's own 45 s watchdog, so the warning comes before the reconnect. */
        const val STALLED_AFTER_MS = 30_000L
    }
}
