package com.frederikberg.pai.kit.fixtures

/** Open items and decisions, and a session's subagents. */
object OpenItemsFixtures {
    const val SUGGESTION_ID = "00000000-0000-4000-8000-0000000000c2"

    private val controls =
        """
        {"controls":{"can_nudge":true,"can_interrupt":true,"can_resume_after_interrupt":true,"agent_state":"running",
         "message_lands":"next_tool_round","reason":null},
         "nudges":[{"id":"00000000-0000-4000-8000-0000000000f1","kind":"message","text":"Bitte nur Häuser mit Aufzug","state":"relayed",
         "lands":"next_tool_round","error":null,"reworded":false,"created_at":"2026-11-20T09:31:00+00:00"}]}
        """.trimIndent()

    val routes: Map<String, String> by lazy {
        mapOf("GET /api/open-items" to FixtureWorld.pinned.read("open-items"))
    }

    val patterns: Map<String, String> by lazy {
        val world = FixtureWorld.pinned
        mapOf(
            "PUT /api/open-items/{id}/pick" to
                world.openItems.sampleItem(
                    Fixtures.OPEN_ITEM,
                    pick = "ICE 583 um 07:28",
                ),
            "POST /api/open-items/{id}/transfer" to world.openItems.sampleItem(Fixtures.OPEN_ITEM),
            "GET /api/session/{id}/subagent-controls" to controls,
        )
    }
}
