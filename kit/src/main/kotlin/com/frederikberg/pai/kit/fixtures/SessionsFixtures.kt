package com.frederikberg.pai.kit.fixtures

/** The session list: one session in each state a row can show, a pinned one, a scheduled one, and a search over them. */
object SessionsFixtures {
    /** Started by a scheduled task, so only the Scheduled and Both views list it. */
    const val SESSION_SCHEDULED = "00000000-0000-4000-8000-0000000000a6"

    private fun session(
        id: String,
        title: String,
        displayState: String,
        activity: String,
        state: String = "ready",
        extra: String = "",
        kind: String = "conversation",
    ) = """
        {"id":"$id","session_type":"home","status":"active","state":"$state","display_state":"$displayState",
         "title":"$title","initial_message":"$title","session_tokens":18400,"created_at":"2026-11-01T08:00:00+00:00",
         "updated_at":"$activity","last_activity_at":"$activity","working_dir":"/home/guest",
         "kind":"$kind"$extra}
        """.trimIndent()

    private val home =
        session(
            Fixtures.SESSION_HOME,
            "Plan the garden",
            "working",
            "2026-11-20T09:30:00+00:00",
            extra = ""","activity_counts":{"agents":1,"tasks":1}""",
        )
    private val research =
        session(Fixtures.SESSION_RESEARCH, "Compare train tickets", "done", "2026-11-19T17:10:00+00:00")
    private val blocked =
        session(
            Fixtures.SESSION_BLOCKED,
            "Book the venue",
            "blocked",
            "2026-11-18T12:00:00+00:00",
            state = "blocked",
            extra = ""","pinned_at":"2026-11-10T08:00:00+00:00"""",
        )
    private val closed =
        session(Fixtures.SESSION_CLOSED, "Old recipe notes", "closed", "2026-10-02T08:15:00+00:00", state = "closed")
    private val scheduled =
        session(
            SESSION_SCHEDULED,
            "Morning digest",
            "done",
            "2026-11-20T06:00:00+00:00",
            extra = ""","task_id":"digest"""",
        )

    /** An agent the Plan the garden conversation started: never a row of the list, opened from its conversation. */
    private val subagent =
        session(
            Fixtures.SESSION_SUBAGENT,
            "Research companion planting",
            "working",
            "2026-11-20T09:20:00+00:00",
            extra = ""","parent_session_id":"${Fixtures.SESSION_HOME}","subagent_name":"researcher"""",
            kind = "subagent",
        )

    private fun hit(
        session: String,
        tier: Int,
    ) = session.trimEnd().removeSuffix("}") + ""","score":0.7,"tier":$tier}"""

    val routes: Map<String, String> =
        mapOf(
            "GET /api/sessions" to "[$home,$blocked,$research,$closed,$scheduled,$subagent]",
            "GET /api/sessions/search" to "[${hit(research, 1)},${hit(home, 2)}]",
        )

    /** The actions answer as the server does, so a row reacts in a fixture run. */
    val patterns: Map<String, String> =
        mapOf(
            "POST /api/session/{id}/close" to """{"status":"closed"}""",
            "POST /api/session/{id}/compact-and-close" to """{"status":"started"}""",
            "POST /api/session/{id}/resume" to """{"status":"resumed"}""",
            "DELETE /api/session/{id}" to """{"status":"deleted"}""",
        )
}
