package com.frederikberg.pai.kit.fixtures

/** A person's settings, sign-ins and usage. */
object SettingsFixtures {
    val routes: Map<String, String> =
        mapOf(
            "GET /api/usage" to
                """{"five_hour":{"utilization":23.0,"resets_at":"2026-11-20T14:00:00+00:00"},
                   "seven_day":{"utilization":41.0,"resets_at":"2026-11-25T09:00:00+00:00"}}""",
        )

    val patterns: Map<String, String> = emptyMap()
}
