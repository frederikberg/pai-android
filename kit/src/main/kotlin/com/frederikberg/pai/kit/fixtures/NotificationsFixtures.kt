package com.frederikberg.pai.kit.fixtures

/** The notification feed. */
object NotificationsFixtures {
    const val NOTIFICATION_TODO = "00000000-0000-4000-8000-0000000000b3"
    const val NOTIFICATION_REPORT = "00000000-0000-4000-8000-0000000000b4"

    private val unread =
        """
        {"id":"${Fixtures.NOTIFICATION_UNREAD}","kind":"agent","channel":"sessions","title":"Garden plan ready",
         "body":"I drafted the **planting order** for the raised beds:\n\n- tomatoes after the last frost\n- beans along the fence\n- herbs by the kitchen door\n\nShall I add watering reminders?",
         "created_at":"2026-11-20T09:31:00+00:00","read_at":null,
         "session_id":"${Fixtures.SESSION_HOME}","session_title":"Plan the garden","anchor":{"message_id":42}}
        """.trimIndent()

    private val read =
        """
        {"id":"${Fixtures.NOTIFICATION_READ}","kind":"agent","channel":"sessions","title":"Train options",
         "body":"Two connections fit: the 07:12 with one change, or the 08:05 direct.",
         "created_at":"2026-11-19T17:12:00+00:00","read_at":"2026-11-19T18:00:00+00:00",
         "session_id":"${Fixtures.SESSION_RESEARCH}","session_title":"Compare train tickets","run_slug":"daily-trains"}
        """.trimIndent()

    private val todo =
        """
        {"id":"$NOTIFICATION_TODO","kind":"todo","channel":"todos","title":"Water the tomatoes",
         "body":"Due today.","created_at":"2026-11-20T08:00:00+00:00","read_at":null,
         "todo_id":"00000000-0000-4000-8000-0000000000f1","url":"/apps/todos/t/12"}
        """.trimIndent()

    private val report =
        """
        {"id":"$NOTIFICATION_REPORT","kind":"report","channel":"reports","title":"Weekly garden summary",
         "body":"A new report is ready.","created_at":"2026-11-18T07:00:00+00:00","read_at":null,
         "report_id":"${Fixtures.REPORT}","url":"/apps/reports/${Fixtures.REPORT}"}
        """.trimIndent()

    private const val COUNTS = """{"sessions":1,"todos":1,"reports":1}"""

    /** The kinds a guest has: the inbox's chips come from the ones with rows in it. */
    private val kinds =
        listOf(
            "sessions" to ("Sessions" to true),
            "todos" to ("Todos" to true),
            "reports" to ("Reports" to true),
            "alarm" to ("Alarm" to false),
        ).joinToString(",") { (id, labelAndFeed) ->
            """{"id":"$id","label":"${labelAndFeed.first}","help":"","everywhere_key":"notify_$id","in_feed":${labelAndFeed.second},"kinds":[]}"""
        }

    val routes: Map<String, String> =
        mapOf(
            "GET /api/notifications" to
                """{"unread":3,"unread_by_channel":$COUNTS,"has_more":false,"notifications":[$unread,$todo,$report,$read]}""",
            "GET /api/notifications/summary" to """{"unread":3,"unread_by_channel":$COUNTS}""",
            "GET /api/notifications/${Fixtures.NOTIFICATION_UNREAD}" to unread,
            "GET /api/notifications/${Fixtures.NOTIFICATION_READ}" to read,
            "GET /api/notifications/$NOTIFICATION_TODO" to todo,
            "GET /api/notifications/$NOTIFICATION_REPORT" to report,
            "POST /api/notifications/read" to """{"marked":1,"ids":["${Fixtures.NOTIFICATION_UNREAD}"]}""",
            "POST /api/notifications/unread" to """{"marked":1}""",
            "POST /api/presence" to "{}",
            "GET /api/settings" to """{"notification_kinds":[$kinds]}""",
        )

    val patterns: Map<String, String> = emptyMap()
}
