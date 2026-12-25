package com.frederikberg.pai.kit.fixtures

/** The Alarm and Weather apps. */
object PlacesFixtures {
    const val ALARM_MORNING = "00000000-0000-4000-8000-0000000000f1"

    val routes: Map<String, String> by lazy {
        val world = FixtureWorld.pinned
        mapOf(
            "GET /api/alarm" to world.read("alarm"),
            "POST /api/alarm" to
                """{"id":"$ALARM_MORNING","name":"Aufstehen","fire_at":"2026-11-21T05:30:00+00:00",
                   "created_at":"2026-11-20T07:00:00+00:00","source":"android"}""",
            "POST /api/alarm/dismiss" to "{}",
            "GET /api/location" to world.read("location"),
            "GET /api/weather" to world.read("weather"),
            "POST /api/location/points" to
                """{"stored":0,"merged":1,"rejected":0,"history":false,"places_version":null}""",
        )
    }

    val patterns: Map<String, String> =
        mapOf(
            "DELETE /api/alarm/{id}" to "{}",
        )
}
