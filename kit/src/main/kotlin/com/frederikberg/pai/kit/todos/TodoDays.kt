package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoLogEntry
import com.frederikberg.pai.contract.TodoLogbookAnswer
import com.frederikberg.pai.contract.TodoUpcomingAnswer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** What a heading of the days ahead stands for: near days alone, then weeks, then months. */
sealed interface DaySpan {
    data object Late : DaySpan

    data class Day(
        val date: LocalDate,
    ) : DaySpan

    /** The week that begins on [from]. */
    data class Week(
        val from: LocalDate,
    ) : DaySpan

    data class Month(
        val month: YearMonth,
    ) : DaySpan

    /** Put off without a day. */
    data object Someday : DaySpan
}

/** A todo under a day. [ghost]: a later turn of a repeating one, not there to be ticked. */
data class DayRow(
    val key: String,
    val row: TodoRow,
    val ghost: Boolean = false,
    /** The time it was finished, in the logbook. */
    val entry: TodoLogEntry? = null,
)

data class DaySection(
    val span: DaySpan,
    val rows: List<DayRow>,
)

object TodoDays {
    /** So many days ahead have a heading each, and so many more are told apart by weeks. */
    private const val DAYS = 7L
    private const val WEEKS = 28L

    /**
     * The days ahead: what is [late], today, each of the next days, then weeks and months, and what was put off. A todo
     * stands under its day and once more under a deadline on another one. Only the open ones, and one just ticked
     * until its grace ends. A day changed here counts at once.
     */
    fun upcoming(
        answer: TodoUpcomingAnswer,
        late: List<Todo>,
        state: TodosState,
        today: LocalDate,
        weekStart: DayOfWeek,
    ): List<DaySection> {
        val rows =
            (late + answer.todos.values + state.created + state.newer.values)
                .distinctBy { it.id }
                .map { TodoRows.rowOf(it, state) }
                .filter { !it.done || it.justTicked }
        val placed = HashMap<DaySpan, MutableList<Pair<LocalDate, DayRow>>>()

        fun put(
            span: DaySpan,
            date: LocalDate,
            row: DayRow,
        ) = placed.getOrPut(span) { ArrayList() }.add(date to row)
        rows.forEach { row ->
            // A repeating todo that was just ticked holds its place too: its new day shows after the grace.
            val ticked = state.ticked[row.todo.id]?.day
            val day = (ticked ?: row.todo.whenDay?.date)?.let(::date)
            val due =
                row.todo.deadline
                    ?.date
                    ?.let(::date)
            val gone = listOfNotNull(day, due).filter { it < today }.minOrNull()
            when {
                gone != null -> put(DaySpan.Late, gone, DayRow("late/${row.todo.id}", row))
                day != null || due != null -> {
                    day?.let { put(spanOf(it, today, weekStart), it, DayRow("day/${row.todo.id}", row)) }
                    due?.takeIf { it != day }?.let {
                        put(spanOf(it, today, weekStart), it, DayRow("due/${row.todo.id}", row))
                    }
                }
                row.todo.someday -> put(DaySpan.Someday, today, DayRow("someday/${row.todo.id}", row))
            }
        }
        answer.days.flatMap { it.ghosts }.forEach { ghost ->
            val date = date(ghost.date) ?: return@forEach
            val span = spanOf(date, today, weekStart)
            // Beyond the near days every turn of a daily todo would only be noise.
            val todo = answer.todos[ghost.todoId]?.takeIf { span is DaySpan.Day } ?: return@forEach
            put(span, date, DayRow("ghost/$date/${todo.id}", TodoRows.rowOf(todo, state), ghost = true))
        }
        return placed
            .map { (span, found) ->
                DaySection(
                    span,
                    found
                        .sortedWith(
                            compareBy(
                                { it.second.ghost },
                                { it.first },
                                {
                                    it.second.row.todo.whenDay
                                        ?.time ?: "99"
                                },
                                { it.second.row.todo.rank },
                            ),
                        ).map { it.second },
                )
            }.sortedBy { order(it.span) }
    }

    /** What was finished, the newest day first; a repeating todo stands under every day it was done on. */
    fun logbook(
        answer: TodoLogbookAnswer,
        state: TodosState,
    ): List<DaySection> =
        answer.days.mapNotNull { day ->
            val rows =
                day.entries.mapNotNull { entry ->
                    answer.todos[entry.todoId]?.let {
                        DayRow(entry.completionId, TodoRows.rowOf(it, state), entry = entry)
                    }
                }
            date(day.date)?.takeIf { rows.isNotEmpty() }?.let { DaySection(DaySpan.Day(it), rows) }
        }

    private fun spanOf(
        date: LocalDate,
        today: LocalDate,
        weekStart: DayOfWeek,
    ): DaySpan =
        when {
            date <= today.plusDays(DAYS) -> DaySpan.Day(date)
            date <= today.plusDays(DAYS + WEEKS) ->
                DaySpan.Week(date.with(TemporalAdjusters.previousOrSame(weekStart)))
            else -> DaySpan.Month(YearMonth.from(date))
        }

    private fun order(span: DaySpan): String =
        when (span) {
            DaySpan.Late -> "0"
            is DaySpan.Day -> "1${span.date}"
            is DaySpan.Week -> "2${span.from}"
            is DaySpan.Month -> "3${span.month}"
            DaySpan.Someday -> "4"
        }

    private fun date(iso: String): LocalDate? = runCatching { LocalDate.parse(iso) }.getOrNull()
}
