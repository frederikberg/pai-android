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

    val routes: Map<String, String> =
        mapOf(
            "GET /api/todos/me" to
                """{"principal":"user:1","display_name":"Alex Example","seq":7,"actor_kind":"human","user_id":null,
                   "lists":[${list(PERSONAL, "Personal", "personal", "owner", 1)},
                            ${list(HOUSEHOLD, "Household", "shared", "editor", 1)}],
                   "views":[${view(VIEW_TODAY, "Today", "today", "today", "is:today", "a")},
                            ${view("00000000-0000-4000-8000-0000000000f4", "Upcoming", "upcoming", "agenda", "", "b")}],
                   "tags":[],"prefs":{"timezone":"Europe/Berlin","day_rollover":"03:30","default_list_id":"$PERSONAL"}}""",
            "POST /api/todos/query" to answer,
            "POST /api/todos/parse" to
                """{"title":"Buy milk","tokens":[],"fields":{},"clears":[],
                   "create_op":{"op":"todo.create","id":"00000000-0000-4000-8000-0000000000f8","title":"Buy milk"}}""",
            "POST /api/todos/apply" to """{"applied":1,"of":1,"replayed":false,"results":[],"todos":[],"events":[]}""",
            "GET /api/todos/events" to """{"events":[],"head":7,"reset":false}""",
        )

    val patterns: Map<String, String> =
        mapOf(
            "GET /api/todos/views/{id}/run" to answer,
            "GET /api/todos/todos/{ref}" to """{"todo":$plants,"children":[$sub],"nudges":[]}""",
        )
}
