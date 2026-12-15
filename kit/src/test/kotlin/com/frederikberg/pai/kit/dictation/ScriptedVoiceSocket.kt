package com.frederikberg.pai.kit.dictation

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import java.nio.ByteBuffer

/** A voice socket a test plays the server's side of: it records what the client sends and delivers what the test says. */
class ScriptedVoiceSocket : VoiceSocket {
    private val channel = Channel<VoiceSocketEvent>(Channel.UNLIMITED)
    override val events: ReceiveChannel<VoiceSocketEvent> = channel
    val texts = mutableListOf<String>()

    /** Every audio frame sent: its seq, its sample offset and how many samples it carried. */
    val frames = mutableListOf<Triple<Int, Int, Int>>()
    var closed = false
        private set

    override fun sendText(text: String) {
        if (!closed) texts += text
    }

    override fun sendBinary(bytes: ByteArray) {
        if (closed) return
        val buffer = ByteBuffer.wrap(bytes)
        frames += Triple(buffer.int, buffer.int, (bytes.size - 8) / 2)
    }

    override fun close(
        code: Int,
        reason: String,
    ) {
        if (closed) return
        closed = true
        channel.trySend(VoiceSocketEvent.Closed(code, reason))
        channel.close()
    }

    /** The server says [json]. */
    fun say(json: String) {
        channel.trySend(VoiceSocketEvent.Text(json))
    }

    /** The connection dies under the client, as a lost network does. */
    fun drop() {
        closed = true
        channel.trySend(VoiceSocketEvent.Closed(null, "network lost"))
        channel.close()
    }

    fun ready(resumed: Boolean = false) =
        say(
            """{"type":"ready","resume_token":"rt","bus_owner":"transcription","resumed":$resumed,"silence_allowed":true}""",
        )

    fun ackAll() = frames.lastOrNull()?.let { say("""{"type":"ack","through_seq":${it.first}}""") }

    /** The take id the client opened its gate with. */
    fun takeId(): String =
        texts.firstNotNullOf { Regex("\"take_id\":\"([^\"]+)\"").find(it)?.groupValues?.get(1) }

    fun sentTypes(): List<String> = texts.map { Regex("\"type\":\"([a-z_]+)\"").find(it)!!.groupValues[1] }
}

/** Hands out a fresh [ScriptedVoiceSocket] per connection and keeps them in order. */
class ScriptedOpener : VoiceSocketOpener {
    val sockets = mutableListOf<ScriptedVoiceSocket>()

    val last: ScriptedVoiceSocket get() = sockets.last()

    override fun open(): VoiceSocket = ScriptedVoiceSocket().also { sockets += it }
}
