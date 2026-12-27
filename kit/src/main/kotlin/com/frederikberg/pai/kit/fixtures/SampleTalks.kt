package com.frederikberg.pai.kit.fixtures

import kotlinx.serialization.json.JsonObject

/** What was said in each sample session. */
internal object SampleTalks {
    private const val FILES = "/home/guest/.claude/attachments/s1"

    private fun talk(
        time: FixtureTime,
        session: String,
        firstId: Int,
        daysAgo: Long,
        minuteOfDay: Int,
        write: TalkBuilder.() -> Unit,
    ): List<JsonObject> = TalkBuilder(time, session, firstId, daysAgo, minuteOfDay).apply(write).entries

    fun trip(time: FixtureTime) =
        talk(time, Fixtures.SESSION_HOME, 101, daysAgo = 1, minuteOfDay = 9 * 60) {
            system("compact")
            system(
                "compact_summary",
                "Bisher besprochen: Reise nach Südtirol Anfang Oktober, zwei Personen, Anreise mit der Bahn, " +
                    "Unterkunft mit Halbpension in der Nähe von Bozen.\n\nOffen: Zugverbindung und Koffer-Liste.",
            )
            me(
                "Kannst du uns die Reise nach Südtirol planen? Ich hänge ein Foto von der Aussicht vom letzten Mal " +
                    "an und die Buchungsbestätigung.",
                "$FILES/aussicht.png",
                "$FILES/Buchungsbestaetigung.pdf",
            )
            userAs("command", "/plan\n\nZugfahrt und Gepäck")
            val first =
                tools(
                    "Zwei Personen, Bahnreise, Anfang Oktober. Zuerst die Unterlagen ansehen.",
                    "Read" to obj("file_path" to "$FILES/Buchungsbestaetigung.pdf"),
                    "Bash" to obj("command" to "ls ~/reisen/suedtirol", "description" to "Unterlagen ansehen"),
                    "WebSearch" to obj("query" to "Bahn Lüneburg Bozen Oktober Verbindung ein Umstieg"),
                )
            result(
                first[0],
                "Read",
                "     1\tHotel Weinberghof, Eppan\n     2\t3. bis 10. Oktober, Doppelzimmer mit Halbpension",
            )
            result(first[1], "Bash", "packliste.md\nbudget.csv\nplan.md")
            result(
                first[2],
                "WebSearch",
                "Kein Ergebnis: die Seite hat nicht geantwortet (Zeitüberschreitung).",
                error = true,
            )
            tools(
                null,
                "Edit" to
                    obj(
                        "file_path" to "/home/guest/reisen/suedtirol/plan.md",
                        "old_string" to "Anreise: offen",
                        "new_string" to "Anreise: Bahn, ein Umstieg in München",
                    ),
            ).also { (edit) ->
                result(
                    edit,
                    "Edit",
                    "plan.md gespeichert",
                    diff =
                        obj(
                            "files" to
                                listOf(
                                    obj(
                                        "filePath" to "/home/guest/reisen/suedtirol/plan.md",
                                        "hunks" to
                                            listOf(
                                                obj(
                                                    "oldStart" to 3,
                                                    "oldLines" to 1,
                                                    "newStart" to 3,
                                                    "newLines" to 1,
                                                    "lines" to
                                                        listOf(
                                                            "-Anreise: offen",
                                                            "+Anreise: Bahn, ein Umstieg in München",
                                                        ),
                                                ),
                                            ),
                                    ),
                                ),
                        ),
                )
            }
            reply(
                """
                Hier ist der **Plan für die Anreise**. Ich habe drei Verbindungen verglichen; die erste ist die \
                bequemste, weil ihr nur einmal umsteigt und in München genug Zeit für die \
                Mittagspause bleibt.

                | Verbindung | Abfahrt Lüneburg | Umstieg München | Ankunft Bozen | Dauer | Sparpreis | Sitzplatzreservierung |
                |---|---|---|---|---|---|---|
                | ICE 583 + EC 87 | 07:28 | 45 Minuten | 17:58 | 10 h 30 | 59,90 € | 5,20 € |
                | ICE 685 + EC 89 | 09:28 | 12 Minuten | 19:58 | 10 h 30 | 49,90 € | 5,20 € |
                | Nachtzug NJ 491 | 22:15 | keiner | 09:05 | 10 h 50 | 89,00 € | inklusive |

                Was ich an eurer Stelle beachten würde:

                1. Den Sparpreis **bald buchen**, er wird jede Woche teurer.
                2. Zwei Fensterplätze *auf der linken Seite*, dort seht ihr ab dem Brenner die Berge.
                3. Die Weiterfahrt nach Eppan:
                   - Bus 132 ab Bozen Bahnhof, alle 30 Minuten
                   - oder das Hotel holt euch ab, wenn ihr anruft

                > Die Südtirol-Gästekarte gilt auch im Bus, ihr müsst dort also nichts bezahlen.

                Das Kofferbudget rechne ich so: ${'$'}g = 2 \cdot 23\,\text{kg}${'$'}, und für die Kasse

                ${'$'}${'$'}K = 2 \cdot (59{,}90 + 5{,}20) + 7 \cdot 14{,}00${'$'}${'$'}

                Falls du die Rechnung selbst anpassen willst:

                ```python
                preise = {"ICE 583": 59.90, "ICE 685": 49.90}
                reservierung = 5.20
                for zug, preis in preise.items():
                    print(f"{zug}: {2 * (preis + reservierung):.2f} EUR")
                ```

                pai-file: /home/guest/reisen/suedtirol/aussicht.png

                pai-file: /home/guest/reisen/suedtirol/budget.csv

                Mehr zu den Zügen steht bei der [Deutschen Bahn](https://example.com/bahn/suedtirol) und zur \
                Gästekarte auf https://example.com/gaestekarte.
                """,
                thinking =
                    """
                    Die Suche ist einmal fehlgeschlagen, ich nehme die Verbindungen aus der Fahrplanauskunft.
                    Wichtig: nur ein Umstieg, weil die Koffer schwer sind.
                    Eine Tabelle hilft beim Vergleichen, darunter kurze Hinweise.
                    Die Preise sind Sparpreise für zwei Personen und ändern sich täglich.
                    """,
            )
            system(
                "hook",
                "",
                "hook_summary" to
                    obj(
                        "hook_names" to listOf("Rechtschreibprüfung"),
                        "has_errors" to true,
                        "errors" to listOf("Rechtschreibprüfung: Zeitüberschreitung"),
                        "prevented_continuation" to false,
                    ),
            )
            val told = tools(null, "notify" to obj("title" to "Reiseplan fertig"))
            result(
                told[0],
                "notify",
                "title: Reiseplan fertig\nbody: Drei Zugverbindungen nach Bozen, die bequemste um 07:28.",
                marker = "pai-notify:${Fixtures.NOTIFICATION_UNREAD}",
            )
            userAs(
                "pai_message",
                "Die Hafermilch und der Reiseproviant stehen jetzt auf der Einkaufsliste.",
                "origin" to "agent",
                "origin_meta" to obj("from" to "Wochenessensplan"),
            )
            userAs(
                "agent_message",
                "Unterkünfte-Recherche\n\nDer **Weinberghof** hat Frühstück ab 7 Uhr und einen Aufzug. " +
                    "Die beiden anderen Häuser liegen ohne Auto schlecht erreichbar.",
            )
            pause(40)
            me(
                "Danke! Kannst du auch eine Liste machen, was wir mitnehmen sollten? Bitte ausführlich, ich vergesse " +
                    "sonst die Hälfte, und beim letzten Mal hatten wir keine Regenjacken dabei, obwohl es in den " +
                    "Bergen drei Tage am Stück geschüttet hat und wir im Andenkenladen zwei sehr teure " +
                    "Regenschutzumhänge kaufen mussten.",
            )
            tools("Kurz: eine Packliste.", "Write" to obj("file_path" to "/home/guest/reisen/suedtirol/packliste.md"))
                .also { (write) -> result(write, "Write", "packliste.md angelegt") }
            system("interrupt", "[Request interrupted by user]")
            me("Halt, bitte ohne Wanderstöcke, die haben wir nicht.")
            reply(
                """
                Alles klar, ohne Wanderstöcke. Die Packliste:

                - **Kleidung**
                  - Regenjacken (diesmal wirklich)
                  - zwei warme Pullover
                  - feste Schuhe, eingelaufen
                - **Unterlagen**
                  - Personalausweise, Krankenversichertenkarten, die europäische Krankenversicherungskarte
                  - Buchungsbestätigung und Sitzplatzreservierung
                - **Sonstiges**
                  - Ladekabel, Lesebrille, Reisewaschmittel
                """,
                thinking = "Liste in drei Gruppen.",
            )
            system("duration", "72.4s")
            me("Perfekt, so machen wir das.")
            reply(
                """
                Schön. Zwei Dinge sind noch offen:

                > [!decision] Welche Verbindung soll ich vormerken?
                > - ICE 583 um 07:28
                > - ICE 685 um 09:28
                > - Nachtzug
                > Ich empfehle den ICE 583: ein Umstieg mit genug Zeit.

                {{S1}}
                """,
                atId = TranscriptFixtures.DECISION_MESSAGE,
            )
        }

