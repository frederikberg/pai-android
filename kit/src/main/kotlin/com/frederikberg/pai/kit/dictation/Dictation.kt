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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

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
    /** What the running take is for: the draft it writes into, or the name another field gave; null while idle. */
    val draftKey: String? = null,
    val phase: DictationPhase = DictationPhase.Idle,
    val muted: Boolean = false,
    /** The silence gate holds the microphone back: nobody is talking. */
    val withholding: Boolean = false,
    /** When the take started, on the dependencies' clock. */
    val startedAtMs: Long = 0,
    val takeId: String? = null,
    /** Everything heard so far in this take, without the prefix a draft carries. */
    val words: String = "",
    val mode: TakeMode = TakeMode.Live,
) {
    val isActive: Boolean get() = phase != DictationPhase.Idle

    fun isTaking(key: String): Boolean = isActive && draftKey == key
}

/** When a take's words are made out. */
enum class TakeMode {
    /** While the person speaks. */
    Live,

    /** After they stopped, from the recording. */
    Batch,
}

/** A take that is over, for whoever shows it; the newest stays until [Dictation.acknowledge]. */
data class EndedTake(
    val id: String,
    val target: String,
    val words: String,
    /** False when the person cancelled it. */
    val kept: Boolean,
    /** Why it ended by itself, or why words are missing; null when all is well. */
    val problem: DictationNote? = null,
)

/** Things to tell the person about a take. */
sealed interface DictationNote {
    /** The microphone could not be opened, or stopped delivering. */
    data object MicrophoneFailed : DictationNote

    /** The server's own words: a refused credential, a transcription problem. */
    data class Server(
        val text: String,
    ) : DictationNote

    /** Part of what was said could not be transcribed; the recording is kept. */
    data object PartLost : DictationNote

    /** The server could not be reached for the words; the recording is kept. */
    data object NoConnection : DictationNote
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
}

/** The routes a take uses beside the socket. */
class DictationServer(
    val uplink: UplinkDependencies,
    /** The words of a stretch the socket never delivered: take id, a WAV of the stretch, the text before it. */
    val transcribe: suspend (String, ByteArray, String?) -> String,
)

/**
 * Dictation, one take at a time for the whole app: the microphone is exclusive, and a take outlives the screen that
 * started it. A take for a composer writes its words into the draft as they are spoken, marked [TakeText.STT_PREFIX];
 * the draft store carries them to the server and to every other device. A take for any other field only publishes them
 * in [state] and [ended], and the field takes them from there.
 *
 * A take never loses what was said. Everything captured is in the take's recording, which stays in [recordings]; a stretch the socket did not deliver, and the end of a take whose receipt never
 * came, are transcribed from it over REST and put among the take's words by where they end.
 *
 * Every rule runs on [scope], which must run one coroutine at a time; the public calls hop onto it.
 */
