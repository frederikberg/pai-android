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

    val routes: Map<String, String> = emptyMap()

    val patterns: Map<String, String> =
        mapOf(
            "GET /api/session/{id}/terminal" to TERMINAL_STREAM,
            "POST /api/session/{id}/terminal/input" to """{"ok":true}""",
            "POST /api/session/{id}/terminal/scroll" to """{"ok":true}""",
        )
}
