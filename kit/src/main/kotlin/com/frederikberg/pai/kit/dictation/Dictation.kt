package com.frederikberg.pai.kit.dictation

import com.frederikberg.pai.kit.drafts.DraftLines
import com.frederikberg.pai.kit.net.ApiError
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
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import java.util.UUID

/** Where dictation stands, as the composer and the notification show it. */
enum class DictationPhase {
    Idle,
    Connecting,
    Recording,
    Reconnecting,

    /** The microphone is off; the last words are on their way into the draft. */
    Finishing,
}

data class DictationState(
    /** The draft the running take writes into; null while idle. */
    val draftKey: String? = null,
    val phase: DictationPhase = DictationPhase.Idle,
    val muted: Boolean = false,
    /** The silence gate holds the microphone back: nobody is talking. */
    val withholding: Boolean = false,
    /** When the take started, on the dependencies' clock. */
    val startedAtMs: Long = 0,
) {
    val isActive: Boolean get() = phase != DictationPhase.Idle

    fun isTaking(key: String): Boolean = isActive && draftKey == key
}

/** Things to tell the person about a take. */
sealed interface DictationNote {
    /** The microphone could not be opened, or stopped delivering. */
    data object MicrophoneFailed : DictationNote

    /** The server's own words: a refused credential, a transcription problem. */
    data class Server(
        val text: String,
    ) : DictationNote

    /** Part of what was said could not be transcribed. */
    data object PartLost : DictationNote
}

/** The parts of the phone a take needs, behind an interface so the rules run without Android. */
interface DictationHost {
    /** Opens the microphone and calls [onChunk] with 16 kHz mono samples, in order, from any thread; false when it cannot. */
    fun startCapture(onChunk: (ShortArray) -> Unit): Boolean

    /** Closes the microphone; no chunk arrives after it returns. */
    fun stopCapture()

    /** Keeps the app recording with the screen off or the app in the background, for the take of [draftKey]. */
    fun enterForeground(draftKey: String)

    fun leaveForeground()

    /** A fresh recording for the take [takeId]. */
    fun newRecording(takeId: String): TakeRecording
}

/** The routes a take uses beside the socket. */
class DictationServer(
    val uplink: UplinkDependencies,
    /** The words of a stretch the socket never delivered: take id, a WAV of the stretch, the text before it. */
    val transcribe: suspend (String, ByteArray, String?) -> String,
)

/**
 * Dictation into a composer's draft, one take at a time for the whole app: the microphone is exclusive, and
 * a take outlives the screen that started it. Words are written into the draft as they are spoken, marked
 * [TakeText.STT_PREFIX]; the draft store carries them to the server and to every other device.
 *
 * A take never loses what was said to the connection. Everything captured is kept in the take's recording
 * until its words are in; a stretch the socket did not deliver, and the end of a take whose receipt never
 * came, are transcribed from it over REST and put among the take's words by where they end.
 *
 * Every rule runs on [scope], which must run one coroutine at a time; the public calls hop onto it.
 */
