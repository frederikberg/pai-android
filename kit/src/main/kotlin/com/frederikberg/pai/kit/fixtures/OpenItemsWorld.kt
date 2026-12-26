package com.frederikberg.pai.kit.fixtures

import kotlinx.serialization.json.JsonObject

/** The questions and suggestions agents left open; picks and dismissals are remembered. */
internal class OpenItemsWorld(
    private val world: FixtureWorld,
) {
    private val time = world.time
    private val items: MutableMap<String, JsonObject> =
        if (world.empty) mutableMapOf() else sample().associateBy { it.str("id").orEmpty() }.toMutableMap()

    private fun owner(
        session: String,
        title: String,
    ) = obj(
        "kind" to "session",
        "session_id" to session,
        "session_title" to title,
        "session_state" to "ready",
        "task_name" to null,
        "last_activity_at" to time.at(0, "09:12"),
    )

    private fun item(
        id: String,
        kind: String,
        number: Int,
        title: String,
        options: List<String>,
        recommendation: String = "",
        context: String = "",
        blocks: Boolean = false,
        session: String = Fixtures.SESSION_HOME,
        sessionTitle: String = "Reise nach Südtirol planen",
        message: Int? = null,
        position: Int? = null,
    ) = obj(
        "id" to id,
        "kind" to kind,
        "label" to (if (kind == "decision") "D" else "S") + number,
        "number" to number,
        "title" to title,
        "context" to context,
        "recommendation" to recommendation,
        "options" to options,
        "blocks" to blocks,
        "state" to "open",
        "answer" to null,
        "pick" to null,
        "picked_at" to null,
        "todo_id" to null,
        "owner" to owner(session, sessionTitle),
        "report" to null,
        "report_key" to null,
        "moved_to" to null,
        "message_id" to message,
        "message_position" to position,
        "created_at" to time.at(0, "09:12"),
        "updated_at" to time.at(0, "09:12"),
        "resolved_at" to null,
    )

    private fun sample(): List<JsonObject> =
        listOf(
            item(
                Fixtures.OPEN_ITEM,
                "decision",
                1,
                "Welche Verbindung soll ich vormerken?",
                listOf("ICE 583 um 07:28", "ICE 685 um 09:28", "Nachtzug"),
                recommendation = "ICE 583 um 07:28",
                context = "Ein Umstieg in München mit 45 Minuten, der Sparpreis gilt noch diese Woche.",
                blocks = true,
                message = TranscriptFixtures.DECISION_MESSAGE,
                position = 0,
            ),
            item(
                OpenItemsFixtures.SUGGESTION_ID,
                "act",
                1,
                "Zwei Fensterplätze reservieren",
                listOf("Do it"),
                context = "10,40 € für beide zusammen.",
                message = TranscriptFixtures.DECISION_MESSAGE,
                position = 1,
            ),
            item(
                uuid(0xc0, 3),
                "decision",
                2,
                "Soll ich die Frist auch in den Familienkalender eintragen?",
                listOf("Ja", "Nein"),
                recommendation = "Ja",
                session = SessionsFixtures.SESSION_LETTER,
                sessionTitle = "Widerspruch Grundsteuerbescheid",
            ),
        )

    private fun open() = items.values.filter { it.str("state") == "open" }

    private fun counts(of: List<JsonObject>) =
        obj("decisions" to of.count { it.str("kind") == "decision" }, "acts" to of.count { it.str("kind") == "act" })

    fun sampleItem(
        id: String,
        pick: String? = null,
    ): String = obj("item" to items[id]?.with("pick" to pick)).toString()

    fun byId(id: String): JsonObject? = items[id]

    fun handle(call: FixtureCall): FixtureAnswer? {
        call.match("GET", "open-items")?.let {
            val owner = call.query("owner")
            val found =
                (if (call.query("state") == "all") items.values.toList() else open())
                    .filter { owner == null || it.objectAt("owner")?.str("session_id") == owner }
            return answer(obj("items" to found, "counts" to counts(found.filter { it.str("state") == "open" })))
        }
        call.match("PUT", "open-items/*/pick")?.let { (id) ->
            val pick = call.body().str("pick")
            return change(id, "pick" to pick, "picked_at" to pick?.let { time.now() })
        }
        call.match("POST", "open-items/*/dismiss")?.let { (id) ->
            return change(id, "state" to "dismissed", "resolved_at" to time.now())
        }
        call.match("POST", "open-items/*/reopen")?.let { (id) ->
            return change(id, "state" to "open", "resolved_at" to null)
        }
        call.match("POST", "open-items/*/todo")?.let { (id) ->
            val title = items[id]?.str("title") ?: return refusal(404, "Not found")
            val todo = world.todos.addFromItem(title)
            return change(id, "state" to "todo", "todo_id" to todo, "resolved_at" to time.now())
        }
        call.match("POST", "open-items/*/transfer")?.let { (id) ->
            val to = call.body().objectAt("to")
            val session = to?.str("session_id")
            val next =
                when {
                    session != null -> owner(session, world.sessions.title(session).orEmpty())
                    else ->
                        obj(
                            "kind" to if (to?.flag("new") == true) "new" else "none",
                            "session_id" to null,
                            "session_title" to null,
                            "session_state" to null,
                            "task_name" to null,
                            "last_activity_at" to null,
                        )
                }
            return change(id, "owner" to next)
        }
        return null
    }

    private fun change(
        id: String,
        vararg fields: Pair<String, Any?>,
    ): FixtureAnswer {
        val item = items[id] ?: return refusal(404, "Not found")
        val changed = item.with(*fields)
        items[id] = changed
        return answer(obj("item" to changed))
    }
}
