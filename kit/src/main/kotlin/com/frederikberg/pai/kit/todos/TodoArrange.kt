package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.TodoDefaultNudge
import com.frederikberg.pai.contract.TodoDefaultNudges
import com.frederikberg.pai.contract.TodoList
import com.frederikberg.pai.contract.TodoMember
import com.frederikberg.pai.contract.TodoPrefs
import com.frederikberg.pai.contract.TodoTag
import com.frederikberg.pai.contract.TodoView
import com.frederikberg.pai.contract.TodoViewDefaults
import com.frederikberg.pai.contract.TodosMe
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

private fun op(
    name: String,
    vararg fields: Pair<String, JsonElement?>,
) = JsonObject(mapOf<String, JsonElement>("op" to JsonPrimitive(name)) + fields.map { (k, v) -> k to (v ?: JsonNull) })

private fun text(value: String?): JsonElement = value?.let(::JsonPrimitive) ?: JsonNull

// ---- settings

/** Changes the settings that are named; a null [defaultList] is the person's own personal list. */
fun TodosStore.setPrefs(vararg fields: Pair<String, JsonElement>): String =
    submit(listOf(op("prefs.set", *fields)), "Changed the settings")

fun TodosStore.setDefaultNudges(nudges: TodoDefaultNudges): String =
    // The server replaces all three kinds at once.
    setPrefs("default_nudges" to ContractJson.encodeToJsonElement(TodoDefaultNudges.serializer(), nudges))

/** The three kinds of todos that can get reminders by themselves, each with up to [MOST] of them. */
enum class NudgeKind {
    Timed,
    Day,
    Deadline,
    ;

    fun of(nudges: TodoDefaultNudges): List<TodoDefaultNudge> =
        when (this) {
            Timed -> nudges.timed
            Day -> nudges.day
            Deadline -> nudges.deadline
        }

    /** [nudges] with this kind's reminders replaced: the one at [index] by [entry], or taken away when that is null. */
    fun with(
        nudges: TodoDefaultNudges,
        index: Int,
        entry: TodoDefaultNudge?,
    ): TodoDefaultNudges {
        val now = of(nudges).toMutableList()
        when {
            index !in now.indices -> entry?.let(now::add)
            entry == null -> now.removeAt(index)
            else -> now[index] = entry
        }
        val list = now.distinct().take(MOST)
        return when (this) {
            Timed -> nudges.copy(timed = list)
            Day -> nudges.copy(day = list)
            Deadline -> nudges.copy(deadline = list)
        }
    }

    companion object {
        const val MOST = 3
    }
}

// ---- lists

/** What may be done to a list's name, look and people. */
object ListRules {
    val ROLES = listOf("editor", "filer", "viewer", "owner")

    /** A shared list of the person's own: its name, its people and archiving it are theirs. */
    fun manages(list: TodoList) = list.kind == "shared" && list.role == "owner" && !list.locked

    fun styles(list: TodoList) = list.role == "owner" && !list.locked

    fun editsTags(list: TodoList?) = list?.canChange == true

    fun owners(list: TodoList) = list.members.filter { it.role == "owner" }

    /** The only owner can neither be removed nor made less. */
    fun isLastOwner(
        list: TodoList,
        member: TodoMember,
    ) = member.role == "owner" && owners(list).size <= 1

    fun others(
        list: TodoList,
        me: TodosMe?,
    ) = list.members.filter { it.principal != me?.principal }

    fun looksLikeEmail(text: String) = Regex("""^[^\s@]+@[^\s@]+\.[^\s@]+$""").matches(text.trim())
}

/** Makes a list only the person sees; returns its id, under which its page is found at once. */
fun TodosStore.createList(name: String): String {
    val id = newId()
    submit(
        listOf(
            op(
                "list.create",
                "id" to text(id),
                "name" to text(name.trim().take(NAME_MAX)),
                "kind" to text("shared"),
                "layout" to text("list"),
            ),
        ),
        "New list",
    )
    return id
}

/** Changes the look or the name of [list]; a null icon or color is the one its kind or name gives. */
fun TodosStore.updateList(
    list: TodoList,
    vararg fields: Pair<String, JsonElement>,
): String = submit(listOf(op("list.update", "id" to text(list.id), *fields)), "Changed a list")