class Dictation(
    private val scope: CoroutineScope,
    private val server: DictationServer,
    private val drafts: DraftLines,
    private val host: DictationHost,
    private val notify: (DictationNote) -> Unit,
    /** Turns true when the phone's network comes back. */
    private val online: Flow<Boolean> = emptyFlow(),
    private val silenceGate: () -> SilenceGateSettings? = { SilenceGateSettings() },
) {
    private val uplink = VoiceUplink(scope, server.uplink)
    private val _state = MutableStateFlow(DictationState())
    val state: StateFlow<DictationState> = _state.asStateFlow()

    private var take: Take? = null

    private class Take(
        val id: String,
        val draftKey: String,
        val preText: String,
        val recording: TakeRecording,
    ) {
        var captured = 0
        var lastWritten: String? = null
        val chunks = Channel<ShortArray>(Channel.UNLIMITED)
        val backfilled = mutableListOf<Pair<Int, String>>()

        /** Stretches transcribed over REST, or given up on. */
        val settled = mutableListOf<SampleRange>()
        val jobs = mutableListOf<Job>()
        var stopping = false
        var lost = false

        /** The partial is no longer trusted: the end of the take is being transcribed again. */
        var dropPartial = false
    }

    init {
        uplink.onNotice = { notice ->
            val serious = notice.severity == "warning" || notice.severity == "error"
            if (serious && notice.code != VoiceDown.Notice.AUTH_EXPIRED) notify(DictationNote.Server(notice.text))
        }
        scope.launch {
            online.distinctUntilChanged().filter { it }.collect { uplink.retryNow() }
        }
    }

    /**
     * Starts a take into [draftKey], whose composer holds [preText]; nothing happens while a take runs. Called
     * while the app is on screen: the take keeps recording out of sight only if it started in sight.
     */
    fun start(
        draftKey: String,
        preText: String,
    ) {
        scope.launch { begin(draftKey, preText) }
    }

    private fun begin(
        draftKey: String,
        preText: String,
    ) {
        if (take != null || !uplink.canStart) return
        val id = UUID.randomUUID().toString()
        val current = Take(id, draftKey, preText, host.newRecording(id))
        take = current
        host.enterForeground(draftKey)
        _state.value = DictationState(draftKey, DictationPhase.Connecting, startedAtMs = server.uplink.now())
        uplink.start(draftKey, id, silenceGate())
        if (!host.startCapture { current.chunks.trySend(it) }) {
            current.stopping = true
            notify(DictationNote.MicrophoneFailed)
            scope.launch { finish(current, TakeEnd.Failed) }
            return
        }
        current.jobs += scope.launch { for (chunk in current.chunks) ingest(current, chunk) }
        current.jobs +=
            scope.launch {
                combine(uplink.state, uplink.withholding) { a, b -> a to b }.collect { (state, withholding) ->
                    publish(current, state, withholding)
                }
            }
        current.jobs += scope.launch { uplink.words.drop(1).collect { writeWords(current) } }
        current.jobs += scope.launch { fillGapsWhileRecording(current) }
    }

    /** Ends the take: the microphone keeps listening a moment for the last word, then the words finish into the draft. */
    fun stop() {
        scope.launch {
            val current = take ?: return@launch
            if (current.stopping) {
                uplink.stopWaiting()
                return@launch
            }
            current.stopping = true
            _state.value = _state.value.copy(phase = DictationPhase.Finishing)
            delay(TAIL_MS)
            finish(current, TakeEnd.Stopped)
        }
    }

    fun toggleMute() {
        scope.launch {
            if (take == null) return@launch
            uplink.toggleMute()
            _state.value = _state.value.copy(muted = uplink.isMuted)
        }
    }

    /** The microphone stopped delivering by itself; called from any thread. */
    fun captureFailed() {
        scope.launch {
            val current = take ?: return@launch
            if (current.stopping) return@launch
            current.stopping = true
            notify(DictationNote.MicrophoneFailed)
            finish(current, TakeEnd.Stopped)
        }
    }

    private fun ingest(
        current: Take,
        chunk: ShortArray,
    ) {
        current.recording.append(chunk)
        uplink.ingest(current.captured, chunk)
        current.captured += chunk.size
    }

    private fun publish(
        current: Take,
        state: UplinkState,
        withholding: Boolean,
    ) {
        if (take !== current) return
        val phase =
            when {
                current.stopping -> DictationPhase.Finishing
                state == UplinkState.Connecting -> DictationPhase.Connecting
                state == UplinkState.Reconnecting -> DictationPhase.Reconnecting
                state == UplinkState.Recording -> DictationPhase.Recording
                // The server ended the take by itself (a refused credential).
                state == UplinkState.Idle && uplink.end == TakeEnd.Failed -> {
                    current.stopping = true
                    uplink.lastNotice?.let { notify(DictationNote.Server(it.text)) }
                    scope.launch { finish(current, TakeEnd.Failed) }
                    DictationPhase.Finishing
                }
                else -> _state.value.phase
            }
        _state.value = _state.value.copy(phase = phase, withholding = withholding, muted = uplink.isMuted)
    }

    private suspend fun finish(
        current: Take,
        end: TakeEnd,
    ) {
        host.stopCapture()
        current.chunks.close()
        current.jobs.firstOrNull()?.join()
        uplink.stop(end)
        current.jobs.forEach { it.cancel() }
        fillFinalGaps(current)
        writeWords(current)
        if (current.lost) notify(DictationNote.PartLost)
        current.recording.delete()
        take = null
        host.leaveForeground()
        _state.value = DictationState()
    }

    /** While the take records, stretches the socket can no longer deliver are transcribed as soon as the connection is up. */
    private suspend fun fillGapsWhileRecording(current: Take) {
        while (true) {
            delay(GAP_POLL_MS)
            if (uplink.state.value != UplinkState.Recording) continue
            gaps(current, uplink.uplinkFrontier).forEach { transcribe(current, it) }
        }
    }

    /**
     * After the socket closed: every stretch it did not deliver, and, when the take's receipt did not say
     * every word is in, everything after the last committed word.
     */
    private suspend fun fillFinalGaps(current: Take) {
        val done = uplink.takeDone
        val complete =
            done != null && done.ended in COMPLETE_ENDINGS && uplink.highestAppliedSeq >= done.finalSeq
        val uncommittedTail =
            if (complete) {
                emptyList()
            } else {
                val lastCommitted = uplink.committedSegments.maxOfOrNull { it.first } ?: 0
                listOf(SampleRange(lastCommitted, current.captured))
            }
        if (!complete) current.dropPartial = true
        val covered = SampleRange.subtract(uplink.acknowledgedRanges, uncommittedTail) + current.settled
        val holes = SampleRange.gaps(current.captured, covered)
        holes.filter { it.length >= MIN_GAP_SAMPLES }.forEach { transcribe(current, it) }
    }

    private fun gaps(
        current: Take,
        upTo: Int,
    ): List<SampleRange> =
        SampleRange
            .gaps(upTo, uplink.acknowledgedRanges + current.settled)
            .filter { it.length >= MIN_GAP_SAMPLES }

    /** Transcribes [gap] from the recording in pieces the route accepts, and puts the words where the gap ends. */
    private suspend fun transcribe(
        current: Take,
        gap: SampleRange,
    ) {
        var start = gap.start
        while (start < gap.end) {
            val piece = SampleRange(start, minOf(gap.end, start + MAX_PIECE_SAMPLES))
            start = piece.end
            val samples = current.recording.read(piece)
            if (samples.isEmpty()) {
                current.settled += piece
                continue
            }
            val previous =
                TakeText
                    .compose(
                        allSegments(current).filter { it.first <= piece.start },
                        "",
                    ).takeLast(TakeText.PREVIOUS_TEXT_CHARS)
            val text = withRetries { server.transcribe(current.id, wavOf(samples), previous) }
            current.settled += piece
            when {
                text == null -> current.lost = true
                text.isNotBlank() -> current.backfilled += piece.end to text.trim()
            }
            writeWords(current)
        }
    }

    /** Null when the server refused for good or kept failing. */
    private suspend fun withRetries(call: suspend () -> String): String? {
        RETRY_DELAYS_MS.forEachIndexed { attempt, wait ->
            try {
                return call()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                val status = e.statusCode
                val transient = status == null || status >= 500 || status == 408 || status == 429
                if (!transient || attempt == RETRY_DELAYS_MS.lastIndex) return null
            } catch (e: Exception) {
                if (attempt == RETRY_DELAYS_MS.lastIndex) return null
            }
            delay(wait)
        }
        return null
    }

    private fun allSegments(current: Take): List<Pair<Int, String>> = uplink.committedSegments + current.backfilled

    private fun writeWords(current: Take) {
        val partial = if (current.dropPartial) "" else uplink.partialText
        val words = TakeText.compose(allSegments(current), partial)
        if (words.isEmpty()) return
        val written = TakeText.STT_PREFIX + words
        val previous = current.lastWritten
        if (written == previous) return
        drafts.rewrite(current.draftKey) { draft ->
            if (previous == null) {
                TakeText.firstWrite(current.preText, draft, written)
            } else {
                TakeText.heal(draft, previous, written) ?: draft
            }
        }
        current.lastWritten = written
    }

    companion object {
        /** The microphone listens this long after stop, so the last word is not cut. */
        const val TAIL_MS = 300L

        /** How often a recording take looks for stretches the socket will not deliver. */
        const val GAP_POLL_MS = 3_000L

        /** Shorter than this holds no word worth a request. */
        const val MIN_GAP_SAMPLES = VoiceFrames.UPLINK_HZ / 4

        /** The transcription route takes at most ten minutes a request; pieces stay well under it. */
        const val MAX_PIECE_SAMPLES = 300 * VoiceFrames.UPLINK_HZ

        /** Waits after each failed transient attempt; the last attempt has none. */
        val RETRY_DELAYS_MS = listOf(2_000L, 5_000L, 10_000L, 0L)

        /** `take_done.ended` values that say the socket delivered every word. */
        val COMPLETE_ENDINGS = setOf("committed", "recovered", "empty")
    }
}
