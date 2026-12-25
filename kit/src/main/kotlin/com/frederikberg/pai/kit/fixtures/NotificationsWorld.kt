package com.frederikberg.pai.kit.fixtures

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The feed of a run; marking read and unread changes the rows and the counts together. */
internal class NotificationsWorld(
    private val world: FixtureWorld,
) {
    private val time = world.time
    private var rows: List<JsonObject> = if (world.empty) emptyList() else sample()

    private fun row(
        id: String,
        kind: String,
        channel: String,
        title: String,
        body: String,
        createdAt: String,
        read: Boolean = false,
        vararg extra: Pair<String, Any?>,
    ) = obj(
        "id" to id,
        "kind" to kind,
        "channel" to channel,
        "title" to title,
        "body" to body,
        "created_at" to createdAt,
        "read_at" to if (read) createdAt else null,
        *extra,
    )

    private fun session(
        id: String,
        title: String,
        message: Int? = null,
    ) = arrayOf<Pair<String, Any?>>(
        "session_id" to id,
        "session_title" to title,
        "anchor" to message?.let { obj("message_id" to it) },
    )

    private fun sample(): List<JsonObject> =
        listOf(
            row(
                Fixtures.NOTIFICATION_UNREAD,
                "agent",
                "sessions",
                "Reiseplan fertig",
                "Ich habe **drei Zugverbindungen** nach Bozen verglichen:\n\n- die bequemste um 07:28\n" +
                    "- die günstigste um 09:28\n- der Nachtzug, ohne Umsteigen\n\nSoll ich eine vormerken?",
                time.ago(12),
                extra = session(Fixtures.SESSION_HOME, "Reise nach Südtirol planen", 190),
            ),
            row(
                NotificationsFixtures.NOTIFICATION_TODO,
                "todo",
                "todos",
                "Zahnarzttermin bei Dr. Quellmalz",
                "Heute um 14:30. Versichertenkarte und Bonusheft mitnehmen.",
                time.ago(50),
                extra = arrayOf("todo_id" to uuid(0xf5, 22), "url" to "/apps/todos/t/22"),
            ),
            row(
                NotificationsFixtures.NOTIFICATION_SCHEDULED,
                "agent",
                "sessions",
                "Guten Morgen, Waltraud",
                "Ab Mittag Regen. Ottilie hat heute Geburtstag.",
                time.past(0, "06:01"),
                extra =
                    session(SessionsFixtures.SESSION_SCHEDULED, "Morgengruß") +
                        arrayOf("task_id" to "morgengruss", "task_name" to "Morgengruß", "run_slug" to "morgengruss"),
            ),
            row(
                NotificationsFixtures.NOTIFICATION_REPORT,
                "report",
                "reports",
                "Neuer Bericht: Drei Unterkünfte im Vergleich",
                "Frühstück, Aufzug und Erreichbarkeit ohne Auto.",
                time.at(-1, "18:12"),
                extra = arrayOf("report_id" to Fixtures.REPORT, "url" to "/apps/reports/${Fixtures.REPORT}"),
            ),
            row(
                NotificationsFixtures.NOTIFICATION_REMINDER,
                "reminder",
                "todos",
                "Blumen gießen bei Frau Quellmalz",
                "Sie ist bis Sonntag verreist, der Schlüssel liegt bei dir.",
                time.at(-1, "17:00"),
                extra = arrayOf("reminder_id" to uuid(0xbb, 1), "reminder_name" to "Blumen Nachbarin"),
            ),
            row(
                Fixtures.NOTIFICATION_READ,
                "agent",
                "sessions",
                "Widerspruch ist fertig",
                "Bitte per Einschreiben schicken und eine Kopie des Bauplans beilegen.",
                time.at(-3, "17:26"),
                read = true,
                extra = session(SessionsFixtures.SESSION_LETTER, "Widerspruch Grundsteuerbescheid"),
            ),
        )

    private fun unreadCounts(): Pair<Int, Map<String, Int>> {
        val unread = rows.filter { it["read_at"] is JsonNull }
        return unread.size to unread.groupingBy { it.str("channel").orEmpty() }.eachCount()
    }

    fun handle(call: FixtureCall): FixtureAnswer? {
        call.match("GET", "notifications")?.let { return answer(list(call)) }
        call.match("GET", "notifications/summary")?.let {
            val (unread, byChannel) = unreadCounts()
            return answer(obj("unread" to unread, "unread_by_channel" to byChannel))
        }
        call.match("GET", "notifications/*")?.let { (id) ->
            return rows.firstOrNull { it.str("id") == id }?.let(::answer) ?: refusal(404, "Notification not found")
        }
        call.match("POST", "notifications/read")?.let { return answer(mark(call.body(), read = true)) }
        call.match("POST", "notifications/unread")?.let { return answer(mark(call.body(), read = false)) }
        return null
    }

    private fun list(call: FixtureCall): JsonObject {
        val channel = call.query("channel")
        val scheduled = call.query("scheduled")
        var found =
            rows.filter { channel == null || it.str("channel") == channel }
        if (scheduled != null) found = found.filter { (it.str("task_id") != null) == (scheduled == "only") }
        if (call.query("unread") == "only") found = found.filter { it["read_at"] is JsonNull }
        call.query("before_id")?.let { before -> found = found.dropWhile { it.str("id") != before }.drop(1) }
        val limit = call.query("limit")?.toIntOrNull() ?: found.size
        val (unread, byChannel) = unreadCounts()
        return obj(
            "unread" to unread,
            "unread_by_channel" to byChannel,
            "has_more" to (found.size > limit),
            "notifications" to found.take(limit),
        )
    }

    private fun mark(
        body: JsonObject,
        read: Boolean,
    ): JsonObject {
        val ids = body.strings("ids").toSet()
        val all = body.flag("all") == true
        val channel = body.str("channel")
        val scheduled = body.str("scheduled")
        val session = body.str("session_id")
        val changed = ArrayList<String>()
        rows =
            rows.map { row ->
                val named =
                    row.str("id") in ids ||
                        (session != null && row.str("session_id") == session) ||
                        (
                            all &&
                                (channel == null || row.str("channel") == channel) &&
                                (scheduled == null || (row.str("task_id") != null) == (scheduled == "only"))
                        )
                if (!named || (row["read_at"] is JsonNull) != read) {
                    row
                } else {
                    changed += row.str("id").orEmpty()
                    JsonObject(row + ("read_at" to if (read) JsonPrimitive(time.now()) else JsonNull))
                }
            }
        return obj("marked" to changed.size, "ids" to changed)
    }
}
