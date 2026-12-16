package com.example.ui.calendar

import com.example.model.Task
import com.example.util.DateTimeUtils

/**
 * When an entry is late.
 *
 * A deadline is a moment of its own: an entry whose hour has passed but whose deadline is still
 * ahead is not late, it is simply still running. Without a deadline the scheduled time decides,
 * as it always did, and an occasion is never late because it is something that happens rather
 * than something to finish.
 */
object Deadlines {

    fun isLate(task: Task, now: Long, todayStart: Long): Boolean {
        if (task.isCompleted || task.isOccasion) return false
        val deadline = task.deadlineAt
        if (deadline != null) return now > deadline
        return TimelineLayout.startMinutes(task) != null &&
            DateTimeUtils.getStartOfDay(task.dueDate) < todayStart
    }

    /** How late it is counted: its deadline when it has one, otherwise the day it was due. */
    fun latenessOrder(task: Task): Long =
        task.deadlineAt ?: (DateTimeUtils.getStartOfDay(task.dueDate) +
            (TimelineLayout.startMinutes(task) ?: 0) * 60_000L)

    /** "آخر معاد 18:30" / "Deadline 18:30", or null when the entry has none. */
    fun label(task: Task, isArabic: Boolean): String? {
        val deadline = task.deadlineAt ?: return null
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = deadline }
        val time = "%02d:%02d".format(
            cal.get(java.util.Calendar.HOUR_OF_DAY),
            cal.get(java.util.Calendar.MINUTE)
        )
        val sameDay = DateTimeUtils.getStartOfDay(deadline) ==
            DateTimeUtils.getStartOfDay(task.dueDate)
        val text = if (sameDay) time else {
            "%02d/%02d %s".format(
                cal.get(java.util.Calendar.DAY_OF_MONTH),
                cal.get(java.util.Calendar.MONTH) + 1,
                time
            )
        }
        return if (isArabic) "آخر معاد $text" else "Deadline $text"
    }
}
