package com.frederikberg.pai.kit.dictation

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Where a take's connection stands. */
enum class UplinkState {
    Idle,

    /** The first connection is being made; audio is captured and queued meanwhile. */
    Connecting,

    /** Audio is going up and words are coming back. */
    Recording,

    /** The connection dropped; capture goes on and a new one is being made. */
    Reconnecting,

    /** Stop was pressed: the last audio is going up and the take's receipt is awaited. */
    Stopping,
}

/** Why a take ended. */
enum class TakeEnd {
    /** The person pressed stop. */
    Stopped,

    /** The server refused the credential, or the microphone failed: nothing more could be done for the take. */
    Failed,
}

/** What the uplink needs from outside, read when it is used so a renewed credential applies to the next connection. */
class UplinkDependencies(
    val opener: VoiceSocketOpener,
    /** A credential for `hello.auth`; throws when none can be had right now. */
    val ticket: suspend () -> String,
    val device: () -> VoiceDevice? = { null },
    /** Milliseconds on a clock that only moves forward. */
    val now: () -> Long,
    val log: (String) -> Unit = {},
)

/**
 * One take's connection to the voice socket: sends the captured audio as it comes, assembles the words that
 * come back, and owns everything about whether that is working right now: the take's gate, which stretches
 * the server has received ([acknowledgedRanges]), the silence gate, reconnecting with backoff, and the
 * liveness the server's pings are the authority for.
 *
 * Capture never waits for the connection. While it is down, the last [MAX_QUEUED_SECONDS] are held and sent
 * on the next `ready`; anything older is left unacknowledged, a gap for [Dictation] to transcribe from the
 * take's own recording. Nothing ever replays a long outage over the socket, which refuses more than a short
 * burst.
 *
 * Every call and every callback runs on [scope]'s one thread.
 */
