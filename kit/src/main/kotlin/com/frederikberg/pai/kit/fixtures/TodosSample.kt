package com.frederikberg.pai.kit.fixtures

import kotlinx.serialization.json.JsonObject

/** One todo of the sample server. Days are ISO dates, instants ISO timestamps. */
internal data class SampleTodo(
    val id: String,
    val number: Int,
    val title: String,
    val listId: String,
    val status: String = "open",
    val parentId: String? = null,
    val rank: String = "",
    val horizon: String = "whenever",
    val date: String? = null,
    val time: String? = null,
    val minutes: Int? = null,
    val deadline: String? = null,
    val leadDays: Int? = null,
    val someday: Boolean = false,
    val tags: List<String> = emptyList(),
    val body: String = "",
    val repeat: JsonObject? = null,
    val nudges: List<JsonObject> = emptyList(),
    val attachments: List<JsonObject> = emptyList(),
    val links: List<JsonObject> = emptyList(),
    val completedAt: String? = null,
    val completedCount: Int = 0,
    val createdAt: String = "",
    val createdBy: String = TodosSample.ME_NAME,
    val sealedTitle: String? = null,
    val sealedBody: String? = null,
    val version: Int = 1,
    val seq: Long = 1,
)

/** A finished or skipped occurrence, as the logbook lists it. */
internal data class SampleCompletion(
    val id: String,
    val todoId: String,
    val at: String,
    val kind: String = "done",
    val byYou: Boolean = true,
    val by: String = TodosSample.ME_NAME,
)

/** One place on the desk: a todo, or a section's heading. */
internal data class SampleDeskItem(
    val id: String,
    val todoId: String?,
    val title: String? = null,
)

/** The week of the sample guest: lists, tags, todos, the desk and what is done already. */
internal object TodosSample {
    const val ME_NAME = "Waltraud Pfennigsdorf"
    const val PARTNER_NAME = "Korbinian Pfennigsdorf"
    val PRINCIPAL = "user:${uuid(0xe, 1)}"
    val PARTNER = "user:${uuid(0xe, 2)}"

    val GARDEN = uuid(0xf, 0x101)
    val TRIP = uuid(0xf, 0x102)
    val SHOPPING = uuid(0xf, 0x103)
    val WISHES = uuid(0xf, 0x104)

    /** name, list, color, icon */
    val TAGS: List<List<String?>> =
        listOf(
            listOf("Einkaufen", TodosFixtures.PERSONAL, "green", "cart"),
            listOf("Anrufe", TodosFixtures.PERSONAL, "blue", "phone"),
            listOf("Behördenkram", TodosFixtures.PERSONAL, "orange", "file"),
            listOf("Gesundheit", TodosFixtures.PERSONAL, "red", null),
            listOf("Geburtstage", TodosFixtures.PERSONAL, "purple", null),
            listOf("Putzen", TodosFixtures.HOUSEHOLD, "blue", null),
            listOf("Balkon", GARDEN, "green", null),
        )

