package com.frederikberg.pai.kit.fixtures

/** The Todos app: a guest with a personal list and a shared one. */
object TodosFixtures {
    const val PERSONAL = "00000000-0000-4000-8000-0000000000f1"
    const val HOUSEHOLD = "00000000-0000-4000-8000-0000000000f2"
    const val VIEW_TODAY = "00000000-0000-4000-8000-0000000000f3"
    const val TODO_BREAD = "00000000-0000-4000-8000-0000000000f5"
    const val TODO_PLANTS = "00000000-0000-4000-8000-0000000000f6"
    const val TODO_SUB = "00000000-0000-4000-8000-0000000000f7"
    const val TODO_SEALED = "00000000-0000-4000-8000-0000000000f9"

    const val ACCOUNT = "00000000-0000-4000-8000-0000000000c1"
    const val LINK = "00000000-0000-4000-8000-0000000000c2"
    const val LINK_SESSION = "00000000-0000-4000-8000-0000000000c3"
    const val CALENDAR_URL = "https://cloud.example.com/remote.php/dav/calendars/alex/todos/"

    /** A timed todo with a length, as the server sends one: `when.minutes` rides beside `time`. */
    const val TIMED =
        """{"id":"00000000-0000-4000-8000-0000000000fa","number":16,"title":"Review the draft",
            "status":"open","list_id":"$PERSONAL","parent_id":null,"depth":0,"rank":"m","horizon":"now",
            "when":{"date":"2026-12-12","time":"17:00","minutes":90},"deadline":null,"someday":false,
            "asleep":false,"tags":[],"body":"","body_preview":"","children_open":0,"children_total":0,
            "completed_at":null,"version":1}"""

    private fun list(
        id: String,
        name: String,
        kind: String,
        role: String,
        open: Int,
    ) = """{"id":"$id","name":"$name","kind":"$kind","role":"$role","locked":false,"archived":false,
            "layout":"list","counts":{"open":$open},"members":[]}"""

    private fun view(
        id: String,
        name: String,
        builtin: String,
        layout: String,
        query: String,
        rank: String,
    ) = """{"id":"$id","name":"$name","builtin":"$builtin","query":"$query","layout":"$layout","group_by":"none",
            "sort":"hand","tree":"fold","pinned":true,"rank":"$rank","display":{},"defaults":{},"icon":null}"""

    private fun todo(
        id: String,
        number: Int,
        title: String,
        listId: String,
        whenDate: String? = null,
        tags: String = "[]",
        children: Int = 0,
        parentId: String? = null,
        body: String = "",
        sealedTitle: String? = null,
    ) = """{"id":"$id","number":$number,"title":"$title","status":"open","list_id":"$listId",
            "sealed_title":${sealedTitle?.let { "\"$it\"" }},
            "parent_id":${parentId?.let { "\"$it\"" }},"depth":${if (parentId == null) 0 else 1},"rank":"m",
            "horizon":"${if (whenDate == null) "whenever" else "now"}",
            "when":${whenDate?.let { """{"date":"$it","time":null}""" }},"deadline":null,"someday":false,
            "asleep":false,"tags":$tags,"body":"$body","body_preview":"$body","children_open":$children,
            "children_total":$children,"completed_at":null,"version":1}"""

    private val bread = todo(TODO_BREAD, 12, "Buy bread", PERSONAL, whenDate = "2026-12-12", tags = """["errands"]""")
    private val plants = todo(TODO_PLANTS, 13, "Water the plants", HOUSEHOLD, children = 1, body = "Balcony first.")
    private val sub = todo(TODO_SUB, 14, "Fern", HOUSEHOLD, parentId = TODO_PLANTS)

    // Sealed under the shared test vectors' key, which a fixture run does not hold: it shows as locked.
    private val sealed =
        todo(
            TODO_SEALED,
            15,
            "Encrypted todo",
            PERSONAL,
            sealedTitle =
                "pe1.s.2_f4NpDKr7U.i0GRRqgUOhZaZmEX.82GbGZ_jXkYORNyKYHIjcxx0oJjKrCoecARHNR9KwUIzqlKCbk7TViXEpE0",
        )
    private val answer = """{"todos":[$bread,$plants,$sealed],"groups":[],"total":3,"next_cursor":null,"seq":7}"""

    private const val ACCOUNT_JSON =
        """{"id":"$ACCOUNT","label":"Example Cloud","server_url":"https://cloud.example.com","username":"alex",
            "state":"ok","last_error":null,"hosts":["cloud.example.com"],"created_at":"2026-12-20T08:00:00.000000+00:00"}"""

    private fun link(
        state: String,
        hold: String = "null",
    ) = """{"id":"$LINK","account_id":"$ACCOUNT","calendar_url":"$CALENDAR_URL","calendar_name":"Todos",
            "list_id":"$PERSONAL","tag":null,"options":{"keep_done":true,"on_deleted":"unschedule","import_new":true},
            "state":"$state","hold":$hold,"broken":null,
            "counts":{"synced":40,"held":1,"left_alone":2,"frozen":3,"waiting":0},
            "held_pairs":[{"uid":"pai-todos-1","todo_id":"$TODO_BREAD","todo_number":12,"title":"Buy bread",
              "reason":"repeat","lift":"Remove the repeat in the calendar.","since":"2026-12-21T09:00:00.000000+00:00"}],
            "left_alone":[{"reason":"repeat","count":2,"items":[
              {"uid":"abc-1","title":"Team stand-up","day":"2026-12-23","importable":false},
              {"uid":"abc-2","title":"Rent","day":"2026-12-31","importable":false}]},
              {"reason":"existing_at_start","count":1,"items":[
              {"uid":"abc-3","title":"Dentist","day":"2026-12-24","importable":true}]}],
            "closing_left":null,"session_id":"$LINK_SESSION","last_pass_at":"2026-12-22T08:00:00.000000+00:00",
            "last_ok_at":"2026-12-22T08:00:00.000000+00:00","last_error":null,
            "created_at":"2026-12-20T08:05:00.000000+00:00"}"""

