package com.frederikberg.pai.kit.quickactions

import kotlinx.serialization.Serializable

/** A link the person made a tile of: [icon] and [hue] are names the app draws from. */
@Serializable
data class LinkTile(
    val id: String,
    val name: String,
    val url: String,
    val icon: String,
    val hue: String,
)

/** One Todos view or list made into a tile; [key] is `v/<view>` or `l/<list>`. */
@Serializable
data class PageTile(
    val key: String,
    val name: String,
)

/** Where a tile sits. */
enum class Placement { Grid, More, Hidden }

/** One thing that can sit on the grid or under More; [key] names it in the arrangement. */
sealed interface QuickItem {
    val key: String

    data class Action(
        val action: QuickAction,
    ) : QuickItem {
        override val key: String get() = action.id
    }

    data class Link(
        val link: LinkTile,
    ) : QuickItem {
        override val key: String get() = "link:${link.id}"
    }

    data class Page(
        val page: PageTile,
    ) : QuickItem {
        override val key: String get() = "page:${page.key}"
    }
}

/**
 * The person's tiles: what is on the grid and under More, in their order, and the links and Todos pages they
 * added. Whatever is on neither list is hidden. [seen] names the built-in actions this arrangement has been
 * offered, so that one a later version adds arrives under More instead of hidden.
 */
@Serializable
data class QuickActionArrangement(
    val grid: List<String> = emptyList(),
    val more: List<String> = emptyList(),
    val links: List<LinkTile> = emptyList(),
    val pages: List<PageTile> = emptyList(),
    val seen: List<String> = emptyList(),
) {
    /** Everything there is, placed or not: the built-in actions, then what the person added. */
    fun library(): List<QuickItem> =
        QuickAction.entries.map(QuickItem::Action) + links.map(QuickItem::Link) + pages.map(QuickItem::Page)

    fun placement(key: String): Placement =
        when (key) {
            in grid -> Placement.Grid
            in more -> Placement.More
            else -> Placement.Hidden
        }

    /** The items of [placement] in their order; the hidden ones in the library's. */
    fun items(placement: Placement): List<QuickItem> {
        val all = library()
        if (placement == Placement.Hidden) return all.filter { this.placement(it.key) == Placement.Hidden }
        val byKey = all.associateBy { it.key }
        return (if (placement == Placement.Grid) grid else more).mapNotNull(byKey::get)
    }

    /** [key] put at the end of [placement]. */
    fun placed(
        key: String,
        placement: Placement,
    ): QuickActionArrangement =
        copy(
            grid = grid - key + listOfNotNull(key.takeIf { placement == Placement.Grid }),
            more = more - key + listOfNotNull(key.takeIf { placement == Placement.More }),
        )

    /**
     * The rows of the edit page in order: each placement's heading ([heading]) and then its items. A dragged
     * row changes its placement by crossing a heading.
     */
    fun rows(): List<String> = Placement.entries.flatMap { p -> listOf(heading(p)) + items(p).map { it.key } }

    /** The row [from] taken to where the row [over] is, in [rows]. */
    fun moved(
        from: String,
        over: String,
    ): QuickActionArrangement {
        val rows = rows().toMutableList()
        val at = rows.indexOf(from)
        val to = rows.indexOf(over)
        // The first heading has nothing above it to drop into.
        if (at < 0 || to <= 0) return this
        rows.add(to, rows.removeAt(at))

        fun section(placement: Placement): List<String> =
            rows.drop(rows.indexOf(heading(placement)) + 1).takeWhile { !it.startsWith(HEADING) }
        return copy(grid = section(Placement.Grid), more = section(Placement.More))
    }

    /** Adds [link] to the grid, or replaces the one with its id where it sits. */
    fun withLink(link: LinkTile): QuickActionArrangement {
        val item = QuickItem.Link(link)
        val known = links.any { it.id == link.id }
        val replaced = copy(links = if (known) links.map { if (it.id == link.id) link else it } else links + link)
        return if (known) replaced else replaced.placed(item.key, Placement.Grid)
    }

    fun withoutLink(id: String): QuickActionArrangement =
        copy(links = links.filter { it.id != id }).placed("link:$id", Placement.Hidden)

    /** Adds a Todos view or list to the grid; one added before only comes back onto it. */
    fun withPage(page: PageTile): QuickActionArrangement {
        val item = QuickItem.Page(page)
        val replaced = copy(pages = pages.filter { it.key != page.key } + page)
        return if (placement(item.key) == Placement.Grid) replaced else replaced.placed(item.key, Placement.Grid)
    }

    fun withoutPage(key: String): QuickActionArrangement =
        copy(pages = pages.filter { it.key != key }).placed("page:$key", Placement.Hidden)

    /** Without what no longer exists or stands twice, and with actions never offered before under More. */
    fun normalized(): QuickActionArrangement {
        val known = library().map { it.key }.toSet()
        val grid = grid.filter { it in known }.distinct()
        val more = more.filter { it in known && it !in grid }.distinct()
        val new = QuickAction.entries.map { it.id }.filter { it !in seen && it !in grid && it !in more }
        return copy(grid = grid, more = more + new, seen = QuickAction.entries.map { it.id })
    }

    companion object {
        private const val HEADING = "#"

        fun heading(placement: Placement): String = HEADING + placement.name

        val Standard =
            QuickActionArrangement(
                grid =
                    listOf(
                        QuickAction.UltraFast,
                        QuickAction.Camera,
                        QuickAction.Session,
                        QuickAction.NewTodo,
                        QuickAction.Todos,
                        QuickAction.Alarm,
                        QuickAction.Weather,
                    ).map { it.id },
                more =
                    listOf(
                        QuickAction.SearchTodos,
                        QuickAction.GoTo,
                        QuickAction.Desk,
                        QuickAction.OpenItems,
                        QuickAction.Usage,
                        QuickAction.PausePush,
                    ).map { it.id },
                seen = QuickAction.entries.map { it.id },
            )
    }
}

/** The address a link tile opens, from what was typed: a web address or an app link. Null for anything else. */
fun linkAddress(typed: String): String? {
    val text = typed.trim()
    if (text.isEmpty() || text.any(Char::isWhitespace)) return null
    val scheme =
        SCHEME
            .find(text)
            ?.groupValues
            ?.get(1)
            ?.lowercase()
    return when {
        scheme == null -> "https://$text".takeIf { '.' in text }
        scheme in REFUSED_SCHEMES -> null
        // "example.com:8080" reads as a scheme of letters and dots.
        '.' in scheme -> "https://$text"
        text.length == scheme.length + 1 -> null
        else -> text
    }
}

private val SCHEME = Regex("^([A-Za-z][A-Za-z0-9+.-]*):")

/** Schemes that run code or reach into this phone's files instead of opening a place. */
private val REFUSED_SCHEMES = setOf("javascript", "data", "file", "content", "intent")
