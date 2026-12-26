package com.frederikberg.pai.kit.fixtures

/**
 * The composer, drafts and starting a session. The app's drafts, sends and session types are answered by
 * [SessionsWorld]; these are the catalogues nothing writes to, and the answers for a store exercised alone.
 */
object ComposeFixtures {
    private const val EFFORTS = """["low","medium","high","xhigh","max"]"""

    /** A guest's catalogue: Claude, the Mistral plan's models in their own group, and the ultra-fast models by payer. */
    private val SESSION_MODELS =
        """{"models":[{"id":"opus","effort_levels":$EFFORTS,"label":"Opus","engine":"claude",""" +
            """"model_id":"claude-opus-5-6","version_label":"Opus 5.6","badge_label":"Opus","payer":"claude_plan",""" +
            """"payer_label":"Claude plan","payer_tag":null,"preview":false,"preview_note":null},""" +
            """{"id":"sonnet","effort_levels":$EFFORTS,"label":"Sonnet","engine":"claude",""" +
            """"model_id":"claude-sonnet-5-6","version_label":"Sonnet 5.6","badge_label":"Sonnet",""" +
            """"payer":"claude_plan",""" +
            """"payer_label":"Claude plan","payer_tag":null,"preview":false,"preview_note":null},""" +
            mistralEntry("large", "Mistral Large 4", """["low","medium","high"]""", preview = false) + "," +
            mistralEntry("flash", "Mistral 5 Flash (Preview)", """["off","high"]""", preview = true) + "]," +
            """"groups":[{"engine":"claude","label":"Claude","caption":"Claude plan"},""" +
            """{"engine":"vibe","label":"Mistral","caption":"Mistral plan"}],""" +
            """"mistral_offer":{"available":true,"reason":null,"until":null},""" +
            """"start":{"model":null,"thinking":null,"available":true,"note":null},""" +
            """"default_model":"opus","fast_default_model":"sonnet","fast_default_thinking":"low",""" +
            """"ultrafast":{"default_model":"google/gemini-3.5-flash-lite","default_thinking":"low",""" +
            """"groups":[{"payer":"api:google","label":"Google API"}],""" +
            """"models":[{"id":"google/gemini-3.5-flash-lite","provider":"google",""" +
            """"label":"Gemini Flash Lite","hint":"fast","effort_levels":["low","high"],""" +
            """"payer":"api:google","payer_label":"Google API","payer_tag":"GOO","vision":true,""" +
            """"preview":false,"preview_note":null}]}}"""

    private fun mistralEntry(
        alias: String,
        label: String,
        levels: String,
        preview: Boolean,
    ) = """{"id":"vibe:$alias","effort_levels":$levels,"label":"$label","engine":"vibe","needs_claude":false,""" +
        """"can_compact":true,"can_fork":false,"no_memory_ok":false,"billing":"mistral_plan",""" +
        """"session_types":["ns-waltraud","ns-familie"],"badge_label":"$label","payer":"mistral_plan",""" +
        """"payer_label":"Mistral plan","payer_tag":null,"preview":$preview,""" +
        """"preview_note":${if (preview) PREVIEW_NOTE else "null"}}"""

    private const val PREVIEW_NOTE =
        "\"Preview model: Mistral may use what you send to improve its models, whatever your privacy setting.\""

    val routes: Map<String, String> =
        mapOf(
            "GET /api/drafts" to
                """[{"key":"${Fixtures.SESSION_HOME}","text":"Frag bitte auch nach einem Zimmer mit Balkon",""" +
                """"version":3,""" +
                """"updated_at":"2026-11-20T09:31:00+00:00","attachments":[]}]""",
            "GET /api/session-types" to
                """[{"id":"ns-waltraud","name":"Waltraud","icon":"👤","sign":"app:sessions"},""" +
                """{"id":"ultrafast","name":"Ultra-fast","icon":"🐇","sign":"kind:ultrafast"}]""",
            "GET /api/session-models" to SESSION_MODELS,
            "GET /api/auth/claude" to """{"known":true,"logged_in":true,"health":"ok"}""",
            "GET /api/browse" to
                """{"path":"/home/guest","directories":["Behörden","Rezepte","Reisen"],"roots":["/home/guest"]}""",
            "GET /api/favorites" to """[{"path":"/home/guest/Rezepte","created_at":"2026-11-02T10:00:00+00:00"}]""",
            "POST /api/favorites" to """{"path":"/home/guest/Rezepte","created_at":"2026-11-02T10:00:00+00:00"}""",
            "DELETE /api/favorites" to """{"path":"/home/guest/Rezepte","removed":true}""",
            "GET /api/skills" to
                """{"skills":[{"name":"plan","description":"Etwas Schritt für Schritt planen"},""" +
                """{"name":"summarize","description":"Ein Dokument zusammenfassen"}]}""",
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
