package com.frederikberg.pai.kit.fixtures

import kotlinx.serialization.json.JsonObject

/** The reports of a run; read, archived, deleted and answered are remembered. */
internal class ReportsWorld(
    private val world: FixtureWorld,
) {
    private val time = world.time

    private val reports: MutableMap<String, JsonObject> =
        if (world.empty) mutableMapOf() else sample().associateBy { it.str("id").orEmpty() }.toMutableMap()
    private val items: MutableMap<String, JsonObject> =
        if (world.empty) mutableMapOf() else sampleItems().associateBy { it.str("key").orEmpty() }.toMutableMap()

    private fun report(
        id: String,
        title: String,
        kind: String,
        unread: Boolean,
        summary: String,
        createdAt: String,
        minutes: Int,
        decisions: Int = 0,
        acts: Int = 0,
        family: String? = null,
        session: Pair<String, String>? = null,
        archived: Boolean = false,
    ) = obj(
        "id" to id,
        "title" to title,
        "session_id" to session?.first,
        "session_title" to session?.second,
        "owner" to
            obj(
                "kind" to if (session != null) "session" else "none",
                "session_id" to session?.first,
                "session_title" to session?.second,
                "session_state" to session?.let { "ready" },
                "task_name" to null,
                "last_activity_at" to null,
            ),
        "writer_session_id" to null,
        "writer_session_title" to null,
        "archived" to archived,
        "namespace" to "waltraud",
        "url" to "https://pai.example.com/apps/reports/$id",
        "decisions" to obj("answered" to 0, "total" to decisions),
        "created_at" to createdAt,
        "updated_at" to createdAt,
        "kind" to kind,
        "format" to "content",
        "slug" to family?.let { "$it-weekly" },
        "family" to family,
        "summary" to summary,
        "version" to 1,
        "unread" to unread,
        "read_at" to if (unread) null else createdAt,
        "read_minutes" to minutes,
        "open_items" to obj("decisions" to decisions, "acts" to acts),
    )

    private fun sample(): List<JsonObject> {
        val trip = Fixtures.SESSION_HOME to "Reise nach Südtirol planen"
        return listOf(
            report(
                Fixtures.REPORT,
                "Drei Unterkünfte bei Bozen im Vergleich",
                "session",
                unread = true,
                summary = "Frühstück, Aufzug und Erreichbarkeit ohne Auto: nur der Weinberghof erfüllt alles.",
                createdAt = time.at(-1, "18:12"),
                minutes = 4,
                decisions = 1,
                acts = 1,
                session = trip,
            ),
            report(
                ReportsFixtures.PAI_REPORT,
                "Dein Wochenrückblick",
                "pai",
                unread = true,
                summary = "Zwölf Todos erledigt, zwei Geburtstage, ein Widerspruch abgeschickt.",
                createdAt = time.at(-2, "07:00"),
                minutes = 2,
                family = "wochenrückblick",
            ),
            report(
                ReportsFixtures.READ_REPORT,
                "Grundsteuer: was die Neubewertung für euer Grundstück bedeutet",
                "session",
                unread = false,
                summary = "Bodenrichtwert, Grundsteuermessbetrag und Hebesatz an eurem Beispiel.",
                createdAt = time.at(-6, "16:30"),
                minutes = 6,
                session = SessionsFixtures.SESSION_LETTER to "Widerspruch Grundsteuerbescheid",
            ),
            report(
                ReportsFixtures.ARCHIVED_REPORT,
                "Balkonpflanzen, die Halbschatten mögen",
                "session",
                unread = false,
                summary = "Fuchsien, Fleißige Lieschen und Glockenblumen.",
                createdAt = time.at(-40, "09:00"),
                minutes = 3,
                archived = true,
            ),
        )
    }

    private fun reportItem(
        key: String,
        kind: String,
        title: String,
        item: JsonObject?,
    ) = obj(
        "key" to key,
        "kind" to kind,
        "title" to title,
        "detail" to "",
        "item" to item,
        "state" to "open",
        "pick" to null,
        "decision" to null,
        "todo_id" to null,
        "vote" to 0,
        "present" to true,
        "updated_at" to time.at(-1, "18:12"),
    )

    private fun openItem(
        id: String,
        kind: String,
        label: String,
        title: String,
        options: List<String>,
        key: String,
    ) = obj(
        "id" to id,
        "kind" to kind,
        "label" to label,
        "number" to 1,
        "title" to title,
        "context" to "",
        "recommendation" to options.first(),
        "options" to options,
        "blocks" to false,
        "state" to "open",
        "answer" to null,
        "pick" to null,
        "picked_at" to null,
        "todo_id" to null,
        "owner" to
            obj(
                "kind" to "session",
                "session_id" to Fixtures.SESSION_HOME,
                "session_title" to "Reise nach Südtirol planen",
                "session_state" to "ready",
                "task_name" to null,
                "last_activity_at" to null,
            ),
        "report" to
            obj(
                "id" to Fixtures.REPORT,
                "title" to "Drei Unterkünfte bei Bozen im Vergleich",
                "created_at" to time.at(-1, "18:12"),
            ),
        "report_key" to key,
        "moved_to" to null,
        "message_id" to null,
        "message_position" to null,
        "created_at" to time.at(-1, "18:12"),
        "updated_at" to time.at(-1, "18:12"),
        "resolved_at" to null,
    )

    private fun sampleItems(): List<JsonObject> =
        listOf(
            reportItem(
                "decision-1",
                "decision",
                "Welche Unterkunft?",
                openItem(
                    uuid(0xc0, 11),
                    "decision",
                    "D1",
                    "Welche Unterkunft?",
                    listOf("Weinberghof", "Lindenhof"),
                    "decision-1",
                ),
            ),
            reportItem(
                "act-1",
                "act",
                "Zimmer mit Balkon anfragen",
                openItem(uuid(0xc0, 12), "act", "S1", "Zimmer mit Balkon anfragen", listOf("Do it"), "act-1"),
            ),
            reportItem("topic-1", "topic", "Unterkünfte", null),
        )

    fun sample(id: String): String = reports.getValue(id).toString()

    fun sampleItem(key: String): String = items.getValue(key).toString()

    private fun detail(report: JsonObject): JsonObject =
        report.with(
            "items" to if (report.str("id") == Fixtures.REPORT) items.values.toList() else emptyList(),
            "seen" to null,
        )

    fun handle(call: FixtureCall): FixtureAnswer? {
        call.match("GET", "dynamic-reports")?.let { return answer(list(call)) }
        call.match("POST", "dynamic-reports/read-all")?.let {
            val unread = reports.values.filter { it.flag("unread") == true && it.flag("archived") != true }
            unread.forEach { put(it.with("unread" to false, "read_at" to time.now())) }
            return answer(obj("marked" to unread.size))
        }
        call.match("GET", "dynamic-reports/*")?.let { (id) ->
            return reports[id]?.let { answer(obj("report" to detail(it))) } ?: notFound()
        }
        call.match("GET", "dynamic-reports/*/page")?.let { (id) ->
            val report = reports[id] ?: return notFound()
            return binary(page(report).toByteArray(), "text/html; charset=utf-8")
        }
        call.match("DELETE", "dynamic-reports/*")?.let { (id) ->
            reports.remove(id)
            return answer(obj())
        }
        call.match("POST", "dynamic-reports/*/viewed")?.let { return answer(obj("recorded" to true)) }
        call.match("POST", "dynamic-reports/*/read")?.let { (id) ->
            return change(id, "unread" to false, "read_at" to time.now())
        }
        call.match("POST", "dynamic-reports/*/unread")?.let { (id) ->
            return change(id, "unread" to true, "read_at" to null)
        }
        call.match("POST", "dynamic-reports/*/archive")?.let { (id) -> return change(id, "archived" to true) }
        call.match("POST", "dynamic-reports/*/unarchive")?.let { (id) -> return change(id, "archived" to false) }
        call.match("POST", "dynamic-reports/*/transfer")?.let { (id) ->
            val to = call.body().objectAt("to")
            val session = to?.str("session_id")
            val title = session?.let(world.sessions::title)
            val kind =
                when {
                    session != null -> "session"
                    to?.flag("new") == true -> "new"
                    else -> "none"
                }
            val owner =
                obj(
                    "kind" to kind,
                    "session_id" to session,
                    "session_title" to title,
                    "session_state" to session?.let { "ready" },
                    "task_name" to null,
                    "last_activity_at" to null,
                )
            return change(id, "session_id" to session, "session_title" to title, "owner" to owner)
        }
        call.match("PUT", "dynamic-reports/*/items/*")?.let { (_, key) ->
            val item = items[key] ?: return notFound()
            val changed = item.with("vote" to (call.body().int("vote") ?: 0))
            items[key] = changed
            return answer(obj("item" to changed))
        }
        return null
    }

    private fun put(report: JsonObject) {
        reports[report.str("id").orEmpty()] = report
    }

    private fun change(
        id: String,
        vararg fields: Pair<String, Any?>,
    ): FixtureAnswer {
        val report = reports[id] ?: return notFound()
        put(report.with(*fields))
        return answer(obj("report" to reports.getValue(id)))
    }

    private fun list(call: FixtureCall): JsonObject {
        val view = call.query("view") ?: "inbox"
        val owner = call.query("owner")
        val types = call.query("types")?.split(',').orEmpty()
        val q = call.query("q")
        val before = call.query("before")
        val all = reports.values.sortedByDescending { it.str("created_at") }
        val inbox = all.filter { it.flag("archived") != true }
        val shown =
            when (view) {
                "archive" -> all.filter { it.flag("archived") == true }
                "unread" -> inbox.filter { it.flag("unread") == true }
                else -> if (owner == null) inbox else all
            }.filter { types.isEmpty() || it.str("kind") in types || it.str("family") in types }
                .filter {
                    q.isNullOrBlank() ||
                        (it.str("title").orEmpty() + it.str("summary").orEmpty()).contains(q, ignoreCase = true)
                }.filter { before == null || it.str("created_at").orEmpty() < before }
                .filter { owner == null || it.objectAt("owner")?.str("kind") == owner }
        val families =
            inbox.mapNotNull { it.str("family") }.distinct().map { family ->
                val of = inbox.filter { it.str("family") == family }
                obj("family" to family, "total" to of.size, "unread" to of.count { it.flag("unread") == true })
            }
        return obj(
            "reports" to shown,
            "facets" to
                obj(
                    "unread" to inbox.count { it.flag("unread") == true },
                    "archived" to all.size - inbox.size,
                    "kinds" to
                        obj(
                            "session" to inbox.count { it.str("kind") == "session" },
                            "pai" to inbox.count { it.str("kind") == "pai" },
                        ),
                    "families" to families,
                ),
        )
    }

    private fun page(report: JsonObject): String {
        val main = report.str("id") == Fixtures.REPORT
        val body =
            if (main) {
                """<p>Alle drei Häuser liegen in der Nähe von Bozen und haben Halbpension.</p>
                <div style="overflow-x:auto"><table style="min-width:30rem"><tr><th>Haus</th><th>Frühstück</th><th>Aufzug</th><th>Bus</th><th>7 Nächte</th></tr>
                <tr><td>Weinberghof</td><td>ab 7 Uhr</td><td>ja</td><td>3 Minuten</td><td>1.190 €</td></tr>
                <tr><td>Lindenhof</td><td>ab 8 Uhr</td><td>nein</td><td>15 Minuten</td><td>980 €</td></tr>
                <tr><td>Haus Rosengarten</td><td>ab 7:30 Uhr</td><td>nein</td><td>25 Minuten</td><td>1.040 €</td></tr></table></div>
                <p><b>Meine Empfehlung:</b> der Weinberghof, wegen der Koffer und der Treppen.</p>"""
            } else {
                "<p>${report.str("summary")}</p><p>" + "Hier steht der ausführliche Bericht. ".repeat(20) + "</p>"
            }
        val options =
            if (main) """{"decision-1":["Weinberghof","Lindenhof"],"act-1":["do it"]}""" else "{}"
        return ReportPages.page(report.str("title").orEmpty(), body, options)
    }

    private fun notFound() = refusal(404, "Report not found")
}
