package com.frederikberg.pai.kit.playback

import com.frederikberg.pai.contract.PlaybackUsage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * What the player is doing with the reply it holds. [Loading] is a segment on its way (the first one may
 * be synthesised on that request); [Error] carries the sentence to show in [PlaybackCurrent.notice].
 */
enum class PlaybackStatus { Loading, Playing, Paused, Error }

data class PlaybackCurrent(
    val sessionId: String,
    val messageId: Long,
    /** The reply's first words, for the bar and the lock screen. */
    val title: String,
    val status: PlaybackStatus = PlaybackStatus.Loading,
    /** Whole-reply position and length in ms; the length is an estimate until every segment is measured. */
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    /** A refusal's message or a failure, shown in the bar while [status] is [PlaybackStatus.Error]. */
    val notice: String? = null,
    val usage: PlaybackUsage? = null,
) {
    /** The button reads Pause while the voice is going or about to. */
    val isPlayingOrStarting: Boolean
        get() = status == PlaybackStatus.Playing || (status == PlaybackStatus.Loading && positionMs == 0)
}

/** A session's playback switch. Autoplay lives here, never per person: it is what spends characters unattended. */
data class SessionPlayback(
    val autoplay: Boolean = false,
)

data class QueuedReply(
    val sessionId: String,
    val messageId: Long,
    val title: String,
)

/** What outlives a launch: the sessions with playback on and the replies heard to the end. */
interface PlaybackMemory {
    var modes: Map<String, SessionPlayback>
    var heard: List<Long>
}

class InMemoryPlaybackMemory(
    override var modes: Map<String, SessionPlayback> = emptyMap(),
    override var heard: List<Long> = emptyList(),
) : PlaybackMemory

data class PlaybackState(
    /** Sessions with playback on. */
    val modes: Map<String, SessionPlayback> = emptyMap(),
    /** The person's speed, from their settings. */
    val speed: Double = 1.0,
    /** Ids of replies heard to the end, newest last, bounded. */
    val heard: List<Long> = emptyList(),
    val current: PlaybackCurrent? = null,
    /** Replies waiting behind the current one, in arrival order. */
    val queue: List<QueuedReply> = emptyList(),
    /** The full player. Not kept across launches. */
    val sheetOpen: Boolean = false,
) {
    fun isOn(sessionId: String): Boolean = sessionId in modes
}

/** Everything the player UI shows, and the switches that outlive a launch. The engine changes it; screens only read it. */
class PlaybackStore(
    private val memory: PlaybackMemory = InMemoryPlaybackMemory(),
) {
    private val _state = MutableStateFlow(PlaybackState(modes = memory.modes, heard = memory.heard))
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    fun enable(sessionId: String) {
        if (sessionId in _state.value.modes) return
        _state.update { it.copy(modes = it.modes + (sessionId to SessionPlayback())) }
        memory.modes = _state.value.modes
    }

    fun disable(sessionId: String) {
        _state.update {
            it.copy(
                modes = it.modes - sessionId,
                queue =
                    it.queue.filterNot { q ->
                        q.sessionId == sessionId
                    },
            )
        }
        memory.modes = _state.value.modes
    }

    fun setAutoplay(
        sessionId: String,
        autoplay: Boolean,
    ) {
        if (sessionId !in _state.value.modes) return
        _state.update { it.copy(modes = it.modes + (sessionId to SessionPlayback(autoplay))) }
        memory.modes = _state.value.modes
    }

    fun setSpeed(speed: Double) = _state.update { it.copy(speed = speed) }

    fun markHeard(messageId: Long) {
        _state.update { it.copy(heard = (it.heard.filter { id -> id != messageId } + messageId).takeLast(MAX_HEARD)) }
        memory.heard = _state.value.heard
    }

    fun setCurrent(current: PlaybackCurrent?) = _state.update { it.copy(current = current) }

    fun patchCurrent(change: (PlaybackCurrent) -> PlaybackCurrent) =
        _state.update { state -> state.current?.let { state.copy(current = change(it)) } ?: state }

    fun setQueue(queue: List<QueuedReply>) = _state.update { it.copy(queue = queue) }

    fun setSheetOpen(open: Boolean) = _state.update { it.copy(sheetOpen = open) }

    companion object {
        const val MAX_HEARD = 500
    }
}
