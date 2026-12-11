package com.frederikberg.pai.kit.fixtures

/** The notification feed and push. */
object NotificationsFixtures {
    val routes: Map<String, String> =
        mapOf(
            "GET /api/notifications/summary" to """{"unread":2}""",
        )

    val patterns: Map<String, String> = emptyMap()
}