    private const val CALENDARS_JSON =
        """{"calendars":[{"url":"$CALENDAR_URL","name":"Todos","color":null,"items":0,"shared_with":0,
            "writable":true,"holds_events":true,"linked":false,"too_large":false},
            {"url":"https://cloud.example.com/remote.php/dav/calendars/alex/personal/","name":"Personal","color":"#0082c9",
            "items":123,"shared_with":2,"writable":true,"holds_events":true,"linked":false,"too_large":false}]}"""

    private const val PREVIEW_JSON =
        """{"id":"pv-1","link_id":"$LINK","creates":40,"updates":0,"removes":0,"paired":0,"effects":[],
            "effects_total":0,"importable":0,"left_alone":[],"other_connection":null,"timezone":"Europe/Berlin",
            "zone_warning":null,"shared_with":0,"guard":null}"""

    private fun synced(state: String) = """{"status":"ran","link":${link(state)}}"""

    val routes: Map<String, String> =
        mapOf(
            "GET /api/todos/calendar" to
                """{"accounts":[$ACCOUNT_JSON],"links":[${link("active")}],
                   "limits":{"accounts":3,"links":10,"calendar_items":5000},"suggested_hosts":[],
                   "timezone":"Europe/Berlin"}""",
            "POST /api/todos/calendar/accounts" to ACCOUNT_JSON,
            "POST /api/todos/calendar/links" to link("preview"),
            "GET /api/todos/me" to
                """{"principal":"user:1","display_name":"Alex Example","seq":7,"actor_kind":"human","user_id":null,
                   "lists":[${list(PERSONAL, "Personal", "personal", "owner", 1)},
                            ${list(HOUSEHOLD, "Household", "shared", "editor", 1)}],
                   "views":[${view(VIEW_TODAY, "Today", "today", "today", "is:today", "a")},
                            ${view("00000000-0000-4000-8000-0000000000f4", "Upcoming", "upcoming", "agenda", "", "b")}],
                   "tags":[{"id":"00000000-0000-4000-8000-0000000000e1","list_id":"$PERSONAL","name":"Errands"}],
                   "calendar_attention":false,"prefs":{"timezone":"Europe/Berlin","day_rollover":"03:30","default_list_id":"$PERSONAL"}}""",
            "POST /api/todos/query" to answer,
            "POST /api/todos/parse" to
                """{"title":"Buy milk","tokens":[],"fields":{},"clears":[],
                   "create_op":{"op":"todo.create","id":"00000000-0000-4000-8000-0000000000f8","title":"Buy milk"}}""",
            "POST /api/todos/apply" to """{"applied":1,"of":1,"replayed":false,"results":[],"todos":[],"events":[]}""",
            "GET /api/todos/events" to """{"events":[],"head":7,"reset":false}""",
        )

    val patterns: Map<String, String> =
        mapOf(
            "GET /api/todos/calendar/accounts/{id}/calendars" to CALENDARS_JSON,
            "POST /api/todos/calendar/accounts/{id}/calendars" to
                """{"url":"$CALENDAR_URL","name":"Todos","color":null,"items":0,"shared_with":0,"writable":true,
                   "holds_events":true,"linked":false,"too_large":false}""",
            "PATCH /api/todos/calendar/accounts/{id}" to ACCOUNT_JSON,
            "DELETE /api/todos/calendar/accounts/{id}" to ACCOUNT_JSON,
            "PATCH /api/todos/calendar/links/{id}" to link("active"),
            "DELETE /api/todos/calendar/links/{id}" to """{"removed":true,"events":40,"link":null}""",
            "POST /api/todos/calendar/links/{id}/preview" to PREVIEW_JSON,
            "POST /api/todos/calendar/links/{id}/start" to synced("active"),
            "POST /api/todos/calendar/links/{id}/resolve" to synced("active"),
            "POST /api/todos/calendar/links/{id}/sync" to synced("active"),
            "GET /api/todos/calendar/links/{id}/activity" to
                """{"lines":[{"id":"$LINK_SESSION","at":"2026-12-22T07:58:00.000000+00:00","kind":"move",
                   "todo_number":12,"text":"Moved Buy bread to Fri 25 Dec 17:00","change_id":"$LINK_SESSION",
                   "seq_before":6,"undone":false}]}""",
            "POST /api/todos/calendar/links/{id}/undo" to """{"changes":1,"todos":1,"removes_todos":0,"result":null}""",
            "GET /api/todos/views/{id}/run" to answer,
            "GET /api/todos/todos/{ref}" to """{"todo":$plants,"children":[$sub],"nudges":[]}""",
        )
}
