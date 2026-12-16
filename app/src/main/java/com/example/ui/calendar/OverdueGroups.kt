package com.example.ui.calendar

import com.example.model.Task
import com.example.util.DateTimeUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * The missed entries behind him, gathered so a series is one thing rather than a row of clones.
 *
 * Every missed day of a daily entry used to be a chip of its own, all with the same words and no
 * way to tell them apart. A series is now one chip that says how many are missed and when the
 * last one was; an entry that does not repeat keeps a chip of its own.
 */
internal data class OverdueGroup(
    val seriesId: String?,
    val title: String,
    /** The missed occurrences, most recently missed first. */
    val tasks: List<Task>
) {
    val isSeries: Boolean get() = seriesId != null

    /** The most recently missed occurrence: the one the red button acts on. */
    val newest: Task get() = tasks.first()

    val count: Int get() = tasks.size
}

/**
 * Folds the missed entries into one group per series, keeping the newest miss first, and puts
 * the newest missed occurrence of all at the front so the button acts on what he just missed.
 */
internal fun groupOverdue(tasks: List<Task>): List<OverdueGroup> {
    val groups = LinkedHashMap<String, OverdueGroup>()
    for (task in tasks) {
        val key = task.seriesId ?: ("one:" + task.id)
        val existing = groups[key]
        groups[key] = if (existing == null) {
            OverdueGroup(seriesId = task.seriesId, title = task.title, tasks = listOf(task))
        } else {
            existing.copy(tasks = existing.tasks + task)
        }
    }
    return groups.values.sortedByDescending { Deadlines.latenessOrder(it.newest) }
}

/**
 * "آخرها امبارح" / "last was yesterday": when the most recent miss of a series fell, said the way
 * he would say it.
 */
internal fun lastMissedLabel(day: Long, isArabic: Boolean, today: Long = DateTimeUtils.getTodayStartOfDay()): String {
    val start = DateTimeUtils.getStartOfDay(day)
    val yesterday = Calendar.getInstance().apply {
        timeInMillis = today
        add(Calendar.DAY_OF_MONTH, -1)
    }.timeInMillis
    return when {
        start == yesterday -> if (isArabic) "امبارح" else "yesterday"
        start == today -> if (isArabic) "النهاردة" else "today"
        else -> {
            val locale = if (isArabic) Locale("ar") else Locale.ENGLISH
            SimpleDateFormat("d MMMM", locale).format(java.util.Date(start))
        }
    }
}

/** The chip's one line for a series: what it is, how many are missed, and when the last one was. */
internal fun seriesChipText(group: OverdueGroup, isArabic: Boolean, today: Long): String {
    val when_ = lastMissedLabel(group.newest.dueDate, isArabic, today)
    return if (isArabic) {
        "${group.title} · ${group.count} · آخرها $when_"
    } else {
        "${group.title} · ${group.count} · last was $when_"
    }
}
