package com.frederikberg.pai.kit.fixtures

/** One session's transcript: every kind of row the screen draws, in a conversation about a garden. */
object TranscriptFixtures {
    private const val AT = "2026-11-20T09:"

    private fun entry(
        id: Int,
        type: String,
        minute: Int,
        fields: String,
    ) = """{"id":$id,"session_id":"${Fixtures.SESSION_HOME}","type":"$type","timestamp":"$AT${"%02d".format(
        minute,
    )}:00+00:00",$fields}"""

    private fun quoted(text: String) =
        "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""

    private val reply =
        """
        Here is a first plan for the **raised beds**:

        1. Clear the north corner
        2. Order *two* cubic metres of soil
        3. Plant the `kale` seedlings

        | Bed | Size |
        |-----|------|
        | A   | 2 m  |

        ```
        soil = beds * 0.4
        ```

        > Frost is still possible until May.

        pai-file: /home/guest/garden/plan.png
        pai-file: /home/guest/garden/budget.csv

        More on [companion planting](https://example.com/companions).
        """.trimIndent()

    /** A decision the reply asks for; the open-items fixtures hold the card the server made from it. */
    private val decisionBlock = "> [!decision] Plant the tomatoes this week?\n> - yes\n> - no"

    private val messages =
        listOf(
            entry(101, "system", 0, "\"subtype\":\"compact\",\"content\":\"\""),
            entry(
                102,
                "system",
                0,
                "\"subtype\":\"compact_summary\",\"content\":${quoted(
                    "The garden plan so far: beds, soil, seedlings.",
                )}",
            ),
            entry(
                103,
                "user",
                1,
                "\"content\":${quoted(
                    "Can you plan the raised beds?\n\n/home/guest/.claude/attachments/s/plot.jpg /home/guest/.claude/attachments/s/notes.pdf",
                )}",
            ),
            entry(104, "user", 1, "\"subtype\":\"command\",\"content\":${quoted("/garden\n\nnorth corner")}"),
            entry(
                105,
                "assistant",
                2,
                "\"thinking\":${quoted("The plot is small; two beds fit.")}," +
                    "\"tool_calls\":[{\"id\":\"c1\",\"name\":\"Bash\",\"input\":{\"command\":\"ls ~/garden\"}}," +
                    "{\"id\":\"c2\",\"name\":\"Edit\",\"input\":{\"file_path\":\"/home/guest/garden/plan.md\"," +
                    "\"old_string\":\"one bed\",\"new_string\":\"two beds\"}}]",
            ),
            entry(
                106,
                "tool_result",
                2,
                "\"tool_result\":{\"tool_use_id\":\"c1\",\"tool_name\":\"Bash\",\"content\":${quoted(
                    "plan.md\nbudget.csv",
                )}}",
            ),
            entry(
                107,
                "tool_result",
                2,
                "\"tool_result\":{\"tool_use_id\":\"c3\",\"tool_name\":\"Bash\",\"content\":\"ok\"," +
                    "\"bash_edit_diff\":{\"files\":[{\"filePath\":\"/home/guest/garden/plan.md\"," +
                    "\"hunks\":[{\"oldStart\":1," +
                    "\"oldLines\":1,\"newStart\":1,\"newLines\":1,\"lines\":[\"-one bed\",\"+two beds\"]}]}]}}",
            ),
            entry(
                108,
                "tool_result",
                3,
                "\"tool_result\":{\"tool_use_id\":\"c4\",\"tool_name\":\"Read\",\"content\":\"File not found\",\"is_error\":true}",
            ),
            entry(109, "assistant", 3, "\"content\":${quoted(reply)}"),
            entry(
                110,
                "system",
                3,
                "\"subtype\":\"hook\",\"content\":\"\"," +
                    "\"hook_summary\":{\"hook_names\":[\"format\"],\"has_errors\":true," +
                    "\"errors\":[\"format: exit 1\"]}",
            ),
            entry(
                111,
                "tool_result",
                4,
                "\"notification_marker\":\"pai-notify:00000000-0000-4000-8000-0000000000b1\"," +
                    "\"tool_result\":{\"tool_use_id\":\"c5\",\"tool_name\":\"notify\",\"content\":${quoted(
                        "title: Beds planned\nbody: Two beds fit the north corner.",
                    )}}",
            ),
            entry(
                112,
                "user",
                5,
                "\"subtype\":\"pai_message\",\"origin\":\"agent\",\"origin_meta\":{\"from\":\"Shopping list\"}," +
                    "\"content\":${quoted("Soil is on the list.")}",
            ),
            entry(
                113,
                "user",
                5,
                "\"subtype\":\"agent_message\",\"content\":${quoted("researcher\n\nKale prefers partial shade.")}",
            ),
            entry(114, "system", 6, "\"subtype\":\"interrupt\",\"content\":\"[Request interrupted by user]\""),
            entry(115, "user", 6, "\"content\":${quoted("Thanks, that works.")}"),
            entry(
                116,
                "assistant",
                7,
                "\"content\":${quoted(
                    "Glad it helps. I will check the frost dates next week.\n\n$decisionBlock",
                )}",
            ),
        )

    private val page = "[" + messages.joinToString(",") + "]"

    val routes: Map<String, String> = emptyMap()

    val patterns: Map<String, String> =
        mapOf(
            "GET /api/session/{id}/messages" to page,
            "GET /api/session/{id}/messages/find" to
                """{"message_ids":[103,109,115],"total":3,"as_of_id":116,"capped":false}""",
            "PUT /api/session/{id}/read-position" to """{"saved_at":"2026-11-20T10:00:00+00:00"}""",
        )

    /** The reply that carries the decision block. */
    const val DECISION_MESSAGE = 116

    /** The message ids the transcript page holds, for tests that walk it. */
    val messageIds: List<Long> = (101L..116L).toList()
}
