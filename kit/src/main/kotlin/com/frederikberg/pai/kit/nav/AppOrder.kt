package com.frederikberg.pai.kit.nav

/**
 * The person's order of apps: the `app_order` setting, one list of app ids with a line in it. The apps
 * before the line are shown directly, the ones after it further down. An id this phone has no app for
 * is skipped when drawing.
 */
object AppOrder {
    /** The entry that ends the apps shown directly. */
    const val LINE = "---"

    /** How many apps stand beside Home in the navigation bar. */
    const val MOST_FIRST = 3

    /** What a person who arranged nothing gets. */
    private val UNARRANGED = listOf(AppRegistry.SESSIONS, AppRegistry.TODOS, LINE)

    data class Arranged(
        /** Shown directly, in the person's order. */
        val pinned: List<AppEntry>,
        /** The ones named after the line, then whatever the order does not name, in the default order. */
        val more: List<AppEntry>,
    ) {
        val all: List<AppEntry> get() = pinned + more

        /** The ones in the navigation bar and large on Home: the first [MOST_FIRST] of [pinned]. */
        val first: List<AppEntry> get() = pinned.take(MOST_FIRST)

        /** Everything Home shows under More, an order arranged elsewhere with a longer pinned part included. */
        val rest: List<AppEntry> get() = pinned.drop(MOST_FIRST) + more
    }

    /**
     * [entries] in the person's [stored] order. An order without the line pins everything it names; an id
     * named on both sides is pinned.
     */
    fun arrange(
        stored: List<String>,
        entries: List<AppEntry>,
    ): Arranged {
        val order = stored.ifEmpty { UNARRANGED }
        val lineAt = order.indexOf(LINE)
        val above = unique(if (lineAt < 0) order else order.subList(0, lineAt))
        val below = unique(if (lineAt < 0) emptyList() else order.subList(lineAt + 1, order.size))
        val byId = entries.associateBy { it.id }
        val pinned = above.mapNotNull { byId[it] }
        val named = below.filter { it !in above }.mapNotNull { byId[it] }
        val placed = (pinned + named).map { it.id }.toSet()
        return Arranged(pinned, named + entries.filter { it.id !in placed })
    }

    private fun unique(ids: List<String>): List<String> = ids.filter { it != LINE }.distinct()
}
