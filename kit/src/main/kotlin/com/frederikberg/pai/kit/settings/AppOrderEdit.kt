package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.kit.nav.AppOrder

/**
 * Arranging the person's apps ([AppOrder]). The stored order is one list with a line in it; this
 * phone's start screen shows every app in that order, so the person moves apps and the line stays
 * where it is, which keeps what the same order means on a device that draws the line.
 */
object AppOrderEdit {
    /**
     * [sequence] (the ids on screen with the line among them) after the entry [from] was dragged onto [over]; null when
     * that would leave more than [AppOrder.MOST_FIRST] apps above the line, which neither Home nor the bar can show.
     */
    fun dragged(
        sequence: List<String>,
        from: String,
        over: String,
    ): List<String>? {
        val at = sequence.indexOf(from)
        val to = sequence.indexOf(over)
        if (at < 0 || to < 0) return null
        val next = sequence.toMutableList().apply { add(to, removeAt(at)) }
        return next.takeIf { it.indexOf(AppOrder.LINE) <= AppOrder.MOST_FIRST }
    }

    /** What the list to arrange holds: the first apps, the line, the others; exactly what Home and the bar show. */
    fun shown(arranged: AppOrder.Arranged): List<String> =
        arranged.first.map { it.id } + AppOrder.LINE + arranged.rest.map { it.id }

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