    fun letter(time: FixtureTime) =
        talk(time, SessionsFixtures.SESSION_LETTER, 1001, daysAgo = 3, minuteOfDay = 17 * 60) {
            me(
                "Ich habe den Grundsteuerbescheid bekommen und glaube, die Wohnfläche ist falsch. Kannst du mir " +
                    "einen Widerspruch ans Finanzamt schreiben?",
                "$FILES/Grundsteuerbescheid.pdf",
            )
            tools(null, "Read" to obj("file_path" to "$FILES/Grundsteuerbescheid.pdf")).also { (read) ->
                result(
                    read,
                    "Read",
                    "     1\tGrundsteuerwertbescheid\n     2\tWohnfläche: 142 m²\n     3\tAktenzeichen 12/345/67890",
                )
            }
            reply(
                """
                Im Bescheid stehen **142 m²**. Wie groß ist die Wohnfläche laut deinen Unterlagen?
                """,
            )
            pause(12)
            me("Laut Bauplan sind es 118 m². Der Dachboden ist nicht ausgebaut.")
            reply(
                """
                Dann ist das dein Entwurf. Bitte schick ihn **per Einschreiben** und leg eine Kopie des Bauplans bei.

                ---

                **Waltraud Pfennigsdorf**
                Am Kirchsteig 4, 21335 Lüneburg

                An das Finanzamt Lüneburg

                *Widerspruch gegen den Grundsteuerwertbescheid, Aktenzeichen 12/345/67890*

                Sehr geehrte Damen und Herren,

                hiermit lege ich gegen den oben genannten Bescheid Widerspruch ein. In der Grundsteuerwerterklärung \
                wurde eine Wohnfläche von 142 m² angesetzt. Tatsächlich beträgt die Wohnfläche nach der \
                Wohnflächenberechnungsverordnung 118 m², da der Dachboden nicht ausgebaut ist. Ich bitte um \
                Berichtigung und Aussetzung der Vollziehung, bis über den Widerspruch entschieden ist.

                Mit freundlichen Grüßen

                ---

                Die Frist läuft **einen Monat** nach Zugang des Bescheids.
                """,
                thinking = "Ein förmlicher Widerspruch mit Aktenzeichen, Begründung und Antrag.",
            )
            me("Sehr gut. Erinnere mich bitte an die Frist.")
            reply("Ich habe ein Todo mit Frist angelegt und erinnere dich eine Woche vorher.")
        }

