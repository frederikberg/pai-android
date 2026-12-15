package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.kit.nav.AppOrder

/**
 * Arranging the person's apps ([AppOrder]). The stored order is one list with a line in it; this
 * phone's start screen shows every app in that order, so the person moves apps and the line stays
 * where it is, which keeps what the same order means on a device that draws the line.
 */
object AppOrderEdit {
    /**
     * The sequence to store once the app at [index] of [arranged] (all apps in the order shown) moved
     * one place up or down; unchanged at either end.
     */
    fun move(
        arranged: AppOrder.Arranged,
        index: Int,
        up: Boolean,
    ): List<String> {
        val ids = arranged.all.map { it.id }.toMutableList()
        val to = if (up) index - 1 else index + 1
        if (index in ids.indices && to in ids.indices) ids.add(to, ids.removeAt(index))
        val lineAt = arranged.pinned.size
        return ids.take(lineAt) + AppOrder.LINE + ids.drop(lineAt)
    }

    /**
     * The setting's value once the person arranged what they see as [sequence]. An id the stored order
     * holds that this phone shows nothing for keeps its side of the line, after the ones seen here, so
     * an order arranged on another device is not lost.
     */
    fun reordered(
        stored: List<String>,
        sequence: List<String>,
    ): List<String> {
        val storedLine = stored.indexOf(AppOrder.LINE)
        val storedAbove = if (storedLine < 0) stored else stored.subList(0, storedLine)
        val storedBelow = if (storedLine < 0) emptyList() else stored.subList(storedLine + 1, stored.size)
        val at = sequence.indexOf(AppOrder.LINE)
        val above = if (at < 0) sequence else sequence.subList(0, at)
        val below = if (at < 0) emptyList() else sequence.subList(at + 1, sequence.size)

        fun unseen(ids: List<String>) = ids.filter { it != AppOrder.LINE && it !in sequence }
        return above + unseen(storedAbove) + AppOrder.LINE + below + unseen(storedBelow)
    }
}