fun TodosStore.renameList(
    list: TodoList,
    name: String,
): String? {
    val clean = name.trim().take(NAME_MAX)
    return if (clean.isEmpty() || clean == list.name) null else updateList(list, "name" to text(clean))
}

/** Puts [list] away for everybody on it. Its todos stay in it. */
fun TodosStore.archiveList(list: TodoList): String =
    submit(listOf(op("list.archive", "id" to text(list.id))), "Archived a list")

/** Gives the person with the id [user], or the one who signs in with [email], a [role] on [list]. */
fun TodosStore.share(
    list: TodoList,
    role: String,
    user: String? = null,
    email: String? = null,
): String =
    submit(
        listOf(
            op(
                "member.set",
                "list" to text(list.id),
                if (user != null) "user" to text(user) else "email" to text(email?.trim()),
                "role" to text(role),
            ),
        ),
        "Shared a list",
    )

fun TodosStore.setRole(
    list: TodoList,
    member: TodoMember,
    role: String,
): String =
    submit(
        listOf(
            op("member.set", "list" to text(list.id), "principal" to text(member.principal), "role" to text(role)),
        ),
        "Changed who may do what on a list",
    )

/** Takes [member] off [list]; the person themselves leaves it that way. */
fun TodosStore.removeMember(
    list: TodoList,
    member: TodoMember,
): String =
    submit(
        listOf(op("member.remove", "list" to text(list.id), "principal" to text(member.principal))),
        "Took someone off a list",
    )

// ---- tags

private fun tagOp(
    name: String,
    tag: TodoTag,
    vararg fields: Pair<String, JsonElement?>,
) = op(name, "list" to text(tag.listId), "name" to text(tag.name), *fields)

fun TodosStore.updateTag(
    tag: TodoTag,
    vararg set: Pair<String, JsonElement>,
): String = submit(listOf(tagOp("tag.update", tag, "set" to JsonObject(mapOf(*set)))), "Changed a tag")

/** A tag's name holds no space, as everywhere it is typed. */
fun TodosStore.renameTag(
    tag: TodoTag,
    name: String,
): String? {
    val clean = tagName(name)
    return if (clean.isEmpty() || clean == tag.name) null else updateTag(tag, "name" to text(clean))
}

fun tagName(typed: String): String =
    typed
        .trim()
        .trimStart('#', '@')
        .replace(Regex("\\s+"), "-")
        .take(NAME_MAX)

/** The todos of [tag] take [into] instead, and [tag] goes. */
fun TodosStore.mergeTag(
    tag: TodoTag,
    into: TodoTag,
): String =
    submit(
        listOf(
            op("tag.merge", "list" to text(tag.listId), "from" to text(tag.name), "into" to text(into.name)),
        ),
        "Merged two tags",
    )

fun TodosStore.deleteTag(tag: TodoTag): String = submit(listOf(tagOp("tag.delete", tag)), "Deleted a tag")

// ---- views

/** A view as its form has it. A null [icon] or [color] is the one the view's query or name gives. */
data class ViewForm(
    val name: String,
    val query: String,
    val icon: String? = null,
    val color: String? = null,
    val group: String = "none",
    val sort: String = "hand",
    val pinned: Boolean = true,
)

/** Makes the view [id], or changes the one that has it ([old]). What the form does not hold stays as it is. */
fun TodosStore.saveView(
    id: String,
    form: ViewForm,
    old: TodoView? = null,
    defaults: TodoViewDefaults? = null,
): String {
    val display =
        (old?.display ?: JsonObject(emptyMap())) - "color" +
            (form.color?.let { mapOf("color" to text(it)) } ?: emptyMap())
    val fields =
        listOf(
            "id" to text(id),
            "name" to text(form.name.trim().take(NAME_MAX)),
            "query" to text(form.query.trim()),
            "layout" to text(old?.layout ?: "list"),
            "icon" to text(form.icon),
            "display" to JsonObject(display),
            "group_by" to text(form.group),
            "sort" to text(form.sort),
            "pinned" to JsonPrimitive(form.pinned),
        ) +
            listOfNotNull(
                defaults?.let { "defaults" to ContractJson.encodeToJsonElement(TodoViewDefaults.serializer(), it) },
            )
    return submit(listOf(op("view.save", *fields.toTypedArray())), "Saved a view")
}

