package com.frederikberg.pai.kit.fixtures

/** The Reports app. */
object ReportsFixtures {
    private const val PAI_REPORT = "00000000-0000-4000-8000-0000000000d2"
    private const val READ_REPORT = "00000000-0000-4000-8000-0000000000d3"

    private fun report(
        id: String,
        title: String,
        kind: String,
        unread: Boolean,
        summary: String,
        decisions: Int = 0,
        acts: Int = 0,
        family: String? = null,
        sessionTitle: String? = null,
        createdAt: String,
    ) = """
        {"id":"$id","title":"$title","session_id":${sessionTitle?.let { "\"${Fixtures.SESSION_HOME}\"" } ?: "null"},
         "session_title":${sessionTitle?.let { "\"$it\"" } ?: "null"},
         "owner":{"kind":"${if (sessionTitle != null) "session" else "none"}",
                  "session_id":${sessionTitle?.let { "\"${Fixtures.SESSION_HOME}\"" } ?: "null"},
                  "session_title":${sessionTitle?.let { "\"$it\"" } ?: "null"},
                  "session_state":${sessionTitle?.let { "\"ready\"" } ?: "null"},"task_name":null,
                  "last_activity_at":null},
         "writer_session_id":null,"writer_session_title":null,"archived":false,"namespace":null,
         "url":"https://pai.example.com/apps/reports/$id","decisions":{"answered":0,"total":$decisions},
         "created_at":"$createdAt","updated_at":"$createdAt","kind":"$kind","format":"content",
         "slug":${family?.let { "\"$it-weekly\"" } ?: "null"},"family":${family?.let { "\"$it\"" } ?: "null"},
         "summary":"$summary","version":1,"unread":$unread,"read_at":null,"read_minutes":4,
         "open_items":{"decisions":$decisions,"acts":$acts}}
        """.trimIndent()

    private val reports =
        listOf(
            report(
                Fixtures.REPORT,
                "Tomato bed layout",
                "session",
                unread = true,
                summary = "Three layouts compared for the south bed.",
                decisions = 2,
                acts = 1,
                sessionTitle = "Plan the garden",
                createdAt = "2026-11-20T09:00:00+00:00",
            ),
            report(
                PAI_REPORT,
                "Weekly energy review",
                "pai",
                unread = true,
                summary = "Consumption fell by a tenth.",
                family = "energy",
                createdAt = "2026-11-19T07:00:00+00:00",
            ),
            report(
                READ_REPORT,
                "Compost options",
                "session",
                unread = false,
                summary = "Bins, tumblers and a trench.",
                sessionTitle = "Plan the garden",
                createdAt = "2026-11-18T16:30:00+00:00",
            ),
        )

    private val facets =
        """{"unread":2,"archived":0,"kinds":{"session":2,"pai":1},"families":[{"family":"energy","total":1,"unread":1}]}"""

    val routes: Map<String, String> =
        mapOf(
            "GET /api/dynamic-reports" to """{"reports":[${reports.joinToString(",")}],"facets":$facets}""",
            "POST /api/dynamic-reports/read-all" to """{"marked":2}""",
        )

    val patterns: Map<String, String> =
        mapOf(
            "POST /api/dynamic-reports/{id}/read" to """{"report":${reports[0]}}""",
            "POST /api/dynamic-reports/{id}/unread" to """{"report":${reports[2]}}""",
            "POST /api/dynamic-reports/{id}/archive" to """{"report":${reports[2]}}""",
            "POST /api/dynamic-reports/{id}/unarchive" to """{"report":${reports[2]}}""",
            "POST /api/dynamic-reports/{id}/transfer" to """{"report":${reports[0]}}""",
        )
}
