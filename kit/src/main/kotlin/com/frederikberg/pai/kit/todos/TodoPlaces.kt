package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.TodosMe
import java.text.Normalizer

/** A place of Todos one can go to: a view, a list or a tag, by the key of its page. */
data class TodoPlace(
    val key: String,
    val name: String,
    val look: TodoIdentity,
    val kind: Kind,
    val count: Int? = null,
    /** How deep a tag sits under others that are listed; [short] is then its last part. */
    val depth: Int = 0,
    val short: String = name,
    val locked: Boolean = false,
    /** Why a view cannot be read any more. */
    val broken: String? = null,
) {
    enum class Kind { View, List, Tag }
}

/** Every place of the person, in their order. */
data class TodoPlaces(
    val favourites: List<TodoPlace> = emptyList(),
    val moreViews: List<TodoPlace> = emptyList(),
    val lists: List<TodoPlace> = emptyList(),
    val tags: List<TodoPlace> = emptyList(),
) {
    /**
     * The places whose name fits [typed], the best first: the whole name, its start, the start of a word in it, then
     * anywhere in it. Capitals and accents do not count.
     */
    fun find(typed: String): List<TodoPlace> {
        val needle = fold(typed)
        return (favourites + moreViews + lists + tags)
            .mapNotNull { place -> fit(fold(place.name), needle)?.let { it to place } }
            .sortedBy { it.first }
            .map { it.second }
    }

    companion object {
        fun of(
            me: TodosMe?,
            counts: Map<String, Int> = emptyMap(),
            broken: Map<String, String> = emptyMap(),
        ): TodoPlaces {
            val colors = TagColors(me?.tags.orEmpty())
            val views =
                me?.views.orEmpty().sortedBy { it.rank }.map { view ->
                    view.pinned to
                        TodoPlace(
                            "v/${view.id}",
                            view.name,
                            TodoLook.of(view, colors),
                            TodoPlace.Kind.View,
                            // A page of days shows other todos than the query counts.
                            counts[view.id].takeIf { view.isPlainList },
                            broken = broken[view.id],
                        )
                }
            val lists =
                me?.lists.orEmpty().filterNot { it.archived }.map {
                    TodoPlace(
                        "l/${it.id}",
                        it.name,
                        TodoLook.of(it),
                        TodoPlace.Kind.List,
                        it.counts.open,
                        locked = it.locked,
                    )
                }
            // Two lists' tags of one name are one page.
            val tags =
                me
                    ?.tags
                    .orEmpty()
                    .groupBy { it.name.lowercase() }
                    .toSortedMap()
            return TodoPlaces(
                views.filter { it.first }.map { it.second },
                views.filterNot { it.first }.map { it.second },
                lists,
                tags.map { (key, same) ->
                    val name = same.first().name
                    val parents = parents(key).filter { it in tags }
                    TodoPlace(
                        tagPage(name),
                        name,
                        TodoIdentity("hash", colors.of(name)),
                        TodoPlace.Kind.Tag,
                        same.sumOf { it.openCount },
                        depth = parents.size,
                        short = parents.lastOrNull()?.let { name.drop(it.length + 1) } ?: name,
                    )
                },
            )
        }

        private fun parents(name: String): List<String> =
            name.indices.filter { name[it] == '/' }.map { name.take(it) }

        private val ACCENTS = Regex("\\p{Mn}+")

        private fun fold(text: String) =
            Normalizer.normalize(text.trim().lowercase(), Normalizer.Form.NFD).replace(ACCENTS, "")

        private fun fit(
            name: String,
            needle: String,
        ): Int? {
            val at = Regex(Regex.escape(needle)).findAll(name).map { it.range.first }.toList()
            return when {
                name == needle -> 0
                at.isEmpty() -> null
                at.first() == 0 -> 1
                at.any { name[it - 1] in " /-_" } -> 2
                else -> 3
            }
        }
    }
}
