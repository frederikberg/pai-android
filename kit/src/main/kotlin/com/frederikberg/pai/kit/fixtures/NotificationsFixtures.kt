package com.frederikberg.pai.kit.fixtures

/** The notification feed and push. */
object NotificationsFixtures {
    private val unread =
        """
        {"id":"${Fixtures.NOTIFICATION_UNREAD}","kind":"agent","title":"Garden plan ready",
         "body":"I drafted the **planting order** for the raised beds:\n\n- tomatoes after the last frost\n- beans along the fence\n- herbs by the kitchen door\n\nShall I add watering reminders?",
         "created_at":"2026-11-20T09:31:00+00:00","read_at":null,
         "session_id":"${Fixtures.SESSION_HOME}","session_title":"Plan the garden","anchor":{"message_id":42}}
        """.trimIndent()

    private val read =
        """
        {"id":"${Fixtures.NOTIFICATION_READ}","kind":"agent","title":"Train options",
         "body":"Two connections fit: the 07:12 with one change, or the 08:05 direct.",
         "created_at":"2026-11-19T17:12:00+00:00","read_at":"2026-11-19T18:00:00+00:00",
         "session_id":"${Fixtures.SESSION_RESEARCH}","session_title":"Compare train tickets","run_slug":"daily-trains"}
        """.trimIndent()

    val routes: Map<String, String> =
        mapOf(
            "GET /api/notifications" to """{"unread":1,"has_more":false,"notifications":[$unread,$read]}""",
            "GET /api/notifications/summary" to """{"unread":1}""",
            "GET /api/notifications/${Fixtures.NOTIFICATION_UNREAD}" to unread,
            "GET /api/notifications/${Fixtures.NOTIFICATION_READ}" to read,
            "POST /api/notifications/read" to """{"marked":1}""",
            "POST /api/notifications/unread" to """{"marked":1}""",
            "POST /api/presence" to "{}",
            "GET /api/push/vapid-key" to """{"key":"BFixtureVapidPublicKey"}""",
            "POST /api/push/vapid-key" to """{"key":"BFixtureVapidPublicKey"}""",
            "GET /api/push/subscriptions" to "[]",
            "POST /api/push/test" to """{"delivered":0,"failed":0,"removed":0}""",
        )

    val patterns: Map<String, String> = emptyMap()
}