    /** The turn [FixtureScenario.Working] plays into the trip conversation, one entry at a time. */
    fun weather(time: FixtureTime) =
        talk(time, Fixtures.SESSION_HOME, 201, daysAgo = 0, minuteOfDay = 8 * 60) {
            me("Und wie wird das Wetter in Eppan? Sollen wir Regensachen einpacken?")
            tools(
                "Die Reise ist vom 3. bis 10. Oktober. Eine Vorhersage reicht so weit noch nicht, " +
                    "also zählen die Werte der letzten Jahre. Zuerst nachsehen, was der Ort im Oktober " +
                    "üblicherweise hat: Temperatur, Regentage und wie kalt die Abende am Hang werden.",
            )
            val (search) = tools(null, "WebSearch" to obj("query" to "Klima Eppan Oktober Regentage Temperatur"))
            result(search, "WebSearch", "Eppan im Oktober: 19 °C am Tag, 9 °C in der Nacht, sieben Regentage.")
            val (page) = tools(null, "WebFetch" to obj("url" to "https://www.wetter.example/eppan/oktober"))
            result(page, "WebFetch", "Anfang Oktober meist mild und trocken, ab Monatsmitte häufiger Regen.")
            tools(
                "Sieben Regentage auf 31 sind nicht viel, und Anfang des Monats ist es trockener. " +
                    "Eine leichte Regenjacke genügt, Gummistiefel braucht niemand. Die Abende sind kühl, " +
                    "also gehört etwas Warmes auf die Liste. Jetzt sehen, was schon darauf steht.",
            )
            val (list) = tools(null, "Bash" to obj("command" to "cat ~/reisen/suedtirol/packliste.md"))
            result(list, "Bash", "- Wanderschuhe\n- Sonnenbrille\n- Ladekabel\n- Reiseapotheke")
            val (change) =
                tools(
                    null,
                    "Bash" to obj("command" to "printf -- '- Regenjacke\\n- Pullover\\n' >> packliste.md"),
                )
            result(change, "Bash", "")
            reply("Regenjacke und Pullover stehen jetzt auf der Liste. Ich sehe noch nach, wie ihr vom Hotel loskommt.")
            tools("Bei Regen wollen sie vermutlich nicht wandern. Was liegt nah am Hotel und hat ein Dach?")
            val (nearby) = tools(null, "WebSearch" to obj("query" to "Eppan Ausflug bei Regen"))
            result(nearby, "WebSearch", "Schloss Sigmundskron mit dem Bergmuseum, zwölf Minuten mit dem Bus.")
            val (bus) = tools(null, "WebFetch" to obj("url" to "https://www.fahrplan.example/eppan/sigmundskron"))
            result(bus, "WebFetch", "Linie 132, alle halbe Stunde, letzte Fahrt zurück um 19:40 Uhr.")
            val (note) = tools(null, "Bash" to obj("command" to "cat ~/reisen/suedtirol/plan.md"))
            result(note, "Bash", "3.10. Anreise\n4.10. Ritten\n5.10. Kalterer See")
            tools("Ein Regentag passt in den Plan, ohne etwas zu streichen. Nun die Antwort, kurz und mit den Zahlen.")
            reply(
                """
                Anfang Oktober ist es in Eppan meist mild: rund **19 °C** am Tag, **9 °C** in der Nacht.

                Eine leichte Regenjacke reicht. Ich habe sie und einen Pullover auf die Packliste gesetzt.
                """,
            )
            system("duration", "47.0s")
        }