fun TodoView.form() =
    ViewForm(
        name,
        query,
        icon,
        (display["color"] as? JsonPrimitive)?.contentOrNull,
        groupBy,
        sort,
        pinned,
    )

fun TodosStore.deleteView(view: TodoView): String =
    submit(listOf(op("view.delete", "id" to text(view.id))), "Deleted a view")

fun TodosStore.moveView(
    view: TodoView,
    to: TodoPosition,
): String = submit(listOf(op("view.move", "id" to text(view.id), "position" to TodoOps.json(to))), "Moved a view")

/** Todos opens on the first favourite: [view] becomes that one. */
fun TodosStore.openOn(view: TodoView): String =
    submit(
        listOfNotNull(
            op(
                "view.save",
                "id" to text(view.id),
                "name" to text(view.name),
                "query" to text(view.query),
                "layout" to text(view.layout),
                "pinned" to JsonPrimitive(true),
            ).takeUnless { view.pinned },
            op("view.move", "id" to text(view.id), "position" to TodoOps.json(TodoPosition.First)),
        ),
        "Opens on another view",
    )

/**
 * What a view shows, as far as it can be put together without knowing the query language: one list or all, todos with
 * every tag of [tags], and the days they are planned for.
 */
data class ViewFilter(
    val list: String? = null,
    val tags: List<String> = emptyList(),
    val days: Days = Days.Any,
) {
    enum class Days(
        val query: String,
    ) {
        Any(""),
        Today("is:today"),
        Week("when:<=7d"),
        None("-has:when"),
    }

    val query: String get() =
        (listOfNotNull(list?.let { "list:${quoted(it)}" }) + tags.map { "tag:${quoted(it)}" } + days.query)
            .filter { it.isNotEmpty() }
            .joinToString(" ")

    companion object {
        private val WORD = Regex("""(?:[^\s"]|"[^"]*")+""")

        private fun quoted(name: String) = if (name.any { it.isWhitespace() }) "\"$name\"" else name

        /** [query] taken apart; null for one that says more than this can. */
        fun of(
            query: String,
            lists: List<TodoList>,
        ): ViewFilter? {
            var filter = ViewFilter()
            WORD.findAll(query).map { it.value }.forEach { word ->
                val value = word.substringAfter(':').removeSurrounding("\"")
                val days = Days.entries.firstOrNull { it.query == word }
                filter =
                    when {
                        days != null && filter.days == Days.Any -> filter.copy(days = days)
                        word.startsWith("tag:") && value != "none" -> filter.copy(tags = filter.tags + value)
                        word.startsWith("list:") && filter.list == null -> {
                            val list =
                                lists.firstOrNull { it.id == value }
                                    ?: lists.singleOrNull { it.name.equals(value, ignoreCase = true) }
                                    ?: return null
                            filter.copy(list = list.id)
                        }
                        else -> return null
                    }
            }
            return filter
        }
    }
}

private const val NAME_MAX = 80

// ---- what the person changed, before the server says it back

/**
 * The person's lists, tags, views and settings with what they changed here laid over them, so a name, a colour or a
 * new list shows at once and never steps back while `/me` is read again.
 */
val TodosState.mine: TodosMe?
    get() = me?.let { me -> drawn.flatMap { it.ops }.fold(me) { now, op -> now.with(op) } }

