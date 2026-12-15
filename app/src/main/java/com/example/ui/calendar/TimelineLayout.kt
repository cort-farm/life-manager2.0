package com.example.ui.calendar

import com.example.model.Task
import com.example.util.DateTimeUtils

/**
 * Where each task sits on the day's 24-hour timeline, and how overlapping tasks share the width.
 *
 * Kept out of the composable so the arithmetic can be tested: a task that starts at 09:30 and runs
 * 90 minutes must occupy 09:30 to 11:00, two tasks at the same hour must sit side by side instead
 * of on top of each other, and a task with no readable time must not appear on the grid at all.
 */
object TimelineLayout {

    const val HOURS_IN_DAY = 24
    const val DEFAULT_DURATION_MINUTES = 60
    const val MIN_DURATION_MINUTES = 15

    /** A task placed on the grid. Fractions are of the whole day (0f at midnight, 1f at the end). */
    data class Slot(
        val task: Task,
        val startMinutes: Int,
        val durationMinutes: Int,
        /** Which of the side-by-side columns this one takes, 0-based. */
        val column: Int,
        /** How many columns its overlap group needs. */
        val columns: Int
    ) {
        val endMinutes: Int get() = startMinutes + durationMinutes
    }

    /** Minutes from midnight for a task's "HH:mm", or null when it has no usable time. */
    fun startMinutes(task: Task): Int? {
        val parsed = DateTimeUtils.parseHourMinute(task.dueTime) ?: return null
        return (parsed.first * 60 + parsed.second).coerceIn(0, 24 * 60 - MIN_DURATION_MINUTES)
    }

    fun durationOf(task: Task): Int =
        task.durationMinutes.coerceAtLeast(MIN_DURATION_MINUTES)

    /**
     * Places the timed tasks, assigning side-by-side columns inside each group of tasks that
     * overlap. Tasks are laid out in start order so the columns stay stable as tasks are toggled.
     */
    fun place(tasks: List<Task>): List<Slot> {
        val timed = tasks.mapNotNull { task ->
            val start = startMinutes(task) ?: return@mapNotNull null
            Triple(task, start, durationOf(task))
        }.sortedWith(compareBy({ it.second }, { it.first.title }))

        val placed = mutableListOf<Slot>()
        var groupStart = 0
        while (groupStart < timed.size) {
            // Grow the group while each task starts before the group's furthest end.
            var groupEnd = timed[groupStart].second + timed[groupStart].third
            var groupStop = groupStart + 1
            while (groupStop < timed.size && timed[groupStop].second < groupEnd) {
                groupEnd = maxOf(groupEnd, timed[groupStop].second + timed[groupStop].third)
                groupStop++
            }
            val group = timed.subList(groupStart, groupStop)

            // Greedy column assignment inside the group.
            val columnEnds = mutableListOf<Int>()
            val assignments = group.map { (task, start, duration) ->
                val free = columnEnds.indexOfFirst { it <= start }
                val column = if (free >= 0) free else columnEnds.size
                if (free >= 0) columnEnds[free] = start + duration else columnEnds.add(start + duration)
                Triple(task, start, duration) to column
            }
            val columns = columnEnds.size
            assignments.forEach { (triple, column) ->
                placed.add(
                    Slot(
                        task = triple.first,
                        startMinutes = triple.second,
                        durationMinutes = triple.third,
                        column = column,
                        columns = columns
                    )
                )
            }
            groupStart = groupStop
        }
        return placed
    }

    /** Tasks with no readable time, which belong in the strip above the grid. */
    fun unscheduled(tasks: List<Task>): List<Task> =
        tasks.filter { startMinutes(it) == null }

    /** The next whole hour after [minutes] that has room, used when tapping an empty hour. */
    fun defaultStartMinutesFor(hour: Int): Int = (hour.coerceIn(0, 23)) * 60
}
