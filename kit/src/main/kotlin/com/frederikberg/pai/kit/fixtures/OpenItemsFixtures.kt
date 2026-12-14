package com.frederikberg.pai.kit.fixtures

/** Open items and decisions, and a session's subagents. */
object OpenItemsFixtures {
    private const val OWNER_HOME =
        """{"kind":"session","session_id":"${Fixtures.SESSION_HOME}","session_title":"Plan the garden",
            "session_state":"ready","task_name":null,"last_activity_at":"2026-11-20T09:30:00+00:00"}"""

    private fun item(
        id: String,
        kind: String,
        label: String,
        number: Int,
        title: String,
        options: String,
        recommendation: String,
        blocks: Boolean,
        pick: String? = null,
        messageId: Int? = null,
        position: Int? = null,
    ) = """
        {"id":"$id","kind":"$kind","label":"$label","number":$number,"title":"$title",
         "context":"What each answer changes, in a line.","recommendation":"$recommendation","options":$options,
         "blocks":$blocks,"state":"open","answer":null,"pick":${pick?.let { "\"$it\"" } ?: "null"},"picked_at":null,
         "todo_id":null,"owner":$OWNER_HOME,"report":null,"report_key":null,"moved_to":null,"message_id":$messageId,
         "message_position":$position,"created_at":"2026-11-20T09:00:00+00:00","updated_at":"2026-11-20T09:00:00+00:00",
         "resolved_at":null}
        """.trimIndent()

    private val decision =
        item(
            Fixtures.OPEN_ITEM,
            "decision",
            "D1",
            1,
            "Plant the tomatoes this week?",
            """["yes","no"]""",
            "yes",
            true,
            messageId = TranscriptFixtures.DECISION_MESSAGE,
            position = 0,
        )

    private val suggestion =
        item("00000000-0000-4000-8000-0000000000c2", "act", "S1", 1, "Order compost", """["Do it"]""", "", false)

    private val controls =
        """
        {"controls":{"can_nudge":true,"can_interrupt":true,"can_resume_after_interrupt":true,"agent_state":"running",
         "message_lands":"next_tool_round","reason":null},
         "nudges":[{"id":"00000000-0000-4000-8000-0000000000f1","kind":"message","text":"Use the shorter list","state":"relayed",
         "lands":"next_tool_round","error":null,"reworded":false,"created_at":"2026-11-20T09:31:00+00:00"}]}
        """.trimIndent()

    val routes: Map<String, String> =
        mapOf(
            "GET /api/open-items" to """{"items":[$decision,$suggestion],"counts":{"decisions":1,"acts":1}}""",
        )

    val patterns: Map<String, String> =
        mapOf(
            "PUT /api/open-items/{id}/pick" to
                """{"item":${item(
                    Fixtures.OPEN_ITEM,
                    "decision",
                    "D1",
                    1,
                    "Plant the tomatoes this week?",
                    """["yes","no"]""",
                    "yes",
                    true,
                    pick = "yes",
                    messageId = TranscriptFixtures.DECISION_MESSAGE,
                    position = 0,
                )}}""",
            "POST /api/open-items/{id}/transfer" to """{"item":$decision}""",
            "GET /api/session/{id}/subagent-controls" to controls,
        )
}
