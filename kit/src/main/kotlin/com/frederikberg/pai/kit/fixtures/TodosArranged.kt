package com.frederikberg.pai.kit.fixtures

import kotlinx.serialization.json.JsonObject

internal data class SampleList(
    val id: String,
    val name: String,
    val kind: String = "personal",
    val layout: String = "list",
    val color: String? = null,
    val icon: String? = null,
    val locked: Boolean = false,
    val archived: Boolean = false,
    /** Roles by principal. */
    val members: Map<String, String> = mapOf(TodosSample.PRINCIPAL to "owner"),
)

internal data class SampleTag(
    val id: String,
    val list: String,
    val name: String,
    val color: String? = null,
    val icon: String? = null,
    val quiet: Boolean = false,
)

internal data class SampleView(
    val id: String,
    val name: String,
    val builtin: String?,
    val layout: String,
    val query: String,
    val group: String = "none",
    val sort: String = "hand",
    val tree: String = "fold",
    val pinned: Boolean = true,
    val icon: String? = null,
    val display: JsonObject? = null,
)

/** The lists, tags, views and settings of the sample guest, and the ops that change them. */
internal data class TodosArranged(
    val lists: List<SampleList> = LISTS,
    val tags: List<SampleTag> =
        TodosSample.TAGS.mapIndexed { index, (name, list, color, icon) ->
            SampleTag(uuid(0xfe, index + 1), list.orEmpty(), name.orEmpty(), color, icon)
        },
    val views: List<SampleView> = VIEWS,
    /** The fields of the settings that were changed. */
    val prefs: JsonObject = JsonObject(emptyMap()),
) {
    /** Why the server would not take [op]; null when it would. */
    fun refusal(op: JsonObject): String? {
        val list = lists.firstOrNull { it.id == (op.str("id") ?: op.str("list")) }
        val owner = list?.members?.get(TodosSample.PRINCIPAL) == "owner"
        val lastOwner = list?.members?.filterValues { it == "owner" }?.keys == setOf(op.str("principal"))
        return when (op.str("op")) {
            "list.update", "list.archive" -> "Only an owner can do that.".takeUnless { owner }
            "member.set" ->
                when {
                    !owner -> "Only an owner can do that."
                    op.str("email") != null && op.str("email") != PARTNER_EMAIL ->
                        "no person signs in with that address"
                    lastOwner && op.str("role") != "owner" -> "a list keeps at least one owner"
                    else -> null
                }
            "member.remove" ->
                when {
                    !owner -> "Only an owner can do that."
                    lastOwner -> "a list keeps at least one owner"
                    else -> null
                }
            "tag.update" -> {
                val name = op.objectAt("set")?.str("name")
                val taken = tags.any { it.list == op.str("list") && it.name == name && it.name != op.str("name") }
                "the list has a tag '$name': merge into it".takeIf { taken }
            }
            else -> null
        }
    }

    /** This after [op]; null for an op that arranges nothing. */
    fun with(op: JsonObject): TodosArranged? {
        val id = op.str("id")
        return when (op.str("op")) {
            "prefs.set" -> copy(prefs = JsonObject(prefs + (op - "op")))
            "list.create" ->
                copy(
                    lists =
                        lists +
                            SampleList(
                                id.orEmpty(),
                                op.str("name").orEmpty(),
                                "shared",
                                op.str("layout") ?: "list",
                            ),
                )
            "list.update" ->
                list(id) {
                    it.copy(
                        name = op.str("name") ?: it.name,
                        layout = op.str("layout") ?: it.layout,
                        color = if ("color" in op) op.str("color") else it.color,
                        icon = if ("icon" in op) op.str("icon") else it.icon,
                        locked = op.flag("locked") ?: it.locked,
                    )
                }
            "list.archive" -> list(id) { it.copy(archived = true) }
            "member.set" ->
                list(
                    op.str("list"),
                ) { it.copy(members = it.members + (who(op) to op.str("role").orEmpty())) }
            "member.remove" -> list(op.str("list")) { it.copy(members = it.members - who(op)) }
            "tag.update" ->
                tag(op, op.str("name")) {
                    val set = op.objectAt("set") ?: JsonObject(emptyMap())
                    it.copy(
                        name = set.str("name") ?: it.name,
                        color = if ("color" in set) set.str("color") else it.color,
                        quiet = set.flag("quiet") ?: it.quiet,
                    )
                }
            "tag.merge" -> tag(op, op.str("from")) { null }
            "tag.delete" -> tag(op, op.str("name")) { null }
            "view.save" -> withView(op)
            "view.delete" -> copy(views = views.filterNot { it.id == id })
            "view.move" -> {
                val moved = views.firstOrNull { it.id == id } ?: return this
                val rest = views - moved
                val position = op.objectAt("position")
                val before = position?.str("before")?.let { a -> rest.indexOfFirst { it.id == a } }
                val after = position?.str("after")?.let { a -> rest.indexOfFirst { it.id == a } + 1 }
                val at = before ?: after ?: if (op.str("position") == "first") 0 else rest.size
                copy(views = rest.take(at) + moved + rest.drop(at))
            }
            else -> null
        }
    }

    private fun who(op: JsonObject) =
        op.str("principal") ?: op.str("user")?.let { "user:$it" } ?: TodosSample.PARTNER

    private fun list(
        id: String?,
        change: (SampleList) -> SampleList,
    ) = copy(lists = lists.map { if (it.id == id) change(it) else it })

    private fun tag(
        op: JsonObject,
        name: String?,
        change: (SampleTag) -> SampleTag?,
    ) = copy(tags = tags.mapNotNull { if (it.list == op.str("list") && it.name == name) change(it) else it })

    private fun withView(op: JsonObject): TodosArranged {
        val id = op.str("id").orEmpty()
        val old = views.firstOrNull { it.id == id } ?: SampleView(id, "", null, "list", "")
        val next =
            old.copy(
                name = op.str("name") ?: old.name,
                query = op.str("query") ?: old.query,
                layout = op.str("layout") ?: old.layout,
                group = op.str("group_by") ?: old.group,
                sort = op.str("sort") ?: old.sort,
                pinned = op.flag("pinned") ?: old.pinned,
                icon = if ("icon" in op) op.str("icon") else old.icon,
                display = op.objectAt("display") ?: old.display,
            )
        return copy(
            views =
                if (views.any { it.id == id }) {
                    views.map {
                        if (it.id ==
                            id
                        ) {
                            next
                        } else {
                            it
                        }
                    }
                } else {
                    views + next
                },
        )
    }

    companion object {
        const val PARTNER_EMAIL = "korbinian@example.com"

        fun nameOf(principal: String) =
            when (principal) {
                TodosSample.PRINCIPAL -> TodosSample.ME_NAME
                TodosSample.PARTNER -> TodosSample.PARTNER_NAME
                else -> principal
            }

        private fun both(
            mine: String,
            theirs: String,
        ) = mapOf(TodosSample.PRINCIPAL to mine, TodosSample.PARTNER to theirs)

        private val LISTS =
            listOf(
                SampleList(TodosFixtures.PERSONAL, "Persönlich"),
                SampleList(
                    TodosFixtures.HOUSEHOLD,
                    "Haushalt",
                    "shared",
                    color = "blue",
                    members = both("editor", "owner"),
                ),
                SampleList(TodosSample.GARDEN, "Garten & Balkon", color = "green"),
                SampleList(TodosSample.TRIP, "Südtirol-Reise", color = "orange"),
                SampleList(
                    TodosSample.SHOPPING,
                    "Einkaufsliste",
                    "shared",
                    layout = "checklist",
                    members = both("owner", "editor"),
                ),
                SampleList(TodosSample.WISHES, "Wünsche an den Betreuer", "issues", members = both("filer", "owner")),
            )

        private val VIEWS =
            listOf(
                SampleView(TodosFixtures.VIEW_TODAY, "Today", "today", "today", "is:today", "horizon", "when"),
                SampleView(TodosFixtures.VIEW_UPCOMING, "Upcoming", "upcoming", "agenda", "is:open", sort = "when"),
                SampleView(uuid(0xf0, 3), "All", "all", "list", "is:root", "horizon"),
                SampleView(uuid(0xf0, 4), "Chrono", "chrono", "list", "is:open", sort = "-created", tree = "flat"),
                SampleView(
                    TodosFixtures.VIEW_LOGBOOK,
                    "Logbook",
                    "logbook",
                    "log",
                    "is:done OR is:dropped",
                    sort = "-completed",
                ),
                SampleView(uuid(0xf0, 6), "Anrufe", null, "list", "tag:Anrufe"),
            )
    }
}