    fun recipe(time: FixtureTime) =
        talk(time, Fixtures.SESSION_CLOSED, 2001, daysAgo = 34, minuteOfDay = 10 * 60) {
            me("Wie ging noch mal Omas Apfelkuchen?")
            reply(
                """
                **Apfelkuchen mit Streuseln** (26er Springform)

                - 250 g Butter, 200 g Zucker, 3 Eier
                - 400 g Mehl, 1 Päckchen Backpulver
                - 1,5 kg Boskop, Zimt, Mandelblättchen

                Bei 180 °C Ober-/Unterhitze 55 Minuten backen.
                """,
            )
        }

    fun photos(time: FixtureTime) =
        talk(time, Fixtures.SESSION_BLOCKED, 3001, daysAgo = 2, minuteOfDay = 15 * 60) {
            me("Sortiere bitte die Fotos vom Sommerfest nach Datum in Ordner.")
            tools("Erst nachsehen, wie viele es sind.", "Bash" to obj("command" to "ls ~/Bilder/Sommerfest | wc -l"))
                .also { (count) -> result(count, "Bash", "214") }
            reply("Es sind **214 Fotos**. Zum Verschieben brauche ich dein Einverständnis.")
        }

    fun meals(time: FixtureTime) =
        talk(time, SessionsFixtures.SESSION_MEALS, 4001, daysAgo = 0, minuteOfDay = 8 * 60) {
            me("Mach mir einen Essensplan für die Woche, ohne Fisch, und eine Einkaufsliste dazu.")
            tools(
                "Sieben Tage, kein Fisch, Boskop-Äpfel für den Kuchen am Samstag einplanen.",
                "Bash" to obj("command" to "cat ~/Rezepte/lieblinge.txt"),
            )
        }

