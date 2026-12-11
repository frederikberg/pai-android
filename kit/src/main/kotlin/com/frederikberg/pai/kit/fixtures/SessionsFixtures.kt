package com.frederikberg.pai.kit.fixtures

/** The session list. */
object SessionsFixtures {
    private fun session(
        id: String,
        title: String,
        displayState: String,
        activity: String,
    ) = """
        {"id":"$id","session_type":"home","status":"active","state":"ready","display_state":"$displayState",
         "title":"$title","initial_message":"$title","session_tokens":18400,"created_at":"2026-11-01T08:00:00+00:00",
         "updated_at":"$activity","last_activity_at":"$activity","working_dir":"/home/guest","kind":"conversation"}
        """.trimIndent()

    val routes: Map<String, String> =
        mapOf(
            "GET /api/sessions" to
                "[${session(Fixtures.SESSION_HOME, "Plan the garden", "working", "2026-11-20T09:30:00+00:00")}," +
                "${session(Fixtures.SESSION_RESEARCH, "Compare train tickets", "done", "2026-11-19T17:10:00+00:00")}]",
        )

    val patterns: Map<String, String> = emptyMap()
}
