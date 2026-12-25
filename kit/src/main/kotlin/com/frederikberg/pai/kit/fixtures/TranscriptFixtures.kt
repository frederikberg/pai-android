package com.frederikberg.pai.kit.fixtures

import kotlinx.serialization.json.JsonObject

/**
 * The conversations of the sample guest, each a list of transcript entries. The one about the trip
 * ([Fixtures.SESSION_HOME]) holds every kind of row the screen draws.
 */
object TranscriptFixtures {
    /** The reply that carries the decision block. */
    const val DECISION_MESSAGE = 190

    private val pinnedPage: String by lazy {
        FixtureWorld.pinned.read("session/${Fixtures.SESSION_HOME}/messages")
    }

    /** The message ids the trip conversation holds, for tests that walk it. */
    val messageIds: List<Long> by lazy {
        SampleTalks.trip(FixtureWorld.pinned.time).map { it.str("id").orEmpty().toLong() }
    }

    val routes: Map<String, String> = emptyMap()

    val patterns: Map<String, String> by lazy {
        mapOf(
            "GET /api/session/{id}/messages" to pinnedPage,
            "GET /api/session/{id}/messages/find" to
                """{"message_ids":[103,109,115],"total":3,"as_of_id":190,"capped":false}""",
            "PUT /api/session/{id}/read-position" to """{"saved_at":"2026-11-20T10:00:00+00:00"}""",
        )
    }
}

/** Builds one conversation's entries: ids count up, times move on by a minute or what is asked. */
internal class TalkBuilder(
    private val time: FixtureTime,
    private val session: String,
    firstId: Int,
    private var daysAgo: Long,
    private var minuteOfDay: Int,
) {
    val entries = mutableListOf<JsonObject>()
    private var id = firstId
    private var call = 0

    fun pause(
        minutes: Int,
        days: Long = 0,
    ) {
        daysAgo -= days
        minuteOfDay += minutes
    }

    private fun add(
        type: String,
        vararg fields: Pair<String, Any?>,
        atId: Int? = null,
    ) {
        val number = atId ?: id
        id = number + 1
        minuteOfDay += 1
        val at = time.past(-daysAgo, "%02d:%02d".format((minuteOfDay / 60) % 24, minuteOfDay % 60))
        entries +=
            obj("id" to number, "session_id" to session, "type" to type, "timestamp" to at, "created_at" to at, *fields)
    }

    fun me(
        text: String,
        vararg attachments: String,
    ) = add(
        "user",
        "content" to
            listOf(text.trimIndent(), attachments.joinToString(" ")).filter { it.isNotEmpty() }.joinToString("\n\n"),
    )

    fun reply(
        text: String,
        thinking: String? = null,
        atId: Int? = null,
    ) = add(
        "assistant",
        // A backslash at the end of a line wraps the sample's source, not the reply.
        "content" to text.trimIndent().replace("\\\n", ""),
        "thinking" to thinking?.trimIndent(),
        "tokens" to obj("input_tokens" to 12_400, "output_tokens" to 640),
        atId = atId,
    )

    /** A turn that only thinks and calls tools; answers the ids its results name. */
    fun tools(
        thinking: String? = null,
        vararg calls: Pair<String, JsonObject>,
    ): List<String> {
        val ids = calls.map { "toolu_${session.takeLast(2)}_${++call}" }
        add(
            "assistant",
            "thinking" to thinking?.trimIndent(),
            "tool_calls" to
                calls.mapIndexed { index, (name, input) -> obj("id" to ids[index], "name" to name, "input" to input) },
        )
        return ids
    }

    fun result(
        useId: String,
        tool: String,
        content: String,
        error: Boolean = false,
        diff: JsonObject? = null,
        marker: String? = null,
    ) = add(
        "tool_result",
        "notification_marker" to marker,
        "tool_result" to
            obj(
                "tool_use_id" to useId,
                "tool_name" to tool,
                "content" to content.trimIndent(),
                "is_error" to error,
                "bash_edit_diff" to diff,
            ),
    )

    fun system(
        subtype: String,
        content: String = "",
        vararg extra: Pair<String, Any?>,
    ) = add("system", "subtype" to subtype, "content" to content, *extra)

    fun userAs(
        subtype: String,
        content: String,
        vararg extra: Pair<String, Any?>,
    ) = add("user", "subtype" to subtype, "content" to content, *extra)
}
