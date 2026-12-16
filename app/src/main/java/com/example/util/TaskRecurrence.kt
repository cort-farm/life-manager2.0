package com.example.util

import com.example.model.ALL_WEEK_DAYS
import com.example.model.RecurrenceEnd
import com.example.model.RecurrenceType
import com.example.model.Task
import java.util.Calendar

object TaskRecurrence {

    /**
     * How many occurrences are ever worked out at once. A series that never ends is looked at a
     * year ahead, not to the end of time; the cap keeps a bad rule from spinning.
     */
    const val MAX_OCCURRENCES = 1000

    /** Days of week (Calendar.SUNDAY..SATURDAY) a task repeats on, derived from its type. */
    fun effectiveDays(type: RecurrenceType, chosenDays: Set<Int>, anchorDate: Long): Set<Int> =
        when (type) {
            RecurrenceType.NONE -> emptySet()
            RecurrenceType.DAILY -> ALL_WEEK_DAYS
            RecurrenceType.WEEKLY -> setOf(dayOfWeek(anchorDate))
            // A month is not a weekday: the anchor day of the month is kept instead.
            RecurrenceType.MONTHLY -> emptySet()
            RecurrenceType.CUSTOM -> chosenDays
        }

    fun dayOfWeek(date: Long): Int {
        val cal = Calendar.getInstance()
        cal.timeInMillis = date
        return cal.get(Calendar.DAY_OF_WEEK)
    }

    /** First day strictly after [fromDate] whose weekday is in [days]; null if [days] is empty. */
    fun nextOccurrenceAfter(fromDate: Long, days: Set<Int>): Long? {
        if (days.isEmpty()) return null
        val cal = Calendar.getInstance()
        cal.timeInMillis = DateTimeUtils.getStartOfDay(fromDate)
        repeat(7) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
            if (cal.get(Calendar.DAY_OF_WEEK) in days) return cal.timeInMillis
        }
        return null
    }

    /** [date] itself if its weekday is in [days], otherwise the next matching day. */
    fun firstOccurrenceOnOrAfter(date: Long, days: Set<Int>): Long {
        val start = DateTimeUtils.getStartOfDay(date)
        if (days.isEmpty() || dayOfWeek(start) in days) return start
        return nextOccurrenceAfter(start, days) ?: start
    }

    /**
     * Every day the series falls on, starting with [startDay], worked out in the phone's own
     * calendar so a day keeps its wall clock across a clock change.
     *
     * Days are added one calendar day at a time rather than 24 hours at a time: the entry keeps
     * its hour on the day the clocks move, and a monthly repeat on the 31st simply has no
     * occurrence in a month without a 31st instead of sliding to the 1st.
     *
     * [windowEndDay] stops an endless series at the last day worth writing down.
     */
    fun occurrenceDays(
        startDay: Long,
        type: RecurrenceType,
        days: Set<Int>,
        end: RecurrenceEnd = RecurrenceEnd.CONTINUOUS,
        count: Int? = null,
        untilDay: Long? = null,
        windowEndDay: Long = Long.MAX_VALUE
    ): List<Long> {
        val start = DateTimeUtils.getStartOfDay(startDay)
        if (type == RecurrenceType.NONE) return listOf(start)

        val lastDay = if (end == RecurrenceEnd.ON_DATE) {
            untilDay?.let { DateTimeUtils.getStartOfDay(it) }
        } else {
            null
        }
        val total = if (end == RecurrenceEnd.AFTER_COUNT) {
            (count ?: 1).coerceIn(1, MAX_OCCURRENCES)
        } else {
            MAX_OCCURRENCES
        }

        val out = ArrayList<Long>()
        fun full(day: Long): Boolean =
            out.size >= total ||
                (lastDay != null && day > lastDay) ||
                day > windowEndDay ||
                out.size >= MAX_OCCURRENCES

        when (type) {
            RecurrenceType.DAILY -> {
                val cal = Calendar.getInstance()
                cal.timeInMillis = start
                while (!full(cal.timeInMillis)) {
                    out.add(cal.timeInMillis)
                    cal.add(Calendar.DAY_OF_MONTH, 1)
                }
            }

            RecurrenceType.WEEKLY -> {
                val cal = Calendar.getInstance()
                cal.timeInMillis = start
                while (!full(cal.timeInMillis)) {
                    out.add(cal.timeInMillis)
                    cal.add(Calendar.DAY_OF_MONTH, 7)
                }
            }

            RecurrenceType.CUSTOM -> {
                val cal = Calendar.getInstance()
                cal.timeInMillis = start
                while (!full(cal.timeInMillis)) {
                    if (cal.get(Calendar.DAY_OF_WEEK) in days) out.add(cal.timeInMillis)
                    cal.add(Calendar.DAY_OF_MONTH, 1)
                }
            }

            RecurrenceType.MONTHLY -> {
                val anchor = Calendar.getInstance().apply { timeInMillis = start }
                    .get(Calendar.DAY_OF_MONTH)
                var month = 0
                while (month < MAX_OCCURRENCES) {
                    val cal = Calendar.getInstance()
                    cal.timeInMillis = start
                    cal.set(Calendar.DAY_OF_MONTH, 1)
                    cal.add(Calendar.MONTH, month)
                    // The same day of the month, or nothing: a 31st in a 30-day month is skipped
                    // rather than drifting to the 1st.
                    cal.set(Calendar.DAY_OF_MONTH, anchor)
                    if (cal.get(Calendar.DAY_OF_MONTH) != anchor) {
                        month++
                        continue
                    }
                    if (full(cal.timeInMillis)) break
                    out.add(cal.timeInMillis)
                    month++
                }
            }

            RecurrenceType.NONE -> Unit
        }
        return out
    }

    /** The wall-clock moment [timeString] means on [day], or null when it has no readable time. */
    fun momentOn(day: Long, timeString: String?): Long? {
        val parsed = DateTimeUtils.parseHourMinute(timeString) ?: return null
        return Calendar.getInstance().apply {
            timeInMillis = DateTimeUtils.getStartOfDay(day)
            set(Calendar.HOUR_OF_DAY, parsed.first)
            set(Calendar.MINUTE, parsed.second)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /**
     * A deadline carried over to another occurrence: the same distance from the occurrence's own
     * start, measured on the clock rather than in milliseconds, so a clock change does not move
     * it by an hour.
     */
    fun deadlineFor(task: Task, occurrenceDay: Long): Long? {
        val deadline = task.deadlineAt ?: return null
        val from = momentOn(task.dueDate, task.dueTime) ?: DateTimeUtils.getStartOfDay(task.dueDate)
        val to = momentOn(occurrenceDay, task.dueTime) ?: DateTimeUtils.getStartOfDay(occurrenceDay)
        return to + (deadline - from)
    }
}
