package com.frederikberg.pai.kit.fixtures

/** A session's terminal and reading replies aloud. */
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

    val routes: Map<String, String> = mapOf("GET /api/playback/voices" to PLAYBACK_VOICES)

    val patterns: Map<String, String> =
        mapOf(
            "GET /api/session/{id}/playback/{message_id}" to PLAYBACK_MANIFEST,
            "GET /api/session/{id}/playback/{message_id}/segments/{index}/audio" to SILENT_WAV,
            "GET /api/session/{id}/terminal" to TERMINAL_STREAM,
            "POST /api/session/{id}/terminal/input" to """{"ok":true}""",
            "POST /api/session/{id}/terminal/scroll" to """{"ok":true}""",
        )
}
