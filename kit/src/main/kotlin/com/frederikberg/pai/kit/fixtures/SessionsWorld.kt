package com.frederikberg.pai.kit.fixtures

import kotlinx.serialization.json.JsonObject
import java.time.OffsetDateTime

/**
 * Sessions, their transcripts, drafts and sending. A write is remembered: a rename, a pin, a close, a
 * message and a new session show in the next read.
 */
internal class SessionsWorld(
    private val world: FixtureWorld,
) {
    private val time = world.time
    private val sessions: MutableMap<String, JsonObject> =
        if (world.empty) mutableMapOf() else sample().associateBy { it.str("id").orEmpty() }.toMutableMap()
    private val talks: MutableMap<String, MutableList<JsonObject>> =
        if (world.empty) {
            mutableMapOf()
        } else {
            SampleTalks.all(time).mapValues { it.value.toMutableList() }.toMutableMap()
        }
    private val drafts: MutableMap<String, JsonObject> =
        if (world.empty) {
            mutableMapOf()
        } else {
            mutableMapOf(
                Fixtures.SESSION_HOME to
                    draft(Fixtures.SESSION_HOME, "Frag bitte auch nach einem Zimmer mit Balkon", 3),
            )
        }
    private val sent = HashMap<String, JsonObject>()
    private var nextMessage = 9001
    private var nextSession = 1

    private fun row(
        id: String,
        title: String,
        displayState: String,
        daysAgo: Long,
        clock: String,
        state: String = "ready",
        type: String = "ns-$NAMESPACE",
        kind: String = "conversation",
        tokens: Int = 18_400,
        vararg extra: Pair<String, Any?>,
    ): JsonObject =
        obj(
            "id" to id,
            "session_type" to type,
            "status" to "active",
            "state" to state,
            "display_state" to displayState,
            "turn_state" to if (displayState == "working") "working" else "done",
            "title" to title,
            "title_locked" to false,
            "initial_message" to title,
            "session_tokens" to tokens,
            "model" to "opus",
            "live_model" to "claude-opus-5-6",
            "thinking" to "high",
            "created_at" to time.at(-daysAgo - 1, "08:00"),
            "updated_at" to time.past(-daysAgo, clock),
            "last_activity_at" to time.past(-daysAgo, clock),
            "working_dir" to "/home/guest",
            "namespace" to NAMESPACE,
            "kind" to kind,
            *extra,
        )

    private fun sample(): List<JsonObject> =
        listOf(
            row(
                Fixtures.SESSION_HOME,
                "Reise nach Südtirol planen",
                "working",
                0,
                "09:12",
                tokens = 84_300,
                extra = arrayOf("activity_counts" to obj("agents" to 1, "tasks" to 1)),
            ),
            row(
                Fixtures.SESSION_BLOCKED,
                "Fotos vom Sommerfest sortieren",
                "blocked",
                2,
                "15:04",
                state = "blocked",
                tokens = 22_500,
                extra =
                    arrayOf(
                        "pinned_at" to time.at(-8, "08:00"),
                        "blocker" to
                            obj(
                                "kind" to "permission_prompt",
                                "question" to "214 Fotos in Ordner nach Datum verschieben?",
                                "options" to
                                    listOf(
                                        obj("key" to "1", "label" to "Ja"),
                                        obj("key" to "2", "label" to "Ja, ab jetzt immer"),
                                        obj("key" to "3", "label" to "Nein, anders machen"),
                                    ),
                            ),
                    ),
            ),
            row(
                SessionsFixtures.SESSION_LETTER,
                "Widerspruch Grundsteuerbescheid",
                "done",
                3,
                "17:25",
                tokens = 31_700,
            ),
            row(
                SessionsFixtures.SESSION_MEALS,
                "Wochenessensplan und Einkaufsliste",
                "working",
                0,
                "08:02",
                tokens = 12_900,
            ),
            row(
                SessionsFixtures.SESSION_ERROR,
                "Jahresabrechnung der Stadtwerke prüfen",
                "error",
                5,
                "11:04",
                "attention",
                tokens = 9_800,
            ),
            row(
                SessionsFixtures.SESSION_ULTRAFAST,
                "Wie lange halten gekochte Eier?",
                "done",
                0,
                "07:32",
                type = "ultrafast",
                kind = "ultrafast",
                tokens = 900,
                extra = arrayOf("model" to "google/gemini-3.5-flash-lite", "live_model" to null, "thinking" to "low"),
            ),
            row(SessionsFixtures.SESSION_STARTING, "Geschenkidee für Frieda", "starting", 0, "09:20", "starting"),
            row(
                SessionsFixtures.SESSION_HIDDEN,
                "Alte Einkaufsliste",
                "done",
                9,
                "18:40",
                tokens = 2_100,
                extra = arrayOf("hidden_at" to time.at(-8, "19:00")),
            ),
            row(
                Fixtures.SESSION_CLOSED,
                "Omas Apfelkuchen",
                "closed",
                34,
                "10:03",
                state = "closed",
                tokens = 4_300,
                extra = arrayOf("closed_at" to time.at(-34, "11:00"), "close_reason" to "idle"),
            ),
            row(
                SessionsFixtures.SESSION_SCHEDULED,
                "Morgengruß",
                "done",
                0,
                "06:01",
                tokens = 6_100,
                extra =
                    arrayOf(
                        "task_id" to "morgengruss",
                    ),
            ),
            row(
                Fixtures.SESSION_SUBAGENT,
                "Unterkünfte bei Bozen vergleichen",
                "working",
                0,
                "09:05",
                kind = "subagent",
                extra =
                    arrayOf(
                        "parent_session_id" to Fixtures.SESSION_HOME,
                        "subagent_name" to "Unterkünfte-Recherche",
                        "subagent_type" to "researcher",
                        "subagent_description" to "Drei Häuser vergleichen",
                    ),
            ),
        )

    fun title(id: String): String? = sessions[id]?.str("title")

    fun sampleSearch(q: String): String =
        search(FixtureCall("GET", listOf("sessions", "search"), mapOf("q" to q), ByteArray(0), null)).toString()

    fun handle(call: FixtureCall): FixtureAnswer? {
        call.match("GET", "sessions")?.let { return answer(list(call)) }
        call.match("GET", "sessions/search")?.let { return answer(search(call)) }
        call.match("GET", "session/*")?.let { (id) -> return sessions[id]?.let(::answer) ?: notFound() }
        call.match("PATCH", "session/*")?.let { (id) -> return patch(id, call.body()) }
        call.match("DELETE", "session/*")?.let { (id) ->
            sessions.remove(id)
            talks.remove(id)
            return answer(obj("status" to "deleted"))
        }
        call.match("POST", "session/*/close")?.let { (id) -> return close(id, "closed") }
        call.match("POST", "session/*/compact-and-close")?.let { (id) -> return close(id, "started") }
        call.match("POST", "session/*/resume")?.let { (id) ->
            update(id, "state" to "ready", "display_state" to "done", "closed_at" to null, "close_reason" to null)
            return answer(obj("status" to "resumed", "session" to sessions[id]))
        }
        call.match("POST", "session/*/cancel")?.let { (id) ->
            update(id, "display_state" to "done", "turn_state" to "done")
            talks[id]?.add(entry(id, "system", "subtype" to "interrupt", "content" to "[Request interrupted by user]"))
            return answer(obj("status" to "cancelled"))
        }
        call.match("POST", "session/*/blocker/answer")?.let { (id) ->
            update(
                id,
                "blocker" to null,
                "state" to "ready",
                "display_state" to "working",
                "updated_at" to time.now(),
            )
            return answer(obj("status" to "ok"))
        }
        call.match("POST", "session/*/model")?.let { (id) ->
            val body = call.body()
            val model = body.str("model") ?: "opus"
            update(id, "model" to model, "thinking" to (body.str("thinking") ?: sessions[id]?.str("thinking")))
            return answer(obj("model" to model, "applied" to "now"))
        }
        call.match("GET", "session/*/messages")?.let { (id) -> return answer(page(id, call)) }
        call.match("GET", "session/*/messages/find")?.let { (id) ->
            return answer(find(id, call.query("q"), call.query("kind")))
        }
        call.match("PUT", "session/*/read-position")?.let { (id) ->
            val body = call.body()
            update(
                id,
                "read_position_message_id" to body["message_id"],
                "read_position_offset_px" to body["offset_px"],
                "read_position_at_bottom" to body["at_bottom"],
                "read_position_saved_at" to time.now(),
            )
            return answer(obj("saved_at" to time.now()))
        }
        call.match("GET", "session/*/attachment")?.let { return file(call.query("path").orEmpty()) }
        call.match("POST", "messages")?.let { return send(call.form(), null) }
        call.match("POST", "session/*/message")?.let { (id) -> return send(call.form(), id) }
        return drafts(call) ?: newSessionChoices(call)
    }

    private fun newSessionChoices(call: FixtureCall): FixtureAnswer? {
        call.match("GET", "session-types")?.let {
            return answer(
                listOf(
                    obj("id" to "ns-$NAMESPACE", "name" to "Waltraud", "icon" to "🏠"),
                    obj("id" to "ns-familie", "name" to "Familie", "icon" to "👪", "shared" to true),
                    obj("id" to "ultrafast", "name" to "Ultra-fast", "icon" to "🚀"),
                ),
            )
        }
        return null
    }

    private fun drafts(call: FixtureCall): FixtureAnswer? {
        call.match("GET", "drafts")?.let { return answer(drafts.values.toList()) }
        call.match("PUT", "drafts/*")?.let { (key) ->
            val body = call.body()
            val previous = drafts[key]?.str("text").orEmpty()
            val version = (drafts[key]?.int("version") ?: 0) + 1
            drafts[key] = draft(key, body.str("text").orEmpty(), version)
            return answer(obj("key" to key, "version" to version, "previous_text" to previous))
        }
        call.match("DELETE", "drafts/*")?.let { (key) ->
            val old = drafts.remove(key)
            return answer(obj("key" to key, "version" to null, "previous_text" to old?.str("text").orEmpty()))
        }
        return null
    }

    private fun draft(
        key: String,
        text: String,
        version: Int,
    ) = obj(
        "key" to key,
        "text" to text,
        "version" to version,
        "updated_at" to time.now(),
        "attachments" to emptyList<Any>(),
    )

    private fun list(call: FixtureCall): List<JsonObject> {
        val parent = call.query("parent")
        val listed = call.query("kind") == "listed"
        val q = call.query("q")
        return sessions.values
            .filter { parent == null || it.str("parent_session_id") == parent }
            .filter { inWindow(it, call) }
            .filter { !listed || parent != null || it.str("kind") != "subagent" }
            .filter { call.query("kind") != "subagent" || it.str("kind") == "subagent" }
            .filter {
                q.isNullOrBlank() || q == it.str("id") || it.str("title").orEmpty().contains(q, ignoreCase = true)
            }.sortedByDescending { it.str("last_activity_at") }
    }

    /** Whether the session was last active in the days the request asks for. */
    private fun inWindow(
        session: JsonObject,
        call: FixtureCall,
    ): Boolean {
        fun moment(text: String?) = text?.let { OffsetDateTime.parse(it).toInstant() }
        val at = moment(session.str("last_activity_at")) ?: return true
        val since = moment(call.query("active_since"))
        val until = moment(call.query("active_until"))
        return (since == null || at >= since) && (until == null || at < until)
    }

    private fun search(call: FixtureCall): kotlinx.serialization.json.JsonArray {
        val q = call.query("q").orEmpty()
        val hits =
            sessions.values
                .filter { it.str("kind") != "subagent" && inWindow(it, call) }
                .mapNotNull { session ->
                    val inTitle = session.str("title").orEmpty().contains(q, ignoreCase = true)
                    val inTalk =
                        talks[session.str("id")].orEmpty().any {
                            it.str("content").orEmpty().contains(q, ignoreCase = true)
                        }
                    if (!inTitle && !inTalk) null else session.with("score" to 0.7, "tier" to if (inTitle) 1 else 2)
                }.sortedBy { it.int("tier") }
        return kotlinx.serialization.json.JsonArray(hits)
    }

    private fun patch(
        id: String,
        body: JsonObject,
    ): FixtureAnswer {
        if (id !in sessions) return notFound()
        body.str("title")?.let { update(id, "title" to it, "title_locked" to true) }
        body.flag("title_locked")?.let { update(id, "title_locked" to it) }
        body.flag("pinned")?.let { update(id, "pinned_at" to if (it) time.now() else null, "hidden_at" to null) }
        body.flag("hidden")?.let { hide ->
            update(id, "hidden_at" to if (hide) time.now() else null)
            if (hide) update(id, "pinned_at" to null)
        }
        body.flag("images_as_text")?.let { update(id, "images_as_text" to it) }
        return answer(sessions.getValue(id))
    }

    private fun close(
        id: String,
        status: String,
    ): FixtureAnswer {
        update(
            id,
            "state" to "closed",
            "display_state" to "closed",
            "blocker" to null,
            "activity_counts" to null,
            "closed_at" to time.now(),
            "close_reason" to "user",
        )
        return answer(obj("status" to status))
    }

    private fun update(
        id: String,
        vararg fields: Pair<String, Any?>,
    ) {
        sessions[id]?.let { sessions[id] = it.with(*fields) }
    }

    private fun entry(
        session: String,
        type: String,
        vararg fields: Pair<String, Any?>,
    ): JsonObject {
        // Ids only have to rise within a session, above the sample ones.
        val id = maxOf(nextMessage, (talks[session]?.lastOrNull()?.int("id") ?: 0) + 1)
        nextMessage = id + 1
        return obj("id" to id, "session_id" to session, "type" to type, "timestamp" to time.now(), *fields)
    }

    private fun send(
        form: Map<String, List<String>>,
        into: String?,
    ): FixtureAnswer {
        val clientId = form["client_message_id"]?.firstOrNull().orEmpty()
        sent[clientId]?.let { return answer(it.with("duplicate" to true)) }
        val text = form["message"]?.firstOrNull().orEmpty()
        val id =
            into ?: form["session_id"]?.firstOrNull() ?: newSession(text, form["session_type"]?.firstOrNull())
        if (id !in sessions) return notFound()
        val files = form["files"].orEmpty().map { "/home/guest/.claude/attachments/new/$it" }
        val entered = entry(id, "user", "content" to (listOf(text) + files).joinToString("\n\n"))
        val message = entered.with("outbox_id" to entered.int("id"))
        talks.getOrPut(id) { mutableListOf() } += message
        val state = sessions.getValue(id).str("display_state")
        update(
            id,
            "last_activity_at" to time.now(),
            "updated_at" to time.now(),
            "state" to "ready",
            "display_state" to if (state == "blocked") state else "working",
        )
        drafts.remove(id)
        val result =
            obj(
                "session_id" to id,
                "message_id" to message.int("id"),
                "duplicate" to false,
                "draft_version" to 4,
            )
        if (clientId.isNotEmpty()) sent[clientId] = result
        return answer(result)
    }

    private fun newSession(
        text: String,
        type: String?,
    ): String {
        val id = uuid(0x5e, nextSession++)
        val ultrafast = type == "ultrafast"
        sessions[id] =
            row(
                id,
                text
                    .lineSequence()
                    .firstOrNull()
                    .orEmpty()
                    .take(60)
                    .ifEmpty { "New session" },
                "working",
                0,
                "09:00",
                type = type ?: "ns-$NAMESPACE",
                kind = if (ultrafast) "ultrafast" else "conversation",
                tokens = 0,
            ).with("last_activity_at" to time.now(), "created_at" to time.now())
        return id
    }

    private fun page(
        id: String,
        call: FixtureCall,
    ): List<JsonObject> {
        val all = talks[id].orEmpty()
        val limit = call.query("limit")?.toIntOrNull() ?: all.size.coerceAtLeast(1)

        fun number(entry: JsonObject) = entry.int("id") ?: 0
        val after = call.query("after_id")?.toIntOrNull()
        val before = call.query("before_id")?.toIntOrNull()
        val around = call.query("around_id")?.toIntOrNull()
        return when {
            after != null -> all.filter { number(it) > after }.take(limit)
            before != null -> all.filter { number(it) < before }.takeLast(limit)
            around != null -> {
                val at = all.indexOfFirst { number(it) >= around }.coerceAtLeast(0)
                all.drop((at - limit / 2).coerceAtLeast(0)).take(limit)
            }
            else -> all.takeLast(limit)
        }
    }

    private fun find(
        id: String,
        q: String?,
        kind: String?,
    ): JsonObject {
        val all = talks[id].orEmpty()
        val found =
            all.filter {
                (kind == null || it.str("type") == kind || it.str("subtype") == kind) &&
                    (q.isNullOrBlank() || it.str("content").orEmpty().contains(q, ignoreCase = true))
            }
        return obj(
            "message_ids" to found.map { it.int("id") },
            "total" to found.size,
            "as_of_id" to (all.lastOrNull()?.int("id") ?: 0),
            "capped" to false,
        )
    }

    private fun file(path: String): FixtureAnswer {
        val name = path.substringAfterLast('/')
        return when (name.substringAfterLast('.').lowercase()) {
            "pdf" -> binary(FixtureFiles.pdf(name.removeSuffix(".pdf")), "application/pdf", name)
            "csv" ->
                binary(
                    "Posten;Euro\nBahnfahrt;130,20\nHotel;1.190,00\nKurtaxe;25,20\n".toByteArray(),
                    "text/csv",
                    name,
                )
            "png", "jpg", "jpeg" -> binary(FixtureFiles.picture(), "image/png", name)
            "md" -> binary("# Packliste\n\n- Regenjacken\n- Wanderschuhe\n".toByteArray(), "text/markdown", name)
            else -> refusal(404, "File not found")
        }
    }

    private fun notFound() = refusal(404, "Session not found")

    private companion object {
        const val NAMESPACE = "waltraud"
    }
}