class VoiceUplink(
    private val scope: CoroutineScope,
    private val deps: UplinkDependencies,
) {
    private val _state = MutableStateFlow(UplinkState.Idle)
    val state: StateFlow<UplinkState> = _state.asStateFlow()

    private val _words = MutableStateFlow("")

    /** The take's words so far: every committed segment in spoken order, then the partial being spoken. */
    val words: StateFlow<String> = _words.asStateFlow()

    private val _withholding = MutableStateFlow(false)

    /** The silence gate is holding the microphone back right now. */
    val withholding: StateFlow<Boolean> = _withholding.asStateFlow()

    var isMuted = false
        private set

    /** Hears every notice the server sends. */
    var onNotice: ((VoiceDown.Notice) -> Unit)? = null

    /** The last notice the server sent, for the person to read. */
    var lastNotice: VoiceDown.Notice? = null
        private set

    /** How much of the take has been captured so far. */
    var capturedUpTo = 0
        private set

    /** Set once `take_done` arrived for the take. */
    var takeDone: VoiceDown.TakeDone? = null
        private set

    /** The highest transcript `seq` applied on the current server bus, compared with `take_done.final_seq`. */
    var highestAppliedSeq = -1
        private set

    var end: TakeEnd? = null
        private set

    private var gate: SilenceGate? = null
    private var takeId = ""
    private var draftKey = ""
    private var resumeToken: String? = null
    private var socket: VoiceSocket? = null
    private var socketJob: Job? = null
    private var watchdog: Job? = null
    private var reconnectJob: Job? = null
    private var reconnectAttempt = 0
    private var readyCount = 0
    private var lastReceiveAt = 0L
    private var nextSeq = 0
    private val inFlight = LinkedHashMap<Int, SampleRange>()
    private val acked = mutableListOf<SampleRange>()
    private val pending = ArrayDeque<Pair<Int, ShortArray>>()
    private var pendingSamples = 0
    private val segments = mutableListOf<Segment>()
    private var partial = ""
    private var socketDiedDuringStop = false
    private var stopWaitingRequested = false

    private class Segment(
        val endSample: Int,
        val seq: Int,
        val text: String,
    )

    /**
     * Every stretch of the take that needs nothing more from this phone: received by the server, or withheld
     * by the silence gate. Everything captured outside these is still on its way, or a gap.
     */
    val acknowledgedRanges: List<SampleRange>
        get() = SampleRange.merge(acked + (gate?.withheldRanges.orEmpty()) + listOfNotNull(gate?.openWithheldRange))

    /** The words the server committed, placed where they end in the take: the order a gap's words are put among them. */
    val committedSegments: List<Pair<Int, String>>
        get() = sortedSegments().map { it.endSample to it.text }

    /** What is being said right now, replaced by every partial and cleared once committed. */
    val partialText: String get() = partial

    /** The first sample the socket may still deliver; unacknowledged audio before it is a gap nothing here will send. */
    val uplinkFrontier: Int
        get() =
            listOfNotNull(pending.firstOrNull()?.first, inFlight.values.minOfOrNull { it.start }, gate?.heldBackFrom)
                .fold(capturedUpTo) { a, b -> minOf(a, b) }

    val canStart: Boolean get() = _state.value == UplinkState.Idle

    /** Opens the take [takeId] dictating into [draftKey]; [silenceGate] null streams everything. */
    fun start(
        draftKey: String,
        takeId: String,
        silenceGate: SilenceGateSettings?,
    ) {
        if (!canStart) return
        this.draftKey = draftKey
        this.takeId = takeId
        gate = silenceGate?.let(::SilenceGate)
        resumeToken = null
        isMuted = false
        lastNotice = null
        capturedUpTo = 0
        takeDone = null
        highestAppliedSeq = -1
        end = null
        reconnectAttempt = 0
        readyCount = 0
        nextSeq = 0
        inFlight.clear()
        acked.clear()
        pending.clear()
        pendingSamples = 0
        segments.clear()
        partial = ""
        socketDiedDuringStop = false
        stopWaitingRequested = false
        _words.value = ""
        _withholding.value = false
        _state.value = UplinkState.Connecting
        connect()
    }

    /** Hands over captured audio at [offset]; queued while the connection is down, never refused while the take runs. */
    fun ingest(
        offset: Int,
        samples: ShortArray,
    ) {
        if (_state.value == UplinkState.Idle || samples.isEmpty()) return
        capturedUpTo = maxOf(capturedUpTo, offset + samples.size)
        if (_state.value == UplinkState.Stopping) return
        val toSend = if (isMuted) ShortArray(samples.size) else samples
        val gate = gate ?: return sendOrQueue(offset, toSend)
        sendGated(gate.push(offset, toSend))
    }

    fun toggleMute() {
        isMuted = !isMuted
    }

    /** The phone's network came back: skip whatever backoff a reconnect is still waiting out. */
    fun retryNow() {
        if (_state.value != UplinkState.Reconnecting) return
        reconnectJob?.cancel()
        connect()
    }

    /**
     * Ends the take: the gate closes once every captured sample went up, then the connection stays open until
     * the take's receipt arrives, [FINISHING_DEADLINE_MS] pass, the socket dies or [stopWaiting] is called.
     * Without a live connection there is nothing to wait for.
     */
    suspend fun stop(end: TakeEnd = TakeEnd.Stopped) {
        if (_state.value == UplinkState.Idle || _state.value == UplinkState.Stopping) return
        val wasConnected = _state.value == UplinkState.Recording
        _state.value = UplinkState.Stopping
        reconnectJob?.cancel()
        val socket = socket
        if (wasConnected && socket != null) {
            gate?.stopFlush()?.forEach { send(it.offset, it.samples, socket) }
            socket.sendText(
                VoiceFrames.gate(
                    open = false,
                    takeId = takeId,
                    capturedSamples = capturedUpTo,
                    withheld = gate?.withheldRanges.orEmpty(),
                ),
            )
            if (end == TakeEnd.Stopped) awaitReceipt()
            socket.sendText(VoiceFrames.bye("stop"))
            socket.close(1000, "stop")
        } else {
            socket?.close(1000, "stop")
        }
        socketJob?.cancel()
        watchdog?.cancel()
        this.socket = null
        _withholding.value = false
        this.end = end
        _state.value = UplinkState.Idle
    }

    /** Ends the finishing wait now; the server finishes the take whether or not this phone listens. */
    fun stopWaiting() {
        if (_state.value == UplinkState.Stopping) stopWaitingRequested = true
    }

    private suspend fun awaitReceipt() {
        val deadline = deps.now() + FINISHING_DEADLINE_MS
        while (takeDone == null && !socketDiedDuringStop && !stopWaitingRequested && deps.now() < deadline) {
            delay(100)
        }
    }

    private fun connect() {
        socketJob?.cancel()
        socketJob =
            scope.launch {
                val auth =
                    try {
                        deps.ticket()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        deps.log("voice ticket failed: ${e.message}")
                        scheduleReconnect()
                        return@launch
                    }
                val opened = deps.opener.open()
                socket = opened
                opened.sendText(
                    VoiceFrames.hello(
                        auth = auth,
                        draftKey = draftKey,
                        silenceGate = gate?.settings?.enabled == true,
                        resumeToken = resumeToken,
                        device = deps.device(),
                    ),
                )
                lastReceiveAt = deps.now()
                startWatchdog(opened)
                for (event in opened.events) {
                    lastReceiveAt = deps.now()
                    when (event) {
                        is VoiceSocketEvent.Text -> VoiceFrames.parse(event.text)?.let { handle(it, opened) }
                        is VoiceSocketEvent.Binary ->
                            // Dictation never asks for speech; a frame that comes anyway is acknowledged as heard.
                            VoiceFrames.downlinkRef(event.bytes)?.let { opened.sendText(VoiceFrames.played(it)) }
                        is VoiceSocketEvent.Closed -> {
                            connectionLost(opened, event.reason)
                            return@launch
                        }
                    }
                }
                connectionLost(opened, "closed")
            }
    }

    private fun handle(
        frame: VoiceDown,
        socket: VoiceSocket,
    ) {
        when (frame) {
            is VoiceDown.Ready -> {
                resumeToken = frame.resumeToken
                // A fresh connection streams with no memory of the room.
                gate?.reset()
                gate?.setAllowed(frame.silenceAllowed)
                _withholding.value = false
                reconnectAttempt = 0
                if (_state.value != UplinkState.Stopping) _state.value = UplinkState.Recording
                // `seq` belongs to the socket and restarts on every one; what the replaced socket sent and never
                // saw acknowledged stays a gap.
                nextSeq = 0
                inFlight.clear()
                if (!frame.resumed) {
                    // A fresh server bus numbers its transcripts from 0 again and needs the take opened once more.
                    highestAppliedSeq = -1
                    if (readyCount > 0) {
                        // The bus before it is gone with whatever it heard and never committed: from the last
                        // committed word on, its audio counts as not delivered.
                        val lastCommitted = segments.maxOfOrNull { it.endSample } ?: 0
                        val kept = SampleRange.subtract(acked, listOf(SampleRange(lastCommitted, Int.MAX_VALUE)))
                        acked.clear()
                        acked += kept
                        partial = ""
                        publishWords()
                    }
                    socket.sendText(VoiceFrames.gate(open = true, takeId = takeId))
                }
                readyCount++
                flushPending(socket)
            }
            is VoiceDown.Ack -> {
                val through = inFlight.keys.filter { it <= frame.throughSeq }
                if (through.isEmpty()) return
                acked += through.mapNotNull { inFlight.remove(it) }
                val merged = SampleRange.merge(acked)
                acked.clear()
                acked += merged
            }
            is VoiceDown.State -> gate?.let { sendGated(it.setAllowed(frame.silenceAllowed)) }
            is VoiceDown.Notice -> {
                lastNotice = frame
                onNotice?.invoke(frame)
                deps.log("voice notice ${frame.code}: ${frame.text}")
                if (frame.code == VoiceDown.Notice.AUTH_EXPIRED) scope.launch { stop(TakeEnd.Failed) }
            }
            VoiceDown.Ping -> socket.sendText(VoiceFrames.pong())
            is VoiceDown.Transcript -> {
                // The tail of an earlier take on a reused bus never lands in this one.
                if (frame.takeId != null && frame.takeId != takeId) return
                highestAppliedSeq = maxOf(highestAppliedSeq, frame.seq)
                if (frame.isFinal) {
                    segments += Segment(frame.endSample ?: 0, frame.seq, frame.text)
                    partial = ""
                } else {
                    partial = frame.text
                }
                publishWords()
            }
            is VoiceDown.TakeDone -> if (frame.takeId == takeId) takeDone = frame
            VoiceDown.Other -> Unit
        }
    }

    private fun connectionLost(
        lost: VoiceSocket,
        reason: String,
    ) {
        if (lost !== socket) return
        watchdog?.cancel()
        if (_state.value == UplinkState.Stopping) {
            socketDiedDuringStop = true
            return
        }
        if (_state.value == UplinkState.Idle) return
        deps.log("voice connection lost: $reason")
        socket = null
        _state.value = UplinkState.Reconnecting
        scheduleReconnect()
    }

    private fun scheduleReconnect() {
        if (_state.value == UplinkState.Stopping || _state.value == UplinkState.Idle) return
        if (_state.value == UplinkState.Recording) _state.value = UplinkState.Reconnecting
        reconnectAttempt += 1
        val wait = BACKOFF_SECONDS[minOf(reconnectAttempt, BACKOFF_SECONDS.size) - 1] * 1000L
        reconnectJob?.cancel()
        reconnectJob =
            scope.launch {
                delay(wait)
                if (_state.value == UplinkState.Connecting || _state.value == UplinkState.Reconnecting) connect()
            }
    }

    /** A socket that stopped carrying anything without closing is treated as lost. */
    private fun startWatchdog(watched: VoiceSocket) {
        watchdog?.cancel()
        watchdog =
            scope.launch {
                while (true) {
                    delay(WATCHDOG_MS)
                    if (deps.now() - lastReceiveAt >= WATCHDOG_MS) {
                        watched.close(4000, "no traffic")
                        connectionLost(watched, "no traffic for ${WATCHDOG_MS / 1000}s")
                        return@launch
                    }
                }
            }
    }

    private fun sendGated(output: SilenceGate.Output) {
        output.send.forEach { sendOrQueue(it.offset, it.samples) }
        val at = output.silenceAt
        // Only on a live socket: the gate resets on the `ready` that ends an outage anyway.
        if (at != null && _state.value == UplinkState.Recording) socket?.sendText(VoiceFrames.silence(at))
        _withholding.value = gate?.isWithholding == true
    }

    private fun sendOrQueue(
        offset: Int,
        samples: ShortArray,
    ) {
        val live = socket
        if (_state.value == UplinkState.Recording && live != null) {
            send(offset, samples, live)
            return
        }
        pending.addLast(offset to samples)
        pendingSamples += samples.size
        while (pendingSamples > MAX_QUEUED_SECONDS * VoiceFrames.UPLINK_HZ && pending.isNotEmpty()) {
            pendingSamples -= pending.removeFirst().second.size
        }
    }

    private fun flushPending(socket: VoiceSocket) {
        while (pending.isNotEmpty()) {
            val (offset, samples) = pending.removeFirst()
            send(offset, samples, socket)
        }
        pendingSamples = 0
    }

    private fun send(
        offset: Int,
        samples: ShortArray,
        socket: VoiceSocket,
    ) {
        val seq = nextSeq++
        inFlight[seq] = SampleRange(offset, offset + samples.size)
        socket.sendBinary(VoiceFrames.packAudio(seq, offset, samples))
    }

    private fun sortedSegments() = segments.sortedWith(compareBy<Segment> { it.endSample }.thenBy { it.seq })

    private fun publishWords() {
        _words.value = (sortedSegments().map { it.text } + partial).filter { it.isNotEmpty() }.joinToString(" ")
    }

    companion object {
        /** Above the server's ping interval plus its timeout, so one late ping is not a dead link. */
        const val WATCHDOG_MS = 12_000L

        /** How long a stop waits for the take's receipt before leaving anyway; the server finishes it regardless. */
        const val FINISHING_DEADLINE_MS = 30_000L

        /** The most audio held while the connection is down; a replay longer than this is refused by the server. */
        const val MAX_QUEUED_SECONDS = 20

        /** Seconds before each reconnect; the last repeats for as long as the take runs. */
        val BACKOFF_SECONDS = listOf(2, 4, 8, 16, 30)
    }
}