class Dictation(
    private val scope: CoroutineScope,
    private val server: DictationServer,
    private val drafts: DraftLines,
    private val host: DictationHost,
    val recordings: RecordingLibrary,
    private val notify: (DictationNote) -> Unit,
    /** Turns true when the phone's network comes back. */
    private val online: Flow<Boolean> = emptyFlow(),
    private val silenceGate: () -> SilenceGateSettings? = { SilenceGateSettings() },
    private val wallClock: () -> Long = System::currentTimeMillis,
) {
    private val uplink = VoiceUplink(scope, server.uplink)
    private val _state = MutableStateFlow(DictationState())
    val state: StateFlow<DictationState> = _state.asStateFlow()

    private val _levels = MutableStateFlow(SILENT)

    /** How loud the last [LEVELS] tenths of a second were, 0 to 1, oldest first; it stands still while nobody speaks. */
    val levels: StateFlow<List<Float>> = _levels.asStateFlow()

    private val _ended = MutableStateFlow<EndedTake?>(null)
    val ended: StateFlow<EndedTake?> = _ended.asStateFlow()

    /** The target whose recording bar is on screen: it says a problem itself, any other take's goes to [notify]. */
    @Volatile var watching: String? = null

    private var take: Take? = null

    /** A take asked for while another ran: it starts once that one is over. */
    private var next: Asked? = null

    private class Asked(
        val id: String,
        val target: String,
        val preText: String,
        val mode: TakeMode,
        val writesDraft: Boolean,
    )

    private class Take(
        val asked: Asked,
        val recording: TakeRecording,
    ) {
        val id get() = asked.id
        val draftKey get() = asked.target
        val preText get() = asked.preText
        val batch get() = asked.mode == TakeMode.Batch
        var cancelled = false
        var problem: DictationNote? = null

        /** The end of the take being transcribed; cancelled when the person does not want to wait. */
        var filling: Job? = null
        var captured = 0
        var lastWritten: String? = null
        val chunks = Channel<ShortArray>(Channel.UNLIMITED)
        val backfilled = mutableListOf<Pair<Int, String>>()

        /** Stretches transcribed over REST, or given up on. */
        val settled = mutableListOf<SampleRange>()
        val jobs = mutableListOf<Job>()
        var stopping = false
        var lost = false
        var unreachable = false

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
     * Starts a take for [target] and answers its id. With [writesDraft] the target is a draft key whose composer holds
     * [preText], and the words go into that draft. A take that is running ends first and keeps its words. Called while
     * the app is on screen: the take keeps recording out of sight only if it started in sight.
     */
    fun start(
        target: String,
        preText: String = "",
        mode: TakeMode = TakeMode.Live,
        writesDraft: Boolean = true,
    ): String {
        val asked = Asked(UUID.randomUUID().toString(), target, preText, mode, writesDraft)
        scope.launch {
            if (take == null) {
                begin(asked)
            } else {
                next = asked
                if (take?.stopping == true) skipFinishing() else end(cancelled = false)
            }
        }
        return asked.id
    }

    private fun begin(asked: Asked) {
        if (!uplink.canStart) return
        val current = Take(asked, recordings.begin(asked.id, asked.target, wallClock()))
        take = current
        _levels.value = SILENT
        host.enterForeground(asked.target)
        _state.value =
            DictationState(
                asked.target,
                if (current.batch) DictationPhase.Recording else DictationPhase.Connecting,
                startedAtMs = server.uplink.now(),
                takeId = asked.id,
                mode = asked.mode,
            )
        if (!current.batch) uplink.start(asked.target, asked.id, silenceGate())
        if (!host.startCapture { current.chunks.trySend(it) }) {
            current.stopping = true
            current.problem = DictationNote.MicrophoneFailed
            scope.launch { finish(current, TakeEnd.Failed) }
            return
        }
        current.jobs += scope.launch { for (chunk in current.chunks) ingest(current, chunk) }
        if (current.batch) return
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
        scope.launch { if (take?.stopping == true) skipFinishing() else end(cancelled = false) }
    }

    /**
     * Throws the take's words away: they leave the draft, the recording stays among the past ones. [restore] brings
     * them back.
     */
    fun cancel() {
        scope.launch {
            val current = take ?: return@launch
            if (current.stopping) {
                current.cancelled = true
                skipFinishing()
            } else {
                end(cancelled = true)
            }
        }
    }

    /** Takes back the cancelling of [ended]: its words, made out now if nobody had yet, are in the draft again and answered. */
    suspend fun restore(ended: EndedTake): String {
        val words =
            ended.words.ifEmpty { (recordings.transcribe(ended.id) as? TranscribeResult.Words)?.text.orEmpty() }
        if (words.isNotEmpty()) insert(ended.target, words)
        return words
    }

    /** Puts [words] of a recording behind what the draft [draftKey] holds, marked as spoken. */
    fun insert(
        draftKey: String,
        words: String,
    ) = drafts.rewrite(draftKey) { TakeText.firstWrite(it, it, TakeText.STT_PREFIX + words) }

    /** Whoever showed the end of the take [id] is done with it. */
    fun acknowledge(id: String) = _ended.update { if (it?.id == id) null else it }

    private suspend fun end(cancelled: Boolean) {
        val current = take ?: return
        current.stopping = true
        current.cancelled = cancelled
        _state.value = _state.value.copy(phase = DictationPhase.Finishing)
        if (!cancelled) delay(TAIL_MS)
        finish(current, if (cancelled) TakeEnd.Failed else TakeEnd.Stopped)
    }

    /** The person does not wait for the last words: they stay in the recording. */
    private fun skipFinishing() {
        val current = take ?: return
        uplink.stopWaiting()
        current.filling?.cancel()
        if (current.filling?.isCancelled == true) current.lost = true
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
            current.problem = DictationNote.MicrophoneFailed
            finish(current, TakeEnd.Stopped)
        }
    }

    private fun ingest(
        current: Take,
        chunk: ShortArray,
    ) {
        current.recording.append(chunk)
        _levels.update { it.drop(1) + if (_state.value.muted) 0f else levelOf(chunk) }
        if (!current.batch) uplink.ingest(current.captured, chunk)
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
                    current.problem = uplink.lastNotice?.let { DictationNote.Server(it.text) }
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
        _levels.value = SILENT
        if (!current.batch) uplink.stop(end)
        current.jobs.forEach { it.cancel() }
        if (!current.cancelled) {
            current.filling = scope.launch { fillFinalGaps(current) }
            current.filling?.join()
        }
        if (current.cancelled) takeWordsOut(current) else writeWords(current)
        val words = wordsOf(current)
        val problem =
            current.problem ?: when {
                current.cancelled || !current.lost -> null
                current.unreachable -> DictationNote.NoConnection
                else -> DictationNote.PartLost
            }
        current.recording.close()
        recordings.finish(current.id, current.captured, words, complete = !current.cancelled && !current.lost)
        take = null
        host.leaveForeground()
        _ended.value = EndedTake(current.id, current.draftKey, words, !current.cancelled, problem)
        if (problem != null && watching != current.draftKey) notify(problem)
        _state.value = DictationState()
        next?.let {
            next = null
            begin(it)
        }
    }

    /** While the take records, stretches the socket can no longer deliver are transcribed as soon as the connection is up. */
    private suspend fun fillGapsWhileRecording(current: Take) {
        while (true) {
            delay(GAP_POLL_MS)
            wordsOf(current).takeIf { it.isNotEmpty() }?.let { recordings.note(current.id, it) }
            if (uplink.state.value != UplinkState.Recording) continue
            gaps(current, uplink.uplinkFrontier).forEach { transcribe(current, it) }
        }
    }

    /**
     * After the socket closed: every stretch it did not deliver, and, when the take's receipt did not say
     * every word is in, everything after the last committed word.
     */
    private suspend fun fillFinalGaps(current: Take) {
        if (current.batch) return transcribe(current, SampleRange(0, current.captured))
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
            val text = withRetries(current) { server.transcribe(current.id, wavOf(samples), previous) }
            current.settled += piece
            when {
                text == null -> current.lost = true
                text.isNotBlank() -> current.backfilled += piece.end to text.trim()
            }
            writeWords(current)
        }
    }

    /** Null when the server refused for good or kept failing. */
    private suspend fun withRetries(
        current: Take,
        call: suspend () -> String,
    ): String? {
        RETRY_DELAYS_MS.forEachIndexed { attempt, wait ->
            try {
                return call()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                val transient = e.statusCode == null || e.isTransient
                current.unreachable = e.statusCode == null
                if (!transient || attempt == RETRY_DELAYS_MS.lastIndex) return null
            } catch (e: Exception) {
                if (attempt == RETRY_DELAYS_MS.lastIndex) return null
            }
            delay(wait)
        }
        return null
    }

    private fun allSegments(current: Take): List<Pair<Int, String>> =
        if (current.batch) current.backfilled else uplink.committedSegments + current.backfilled

    private fun wordsOf(current: Take): String =
        TakeText.compose(
            allSegments(current),
            if (current.dropPartial || current.batch) "" else uplink.partialText,
        )

    private fun takeWordsOut(current: Take) {
        val written = current.lastWritten ?: return
        drafts.rewrite(current.draftKey) { TakeText.remove(it, current.preText, written) }
    }

    private fun writeWords(current: Take) {
        if (current.cancelled) return
        val words = wordsOf(current)
        if (words.isEmpty()) return
        _state.update { if (it.takeId == current.id) it.copy(words = words) else it }
        if (!current.asked.writesDraft) return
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
        /** How many bars of the level meter [levels] holds. */
        const val LEVELS = 12
        private val SILENT = List(LEVELS) { 0f }

        /** Quieter than this is the room, not a voice. */
        private const val ROOM = 120.0

        /** A voice close to the phone. */
        private const val LOUD = 6_000.0

        /** The loudness of [chunk] on the scale an ear has, in tenths, so a quiet room does not redraw the meter. */
        internal fun levelOf(chunk: ShortArray): Float {
            if (chunk.isEmpty()) return 0f
            val rms = sqrt(chunk.sumOf { it.toDouble() * it } / chunk.size)
            if (rms <= ROOM) return 0f
            return (ln(rms / ROOM) / ln(LOUD / ROOM) * 10).roundToInt().coerceIn(1, 10) / 10f
        }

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
