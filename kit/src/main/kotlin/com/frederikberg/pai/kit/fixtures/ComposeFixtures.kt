package com.frederikberg.pai.kit.fixtures

/** The composer, drafts and starting a session. */
object ComposeFixtures {
    private const val EFFORTS = """["low","medium","high","xhigh","max"]"""

    val routes: Map<String, String> =
        mapOf(
            "GET /api/drafts" to
                """[{"key":"${Fixtures.SESSION_HOME}","text":"Also check which beds get the morning sun",""" +
                """"version":3,""" +
                """"updated_at":"2026-11-20T09:31:00+00:00","attachments":[]}]""",
            "GET /api/session-types" to
                """[{"id":"home","name":"Home","icon":"home"},{"id":"fast","name":"Fast","icon":"bolt"},""" +
                """{"id":"custom","name":"Custom","icon":"folder"}]""",
            "GET /api/session-models" to
                """{"models":[{"id":"opus","effort_levels":$EFFORTS,"label":"Opus","engine":"claude",""" +
                """"model_id":"claude-opus-5-6","version_label":"Opus 5.6"},""" +
                """{"id":"sonnet","effort_levels":$EFFORTS,"label":"Sonnet","engine":"claude",""" +
                """"model_id":"claude-sonnet-5-6","version_label":"Sonnet 5.6"}],""" +
                """"default_model":"opus","fast_default_model":"sonnet","fast_default_thinking":"low",""" +
                """"ultrafast":{"default_model":"a/b","default_thinking":"low","models":[]}}""",
            "GET /api/auth/claude" to """{"known":true,"logged_in":true,"health":"ok"}""",
            "GET /api/browse" to
                """{"path":"/home/guest","directories":["garden","taxes","trips"],"roots":["/home/guest"]}""",
            "GET /api/favorites" to """[{"path":"/home/guest/garden","created_at":"2026-11-02T10:00:00+00:00"}]""",
            "POST /api/favorites" to """{"path":"/home/guest/garden","created_at":"2026-11-02T10:00:00+00:00"}""",
            "DELETE /api/favorites" to """{"path":"/home/guest/garden","removed":true}""",
            "GET /api/skills" to
                """{"skills":[{"name":"plan","description":"Plan a piece of work"},""" +
                """{"name":"summarize","description":"Summarize a document"}]}""",
            "POST /api/messages" to
                """{"session_id":"${Fixtures.SESSION_HOME}","message_id":9001,"duplicate":false,"draft_version":4}""",
        )

    val patterns: Map<String, String> =
        mapOf(
            "PUT /api/drafts/{key}" to """{"key":"fixture","version":4,"previous_text":""}""",
            "POST /api/drafts/{key}/attachments" to
                """{"id":"fixture-upload","filename":"photo.jpg","path":"/tmp/photo.jpg","size":1024,""" +
                """"content_type":"image/jpeg","state":"stored","created_at":"2026-11-20T09:32:00+00:00"}""",
            "POST /api/session/{id}/send-now" to """{"status":"nothing_queued"}""",
            "POST /api/session/{id}/model" to """{"model":"sonnet","applied":"now"}""",
            "POST /api/session/{id}/background" to """{"status":"nothing_running"}""",
            "POST /api/session/{id}/withdraw-pending" to
                """{"withdrawn":[],"withdrawn_client_ids":[],"delivered_client_ids":[],""" +
                """"already_delivered":[],"unresolved":[],"draft_version":5}""",
        )
}
