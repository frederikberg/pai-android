package com.frederikberg.pai.kit.fixtures

import com.frederikberg.pai.kit.dictation.VoiceFrames
import com.frederikberg.pai.kit.dictation.VoiceSocket
import com.frederikberg.pai.kit.dictation.VoiceSocketEvent
import com.frederikberg.pai.kit.dictation.VoiceSocketOpener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.nio.ByteBuffer

/** A session's terminal, reading replies aloud and dictation. */
object SessionToolsFixtures {
    /**
     * One terminal frame as the stream sends it: the reset marker, then a capture with colour. The stream
     * closes after it, so a screen opened in fixture mode paints once and repaints on each reconnect.
     */
    const val TERMINAL_STREAM =
        "event: frame\n" +
            "data: {\"data\":\"\\u001b[H\\u001b[2J" +
            "\\u001b[1m\\u001b[36mClaude Code\\u001b[0m \\u001b[2mexample-project\\u001b[0m\\n" +
            "\\n" +
            "\\u001b[32m\\u2713\\u001b[0m 3 tests passed\\n" +
            "\\u001b[31m\\u2717\\u001b[0m 1 test failed\\n" +
            "\\n" +
            "\\u001b[7m > \\u001b[0m run the failing test again\\n\",\"live\":true}\n\n"

    /** `GET /api/session/{id}/playback/{message_id}`: two short parts, nothing synthesised yet. */
    const val PLAYBACK_MANIFEST =
        """{"message_id":9054,"voice_id":null,"model":"chirp3-hd",
           "segments":[{"index":0,"chars":180,"est_ms":1000,"duration_ms":null,"ready":false,"provider":null},
                       {"index":1,"chars":160,"est_ms":1000,"duration_ms":null,"ready":false,"provider":null}],
           "usage":{"chars_used":1200,"daily_char_cap":50000,"resets_at":"2026-11-21T00:00:00+01:00"}}"""

    /** `GET /api/playback/voices`: voices in two languages, so the list shows its headings. */
    const val PLAYBACK_VOICES =
        """{"model":"chirp3-hd","default_voice_id":"de-DE-Chirp3-HD-Aoede","builtin_voice_id":"en-US-Chirp3-HD-Aoede",
           "voices":[{"voice_id":"de-DE-Chirp3-HD-Aoede","name":"Aoede","language":"de-DE","gender":"female"},
                     {"voice_id":"de-DE-Chirp3-HD-Charon","name":"Charon","language":"de-DE","gender":"male"},
                     {"voice_id":"en-US-Chirp3-HD-Aoede","name":"Aoede","language":"en-US","gender":"female"}]}"""

    /**
     * One second of silence as a WAV file, written so every byte is below 0x80: the interceptor answers
     * with a string, and only such bytes survive its encoding unchanged. The sample rate (8192 Hz) and the
     * sizes are chosen for that.
     */
    val SILENT_WAV: String =
        run {
            fun le(
                value: Int,
                bytes: Int,
            ) = (0 until bytes).map { ((value shr (8 * it)) and 0xFF).toChar() }.joinToString("")
            val data = 16_384
            "RIFF" + le(36 + data, 4) + "WAVEfmt " + le(16, 4) + le(1, 2) + le(1, 2) + le(8_192, 4) + le(16_384, 4) +
                le(2, 2) + le(16, 2) + "data" + le(data, 4) + "\u0000".repeat(data)
        }

    /** Words the fixture voice socket hears in whatever the microphone gives it. */
    val DICTATED_WORDS = listOf("Dictated", "in", "fixture", "mode,", "word", "by", "word.")

    val routes: Map<String, String> =
        mapOf(
            "GET /api/playback/voices" to PLAYBACK_VOICES,
            "GET /api/voice/auth-token" to """{"token":"fixture-ticket"}""",
        )

    val patterns: Map<String, String> =
        mapOf(
            "GET /api/session/{id}/playback/{message_id}" to PLAYBACK_MANIFEST,
            "GET /api/session/{id}/playback/{message_id}/segments/{index}/audio" to SILENT_WAV,
            "GET /api/session/{id}/terminal" to TERMINAL_STREAM,
            "POST /api/session/{id}/terminal/input" to """{"ok":true}""",
            "POST /api/session/{id}/terminal/scroll" to """{"ok":true}""",
            "POST /api/voice/takes/{id}/audio" to """{"text":"(words the connection missed)"}""",
        )
}

/**
 * A voice socket that answers like the server's dictation without one: `ready` on `hello`, an `ack` per
 * audio frame, a pong-worthy ping every five seconds, one more word of [SessionToolsFixtures.DICTATED_WORDS]
 * as a partial every second of audio, committed in a segment every few words, and `take_done` once the gate
 * closes.
 */
class FixtureVoiceSocketOpener(
    private val scope: CoroutineScope,
) : VoiceSocketOpener {
    override fun open(): VoiceSocket = FixtureVoiceSocket(scope)
}

private class FixtureVoiceSocket(
    scope: CoroutineScope,
) : VoiceSocket {
    private val channel = Channel<VoiceSocketEvent>(Channel.UNLIMITED)
    override val events: ReceiveChannel<VoiceSocketEvent> = channel
    private var takeId: String? = null
    private var seq = 0
    private var samples = 0
    private var words = 0
    private var committedWords = 0
    private var endSample = 0
    private val pinger: Job =
        scope.launch {
            while (isActive) {
                delay(5_000)
                say("""{"type":"ping"}""")
            }
        }

    override fun sendText(text: String) {
        when {
            "\"type\":\"hello\"" in text ->
                say(
                    """{"type":"ready","resume_token":"fixture","bus_owner":"transcription","resumed":false,"silence_allowed":true}""",
                )
            "\"type\":\"gate\"" in text && "\"open\":true" in text ->
                takeId = Regex("\"take_id\":\"([^\"]+)\"").find(text)?.groupValues?.get(1)
            "\"type\":\"gate\"" in text -> {
                commit()
                say("""{"type":"take_done","take_id":"$takeId","final_seq":${seq - 1},"ended":"committed"}""")
            }
        }
    }

    override fun sendBinary(bytes: ByteArray) {
        val frame = ByteBuffer.wrap(bytes)
        val frameSeq = frame.int
        val offset = frame.int
        endSample = offset + (bytes.size - 8) / 2
        say("""{"type":"ack","through_seq":$frameSeq}""")
        samples += (bytes.size - 8) / 2
        if (samples < VoiceFrames.UPLINK_HZ) return
        samples -= VoiceFrames.UPLINK_HZ
        words++
        if (words - committedWords >= 4) {
            commit()
        } else {
            val partial = spoken(committedWords, words)
            say("""{"type":"transcript","take_id":"$takeId","text":"$partial","is_final":false,"seq":${seq++}}""")
        }
    }

    private fun commit() {
        if (words == committedWords) return
        val text = spoken(committedWords, words)
        committedWords = words
        say(
            """{"type":"transcript","take_id":"$takeId","text":"$text","is_final":true,"segment":true,""" +
                """"seq":${seq++},"end_sample":$endSample}""",
        )
    }

    private fun spoken(
        from: Int,
        to: Int,
    ): String =
        (from until to).joinToString(" ") {
            SessionToolsFixtures.DICTATED_WORDS[it % SessionToolsFixtures.DICTATED_WORDS.size]
        }

    private fun say(text: String) {
        channel.trySend(VoiceSocketEvent.Text(text))
    }

    override fun close(
        code: Int,
        reason: String,
    ) {
        pinger.cancel()
        channel.trySend(VoiceSocketEvent.Closed(code, reason))
        channel.close()
    }
}
