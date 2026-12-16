package com.example.ui.calendar

import com.example.model.Task
import com.example.model.TaskKind

/**
 * How full a day is: the time the blocks actually take, and the time left in the day's window.
 *
 * Blocks that sit side by side are one stretch of time, not two, so the scheduled figure is the
 * union of their spans rather than their sum. The window is the part of the day a plan is made
 * in; on today it starts where he is now, and once the window is behind him there is no free time
 * left to report.
 */
object DayLoad {

    /** The part of a day a plan is made in. */
    const val WINDOW_START_MINUTES = 7 * 60
    const val WINDOW_END_MINUTES = 23 * 60

    data class Load(
        val scheduledMinutes: Int,
        val freeMinutes: Int,
        /** True when the whole window is already behind him. */
        val windowIsOver: Boolean
    )

    /** The spans of the timed entries on one day, in minutes past midnight. */
    fun spans(tasks: List<Task>): List<IntRange> =
        tasks.mapNotNull { task ->
            val start = TimelineLayout.startMinutes(task) ?: return@mapNotNull null
            val end = start + TimelineLayout.durationOf(task)
            start until end
        }

    fun of(tasks: List<Task>, isToday: Boolean, nowMinutes: Int): Load {
        if (isToday && nowMinutes >= WINDOW_END_MINUTES) {
            return Load(scheduledMinutes = 0, freeMinutes = 0, windowIsOver = true)
        }

        // Both figures cover the whole window, the blocks that are drawn and the time they leave
        // in it, so the two of them add up to the window and the scheduled figure is the union of
        // what is on screen. A window that started at the clock would make the figure disagree
        // with the blocks he can see.
        val clipped = spans(tasks)
            .map {
                maxOf(it.first, WINDOW_START_MINUTES) until minOf(it.last + 1, WINDOW_END_MINUTES)
            }
            .filter { it.first < it.last + 1 }

        val scheduled = mergedLength(clipped)
        return Load(
            scheduledMinutes = scheduled,
            freeMinutes = (WINDOW_END_MINUTES - WINDOW_START_MINUTES - scheduled).coerceAtLeast(0),
            windowIsOver = false
        )
    }

    /** The length of the union of [ranges], so overlapping blocks are counted once. */
    private fun mergedLength(ranges: List<IntRange>): Int {
        if (ranges.isEmpty()) return 0
        val sorted = ranges.sortedBy { it.first }
        var total = 0
        var start = sorted.first().first
        var end = sorted.first().last
        for (range in sorted.drop(1)) {
            if (range.first <= end + 1) {
                end = maxOf(end, range.last)
            } else {
                total += end - start + 1
                start = range.first
                end = range.last
            }
        }
        return total + (end - start + 1)
    }

    /** "4س 30د" / "4h 30m", with a bare unit when the other half is zero. */
    fun lengthLabel(minutes: Int, isArabic: Boolean): String {
        val hours = minutes / 60
        val mins = minutes % 60
        return when {
            hours == 0 -> if (isArabic) "${mins}د" else "${mins}m"
            mins == 0 -> if (isArabic) "${hours}س" else "${hours}h"
            else -> if (isArabic) "${hours}س ${mins}د" else "${hours}h ${mins}m"
        }
    }

    /**
     * The same figures with no words, for when the full line would not fit on one line:
     * "5س 15د · 10س 45د". A header line that wraps reads as a layout bug, so this is the fallback.
     */
    fun compactLine(tasks: List<Task>, isToday: Boolean, nowMinutes: Int, isArabic: Boolean): String? {
        if (spans(tasks).isEmpty()) return null
        val load = of(tasks, isToday, nowMinutes)
        if (load.windowIsOver) return if (isArabic) "اليوم خلص" else "Day done"
        return lengthLabel(load.scheduledMinutes, isArabic) + " · " +
            lengthLabel(load.freeMinutes, isArabic)
    }

    /** The quiet line under the date, or null when the day has nothing timed in it. */
    fun line(tasks: List<Task>, isToday: Boolean, nowMinutes: Int, isArabic: Boolean): String? {
        if (spans(tasks).isEmpty()) return null
        val load = of(tasks, isToday, nowMinutes)
        if (load.windowIsOver) return if (isArabic) "اليوم خلص" else "The day is done"
        val scheduled = lengthLabel(load.scheduledMinutes, isArabic)
        val free = lengthLabel(load.freeMinutes, isArabic)
        return if (isArabic) {
            "مجدول $scheduled · فاضي $free"
        } else {
            "Scheduled $scheduled · $free free"
        }
    }

    /** The length a new entry starts with: a task half an hour, an occasion a full one. */
    fun defaultDurationFor(kind: TaskKind): Int = if (kind == TaskKind.OCCASION) 60 else 30
}