private fun TodosMe.with(op: JsonObject): TodosMe {
    fun list(change: (TodoList) -> TodoList): TodosMe {
        val id = op.text("id") ?: op.text("list")
        return copy(lists = lists.map { if (it.id == id) change(it) else it })
    }

    fun tag(change: (TodoTag) -> TodoTag?): TodosMe {
        val name = op.text("name") ?: op.text("from")
        return copy(
            tags = tags.mapNotNull { if (it.listId == op.text("list") && it.name == name) change(it) else it },
        )
    }
    return when (op.text("op")) {
        "prefs.set" -> copy(prefs = (prefs ?: TodoPrefs()).with(op))
        "list.create" -> {
            val id = op.text("id").orEmpty()
            if (lists.any { it.id == id }) {
                this
            } else {
                val self = TodoMember(principal, displayName, "owner")
                copy(lists = lists + TodoList(id, op.text("name").orEmpty(), "shared", "owner", members = listOf(self)))
            }
        }
        "list.update" ->
            list {
                it.copy(
                    name = op.text("name") ?: it.name,
                    layout = op.text("layout") ?: it.layout,
                    icon = if ("icon" in op) op.text("icon") else it.icon,
                    color = if ("color" in op) op.text("color") else it.color,
                    locked = if ("locked" in op) op.flag("locked") else it.locked,
                )
            }
        "list.archive" -> list { it.copy(archived = true) }
        // A person who is new on the list shows once the server has found them.
        "member.set" ->
            list { l ->
                l.copy(
                    members =
                        l.members.map {
                            if (it.principal == op.text("principal")) it.copy(role = op.text("role") ?: it.role) else it
                        },
                )
            }
        "member.remove" ->
            if (op.text("principal") == principal) {
                copy(lists = lists.filterNot { it.id == op.text("list") })
            } else {
                list { l -> l.copy(members = l.members.filterNot { it.principal == op.text("principal") }) }
            }
        "tag.update" -> {
            val set = op["set"] as? JsonObject ?: return this
            tag {
                it.copy(
                    name = set.text("name") ?: it.name,
                    color = if ("color" in set) set.text("color") else it.color,
                    quiet = if ("quiet" in set) set.flag("quiet") else it.quiet,
                )
            }
        }
        "tag.merge", "tag.delete" -> tag { null }
        "view.save" -> withView(op)
        "view.delete" -> copy(views = views.filterNot { it.id == op.text("id") })
        "view.move" -> {
            val moved = views.firstOrNull { it.id == op.text("id") } ?: return this
            val rest = views.filterNot { it.id == moved.id }.sortedBy { it.rank }
            val at =
                when (val to = op.position()) {
                    TodoPosition.First -> 0
                    is TodoPosition.Before -> rest.indexOfFirst { it.id == to.anchor }.coerceAtLeast(0)
                    is TodoPosition.After -> rest.indexOfFirst { it.id == to.anchor } + 1
                    else -> rest.size
                }
            copy(
                views =
                    (rest.take(at) + moved + rest.drop(at)).mapIndexed { index, view ->
                        view.copy(rank = "%05d".format(index))
                    },
            )
        }
        else -> this
    }
}

private fun TodoPrefs.with(op: JsonObject) =
    copy(
        timezone = op.text("timezone") ?: timezone,
        dayRollover = op.text("day_rollover") ?: dayRollover,
        defaultListId = if ("default_list" in op) op.text("default_list") else defaultListId,
        deadlineLeadDays = (op["deadline_lead_days"] as? JsonPrimitive)?.intOrNull ?: deadlineLeadDays,
        defaultNudges = op.read("default_nudges", TodoDefaultNudges.serializer()) ?: defaultNudges,
    )

private fun TodosMe.withView(op: JsonObject): TodosMe {
    val id = op.text("id").orEmpty()
    val old = views.firstOrNull { it.id == id } ?: TodoView(id, "", pinned = true, rank = "~")
    val next =
        old.copy(
            name = op.text("name") ?: old.name,
            query = op.text("query") ?: old.query,
            layout = op.text("layout") ?: old.layout,
            groupBy = op.text("group_by") ?: old.groupBy,
            sort = op.text("sort") ?: old.sort,
            pinned = if ("pinned" in op) op.flag("pinned") else old.pinned,
            icon = if ("icon" in op) op.text("icon") else old.icon,
            display = op["display"] as? JsonObject ?: old.display,
            defaults = op.read("defaults", TodoViewDefaults.serializer()) ?: old.defaults,
        )
    return copy(views = if (views.any { it.id == id }) views.map { if (it.id == id) next else it } else views + next)
}