    fun todos(time: FixtureTime): List<SampleTodo> {
        val p = TodosFixtures.PERSONAL
        val h = TodosFixtures.HOUSEHOLD
        val d = time::day
        var order = 0

        fun rank() = "m" + "%03d".format(order++)

        fun t(
            number: Int,
            title: String,
            list: String = p,
            id: String = uuid(0xf5, number),
            horizon: String = "whenever",
            date: String? = null,
            clock: String? = null,
            tags: List<String> = emptyList(),
        ) = SampleTodo(
            id = id,
            number = number,
            title = title,
            listId = list,
            rank = rank(),
            horizon = horizon,
            date = date,
            time = clock,
            tags = tags,
            createdAt = time.at(-9, "09:00"),
        )

        val apotheke =
            t(21, "Rezept in der Apotheke abholen", horizon = "now", date = d(-2), tags = listOf("Gesundheit"))
        val bread =
            t(12, "Brot vom Bäcker holen", id = TodosFixtures.TODO_BREAD, date = d(0), tags = listOf("Einkaufen"))
                .copy(horizon = "now")
        val doctor =
            t(
                22,
                "Zahnarzttermin bei Dr. Quellmalz",
                horizon = "now",
                date = d(0),
                clock = "14:30",
                tags = listOf("Gesundheit"),
            ).copy(
                minutes = 45,
                body = "Versichertenkarte und Bonusheft mitnehmen.",
                nudges = listOf(nudge(uuid(0xfa, 1), uuid(0xf5, 22), time.at(0, "13:30"), 60)),
            )
        val call =
            t(
                23,
                "Ottilie zum Geburtstag anrufen",
                horizon = "now",
                date = d(0),
                clock = "10:00",
                tags = listOf("Anrufe", "Geburtstage"),
            ).copy(repeat = repeat("year", 1, "schedule"), completedCount = 3)
        val widerspruch =
            t(
                24,
                "Widerspruch gegen den Grundsteuerbescheid abschicken",
                horizon = "week",
                date = d(2),
                tags = listOf("Behördenkram"),
            ).copy(
                deadline = d(5),
                leadDays = 7,
                body =
                    "Frist: ein Monat ab Zugang.\n\n" +
                        "- Aktenzeichen auf jede Seite\n- Kopie des Bescheids beilegen\n" +
                        "- **Einschreiben mit Rückschein**, Beleg aufheben",
                attachments =
                    listOf(
                        attachment(uuid(0xfb, 1), "Grundsteuerbescheid.pdf", "application/pdf", 48_213),
                        attachment(uuid(0xfb, 2), "Briefkasten-Foto.png", "image/png", 90_144, 640, 420),
                    ),
            )
        val oma = t(25, "Fotos vom Sommerfest an Frieda schicken", horizon = "soon", date = d(3))
        val car =
            t(26, "Hauptuntersuchung fürs Auto vereinbaren", horizon = "week", date = d(6), tags = listOf("Anrufe"))
                .copy(deadline = d(20), leadDays = 14)
        val kuchen =
            t(27, "Zutaten für den Apfelkuchen besorgen", horizon = "week", date = d(1), tags = listOf("Einkaufen"))
                .copy(body = "Siehe Rezept in der Sitzung „Apfelkuchen“.")
        val zutaten =
            listOf(
                "Boskop-Äpfel, 1,5 kg" to "done",
                "Butter (250 g)" to "open",
                "Zimt und Vanillezucker" to "open",
                "Mandelblättchen" to "open",
            ).mapIndexed { index, (title, state) ->
                t(28 + index, title).copy(
                    parentId = kuchen.id,
                    status = state,
                    completedAt = if (state == "done") time.at(0, "08:10") else null,
                )
            }
        val pflanzen =
            t(13, "Pflanzen gießen", h, TodosFixtures.TODO_PLANTS, horizon = "now", date = d(0))
                .copy(
                    body = "Zuerst der Balkon, dann die Küche.",
                    repeat = repeat("day", 2, "after_done"),
                    completedCount = 11,
                )
        val fern = t(14, "Farn", h, TodosFixtures.TODO_SUB).copy(parentId = pflanzen.id)
        val kraeuter = t(32, "Küchenkräuter", h).copy(parentId = pflanzen.id)
        val muell =
            t(33, "Gelbe Säcke an die Straße stellen", h, date = d(1), clock = "07:00", tags = listOf("Putzen"))
                .copy(repeat = repeat("week", 2, "schedule"), horizon = "week")
        val fenster = t(34, "Fenster im Wintergarten putzen", h, horizon = "soon", tags = listOf("Putzen"))
        val rechnung =
            t(35, "Rechnung vom Schornsteinfeger überweisen", h, date = d(-1), horizon = "now")
                .copy(deadline = d(4), createdBy = PARTNER_NAME)
        val zug =
            t(36, "Sitzplätze für die Zugfahrt nach Bozen reservieren", TRIP, horizon = "week", date = d(4))
        val pass = t(37, "Reisepass prüfen: noch sechs Monate gültig?", TRIP, horizon = "week")
        val koffer = t(38, "Den großen Koffer vom Dachboden holen", TRIP, horizon = "soon", date = d(11))
        val tomaten = t(39, "Tomaten ausgeizen", GARDEN, horizon = "now", tags = listOf("Balkon"))
        val erde = t(40, "Blumenerde besorgen (torffrei)", GARDEN, horizon = "soon", tags = listOf("Balkon"))
        val teich = t(41, "Vielleicht einen kleinen Teich anlegen", GARDEN).copy(someday = true)
        val klavier = t(42, "Irgendwann wieder Klavierstunden nehmen").copy(someday = true)
        val gutschein =
            t(43, "Gutschein für die Nachbarschaftshilfe-Vereinsmitgliederversammlung besorgen")
        val milch = t(44, "Hafermilch", SHOPPING)
        val eier = t(45, "Eier vom Wochenmarkt", SHOPPING)
        val kaffee = t(46, "Kaffee (ganze Bohnen)", SHOPPING).copy(createdBy = PARTNER_NAME)
        val spuel =
            t(47, "Spülmaschinentabs", SHOPPING)
                .copy(status = "done", completedAt = time.at(0, "09:05"))
        val wunsch =
            t(48, "Bitte die Schrift in der App etwas größer machen", WISHES)
        val danke =
            t(49, "Dankeskarte an Frau Quellmalz schreiben", date = d(-1))
                .copy(status = "done", completedAt = time.at(-1, "17:40"))
        val strom =
            t(50, "Zählerstände an die Stadtwerke melden", tags = listOf("Behördenkram"), date = d(-4))
                .copy(status = "done", completedAt = time.at(-3, "11:02"))
        val alt =
            t(51, "Alte Zeitschriften zum Altpapier")
                .copy(status = "dropped", completedAt = time.at(-5, "19:00"))
        val secret =
            t(15, "Encrypted todo", id = TodosFixtures.TODO_SEALED)
                .copy(
                    sealedTitle =
                        "pe1.s.2_f4NpDKr7U.i0GRRqgUOhZaZmEX." +
                            "82GbGZ_jXkYORNyKYHIjcxx0oJjKrCoecARHNR9KwUIzqlKCbk7TViXEpE0",
                )
        return listOf(
            apotheke,
            bread,
            doctor,
            call,
            secret,
            widerspruch,
            oma,
            car,
            kuchen,
        ) + zutaten +
            listOf(
                pflanzen,
                fern,
                kraeuter,
                muell,
                fenster,
                rechnung,
                zug,
                pass,
                koffer,
                tomaten,
                erde,
                teich,
                klavier,
                gutschein,
                milch,
                eier,
                kaffee,
                spuel,
                wunsch,
                danke,
                strom,
                alt,
            )
    }

