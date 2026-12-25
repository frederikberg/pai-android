package com.frederikberg.pai.kit.fixtures

/** The notification feed: one row of each kind a guest gets, some unread. */
object NotificationsFixtures {
    const val NOTIFICATION_TODO = "00000000-0000-4000-8000-0000000000b3"
    const val NOTIFICATION_REPORT = "00000000-0000-4000-8000-0000000000b4"
    const val NOTIFICATION_REMINDER = "00000000-0000-4000-8000-0000000000b5"
    const val NOTIFICATION_SCHEDULED = "00000000-0000-4000-8000-0000000000b6"

    val routes: Map<String, String> by lazy {
        val world = FixtureWorld.pinned
        val rows =
            listOf(
                Fixtures.NOTIFICATION_UNREAD,
                Fixtures.NOTIFICATION_READ,
                NOTIFICATION_TODO,
                NOTIFICATION_REPORT,
                NOTIFICATION_REMINDER,
                NOTIFICATION_SCHEDULED,
            )
        rows.associate { "GET /api/notifications/$it" to world.read("notifications/$it") } +
            mapOf(
                "GET /api/notifications" to world.read("notifications"),
                "GET /api/notifications/summary" to world.read("notifications/summary"),
                "POST /api/notifications/read" to """{"marked":1,"ids":["${Fixtures.NOTIFICATION_UNREAD}"]}""",
                "POST /api/notifications/unread" to """{"marked":1}""",
                "POST /api/presence" to "{}",
                "GET /api/settings" to world.read("settings"),
            )
    }

    val patterns: Map<String, String> = emptyMap()
}
