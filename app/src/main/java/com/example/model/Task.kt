package com.example.model

import java.util.Calendar
import java.util.UUID

enum class TaskPriority(val titleAr: String, val titleEn: String) {
    LOW("منخفضة", "Low"),
    MEDIUM("متوسطة", "Medium"),
    HIGH("عالية", "High")
}

/**
 * What a calendar entry is.
 *
 * A task is something he has to do: it can be completed and it counts in the day's progress. An
 * occasion is something that happens: it is shown at its time, it reminds him, and there is
 * nothing to tick off.
 */
enum class TaskKind(val titleAr: String, val titleEn: String) {
    TASK("مهمة", "Task"),
    OCCASION("مناسبة", "Occasion");

    companion object {
        fun fromName(name: String?): TaskKind =
            values().firstOrNull { it.name == name } ?: TASK
    }
}

enum class RecurrenceType(val titleAr: String, val titleEn: String) {
    NONE("لا يتكرر", "Does not repeat"),
    DAILY("كل يوم", "Every day"),
    CUSTOM("أيام محددة", "Chosen days"),
    WEEKLY("كل أسبوع", "Every week"),
    MONTHLY("كل شهر", "Every month");

    companion object {
        fun fromName(name: String?): RecurrenceType =
            values().firstOrNull { it.name == name } ?: NONE
    }
}

/** Where a repetition stops: never, after a number of times, or on a day. */
enum class RecurrenceEnd(val titleAr: String, val titleEn: String) {
    CONTINUOUS("مستمر", "Ongoing"),
    AFTER_COUNT("بعد عدد مرات", "After a number of times"),
    ON_DATE("بتاريخ", "On a date");

    companion object {
        fun fromName(name: String?): RecurrenceEnd =
            values().firstOrNull { it.name == name } ?: CONTINUOUS
    }
}

/**
 * Which occurrences an edit or a delete reaches.
 *
 * A repeating entry is one series of real entries, so changing or removing one of them asks which
 * he meant: the one in front of him, or that one and the ones still to come.
 */
enum class RecurrenceScope {
    THIS_ONLY,
    THIS_AND_AFTER
}

val ALL_WEEK_DAYS: Set<Int> = setOf(
    Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY,
    Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY
)

data class Task(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String = "",
    val dueDate: Long, // Real epoch milliseconds (start of day)
    val dueTime: String? = null, // Optional time string e.g. "09:30 AM" or "09:30 ص"
    /** How long the task occupies the day, in minutes. The calendar timeline uses it. */
    val durationMinutes: Int = 30,
    /**
     * The moment it turns late, in epoch milliseconds, when it has a deadline of its own. Null
     * means the scheduled time is the only thing that matters. The deadline never moves the
     * entry on the grid and never reschedules a reminder.
     */
    val deadlineAt: Long? = null,
    /** A task to finish, or an occasion to show and remind. Existing rows are tasks. */
    val kind: TaskKind = TaskKind.TASK,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val category: String = "عام",
    val recurrenceType: RecurrenceType = RecurrenceType.NONE,
    // Calendar.SUNDAY(1)..Calendar.SATURDAY(7). Always filled when recurrenceType != NONE.
    val recurrenceDays: Set<Int> = emptySet(),
    // All occurrences of one repeating task share the same seriesId.
    val seriesId: String? = null,
    /** Where the repetition stops. It only means something when the entry repeats. */
    val recurrenceEnd: RecurrenceEnd = RecurrenceEnd.CONTINUOUS,
    /** How many occurrences the series holds in all, the first one included. */
    val recurrenceCount: Int? = null,
    /** The last day an occurrence may fall on, for a series that ends on a date. */
    val recurrenceUntil: Long? = null,
    /**
     * Where this entry sits in its series, counted from one. Zero on an entry that does not
     * repeat, and on rows written before occurrences had a place of their own.
     */
    val occurrenceIndex: Int = 0
) {
    val isRecurring: Boolean get() = recurrenceType != RecurrenceType.NONE

    /** True when this entry is one of the occurrences of a series. */
    val isSeriesOccurrence: Boolean get() = seriesId != null && isRecurring

    /** An occasion is shown and reminded, never completed, so it never counts as done. */
    val isOccasion: Boolean get() = kind == TaskKind.OCCASION
}
