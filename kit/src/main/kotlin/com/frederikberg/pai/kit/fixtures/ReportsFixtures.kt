package com.frederikberg.pai.kit.fixtures

/** The Reports app. */
object ReportsFixtures {
    internal const val PAI_REPORT = "00000000-0000-4000-8000-0000000000d2"
    internal const val READ_REPORT = "00000000-0000-4000-8000-0000000000d3"
    internal const val ARCHIVED_REPORT = "00000000-0000-4000-8000-0000000000d4"

    val routes: Map<String, String> by lazy {
        val world = FixtureWorld.pinned
        mapOf(
            "GET /api/dynamic-reports" to world.read("dynamic-reports"),
            "POST /api/dynamic-reports/read-all" to """{"marked":2}""",
        ) +
            listOf(Fixtures.REPORT, PAI_REPORT, READ_REPORT).flatMap { id ->
                listOf(
                    "GET /api/dynamic-reports/$id" to world.read("dynamic-reports/$id"),
                    "GET /api/dynamic-reports/$id/page" to world.read("dynamic-reports/$id/page"),
                )
            }
    }

    val patterns: Map<String, String> by lazy {
        val world = FixtureWorld.pinned
        val first = world.reports.sample(Fixtures.REPORT)
        val read = world.reports.sample(READ_REPORT)
        mapOf(
            "POST /api/dynamic-reports/{id}/viewed" to """{"recorded":true}""",
            "PUT /api/dynamic-reports/{id}/items/{key}" to """{"item":${world.reports.sampleItem("topic-1")}}""",
            "POST /api/dynamic-reports/{id}/read" to """{"report":$first}""",
            "POST /api/dynamic-reports/{id}/unread" to """{"report":$read}""",
            "POST /api/dynamic-reports/{id}/archive" to """{"report":$read}""",
            "POST /api/dynamic-reports/{id}/unarchive" to """{"report":$read}""",
            "POST /api/dynamic-reports/{id}/transfer" to """{"report":$first}""",
        )
    }
}