    fun completions(time: FixtureTime): List<SampleCompletion> =
        listOf(
            SampleCompletion(uuid(0xfc, 1), uuid(0xf5, 49), time.at(-1, "17:40")),
            SampleCompletion(uuid(0xfc, 2), uuid(0xf5, 47), time.at(0, "09:05"), byYou = false, by = PARTNER_NAME),
            SampleCompletion(uuid(0xfc, 3), uuid(0xf5, 50), time.at(-3, "11:02")),
            SampleCompletion(uuid(0xfc, 4), TodosFixtures.TODO_PLANTS, time.at(-2, "18:20")),
            SampleCompletion(uuid(0xfc, 5), uuid(0xf5, 51), time.at(-5, "19:00"), kind = "dropped"),
            SampleCompletion(uuid(0xfc, 6), uuid(0xf5, 28), time.at(0, "08:10")),
        )

    /** The plan of the day: two sections, in the hand's order. */
    fun desk(): List<SampleDeskItem> =
        listOf(
            SampleDeskItem(uuid(0xfd, 1), null, "Vormittag"),
            SampleDeskItem(uuid(0xfd, 2), TodosFixtures.TODO_BREAD),
            SampleDeskItem(uuid(0xfd, 3), uuid(0xf5, 23)),
            SampleDeskItem(uuid(0xfd, 4), null, "Nachmittag"),
            SampleDeskItem(uuid(0xfd, 5), uuid(0xf5, 22)),
            SampleDeskItem(uuid(0xfd, 6), uuid(0xf5, 24)),
        )

    private fun repeat(
        unit: String,
        every: Int,
        mode: String,
    ) = obj(
        "unit" to unit,
        "every" to every,
        "mode" to mode,
        "on" to null,
        "anchor_day" to null,
        "skip_missed" to false,
        "until" to null,
    )

    private fun nudge(
        id: String,
        todoId: String,
        fireAt: String,
        before: Int,
    ) = obj(
        "id" to id,
        "todo_id" to todoId,
        "kind" to "before",
        "basis" to "when",
        "days" to 0,
        "time" to null,
        "offset_minutes" to before,
        "date" to null,
        "fire_at" to fireAt,
        "state" to "armed",
        "origin" to null,
        "delivered" to null,
        "reason" to null,
    )

    fun attachment(
        id: String,
        name: String,
        contentType: String,
        size: Int,
        width: Int? = null,
        height: Int? = null,
    ) = obj(
        "id" to id,
        "name" to name,
        "content_type" to contentType,
        "size" to size,
        "width" to width,
        "height" to height,
        "url" to "/api/todos/attachments/$id",
    )
}