    fun power(time: FixtureTime) =
        talk(time, SessionsFixtures.SESSION_ERROR, 5001, daysAgo = 5, minuteOfDay = 11 * 60) {
            me("Prüf bitte, ob die Jahresabrechnung der Stadtwerke stimmen kann.", "$FILES/Stromrechnung.png")
            reply("Ich sehe mir die Zählerstände an.")
            system("notification", "Die Verbindung zum Rechner wurde unterbrochen.")
        }

    fun eggs(time: FixtureTime) =
        talk(time, SessionsFixtures.SESSION_ULTRAFAST, 6001, daysAgo = 0, minuteOfDay = 7 * 60 + 30) {
            me("Wie lange halten hartgekochte Eier im Kühlschrank?")
            reply(
                "Ungeschält etwa **zwei bis vier Wochen**, geschält nur zwei bis drei Tage. " +
                    "Kalt abgeschreckte Eier halten kürzer.",
            )
        }

    fun digest(time: FixtureTime) =
        talk(time, SessionsFixtures.SESSION_SCHEDULED, 7001, daysAgo = 0, minuteOfDay = 6 * 60) {
            userAs("scheduled", "Morgengruß: Wetter, Termine und Geburtstage von heute.")
            reply(
                """
                Guten Morgen, Waltraud! ☕

                - **Wetter:** ab Mittag Regen, nimm den Schirm mit
                - **Termine:** Zahnarzt um 14:30
                - **Geburtstag:** Ottilie
                """,
            )
        }

    fun research(time: FixtureTime) =
        talk(time, Fixtures.SESSION_SUBAGENT, 8001, daysAgo = 1, minuteOfDay = 9 * 60 + 5) {
            me("Vergleiche drei Unterkünfte bei Bozen: Frühstück, Aufzug, ohne Auto erreichbar.")
            reply("Weinberghof, Lindenhof und Haus Rosengarten verglichen. Nur der Weinberghof erfüllt alles.")
        }

    /** A session whose first message a run sends itself. */
    fun all(time: FixtureTime): Map<String, List<JsonObject>> =
        mapOf(
            Fixtures.SESSION_HOME to trip(time),
            SessionsFixtures.SESSION_LETTER to letter(time),
            Fixtures.SESSION_CLOSED to recipe(time),
            Fixtures.SESSION_BLOCKED to photos(time),
            SessionsFixtures.SESSION_MEALS to meals(time),
            SessionsFixtures.SESSION_ERROR to power(time),
            SessionsFixtures.SESSION_ULTRAFAST to eggs(time),
            SessionsFixtures.SESSION_SCHEDULED to digest(time),
            Fixtures.SESSION_SUBAGENT to research(time),
            SessionsFixtures.SESSION_STARTING to emptyList(),
        )
}
