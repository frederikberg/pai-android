package com.frederikberg.pai.kit.fixtures

/**
 * The session list: one session in each state a row can show, a pinned one, a scheduled one, an
 * ultra-fast one, and a search over them.
 */
object SessionsFixtures {
    /** Started by a scheduled task, so only the Scheduled and Both views list it. */
    const val SESSION_SCHEDULED = "00000000-0000-4000-8000-0000000000a6"

    /** The letter to the tax office: done, its reply long. */
    const val SESSION_LETTER = Fixtures.SESSION_RESEARCH

    /** `display_state` error: it needs attention. */
    const val SESSION_ERROR = "00000000-0000-4000-8000-0000000000a7"

    /** A second working session. */
    const val SESSION_MEALS = "00000000-0000-4000-8000-0000000000a8"

    /** An ultra-fast chat. */
    const val SESSION_ULTRAFAST = "00000000-0000-4000-8000-0000000000a9"

    /** Taken out of the list by its person; only "Show hidden" and a search list it. */
    const val SESSION_HIDDEN = "00000000-0000-4000-8000-0000000000ab"

    /** Still starting, nothing said yet. */
    const val SESSION_STARTING = "00000000-0000-4000-8000-0000000000aa"

    val routes: Map<String, String> by lazy {
        val world = FixtureWorld.pinned
        mapOf(
            "GET /api/sessions" to world.read("sessions"),
            "GET /api/sessions/search" to world.sessions.sampleSearch("die"),
        )
    }

    /** The actions answer as the server does, for a store exercised without a [FixtureWorld]. */
    val patterns: Map<String, String> =
        mapOf(
            "POST /api/session/{id}/close" to """{"status":"closed"}""",
            "POST /api/session/{id}/compact-and-close" to """{"status":"started"}""",
            "POST /api/session/{id}/resume" to """{"status":"resumed"}""",
            "DELETE /api/session/{id}" to """{"status":"deleted"}""",
        )
}
