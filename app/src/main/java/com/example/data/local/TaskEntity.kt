package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.RecurrenceEnd
import com.example.model.RecurrenceType
import com.example.model.Task
import com.example.model.TaskKind
import com.example.model.TaskPriority

enum class SyncStatus {
    SYNCED,
    PENDING_SYNC,
    PENDING_DELETE
}

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val description: String = "",
    val dueDate: Long,
    val dueTime: String? = null,
    /** How long the task occupies the day, in minutes. Used by the calendar timeline. */
    val durationMinutes: Int = 30,
    /**
     * The moment this entry turns late, in epoch milliseconds. Null when it has no deadline, in
     * which case the scheduled time decides. It never moves the entry on the grid.
     */
    val deadlineAt: Long? = null,
    /** TASK or OCCASION. Rows written before this column existed read back as TASK. */
    val kind: String = "TASK",
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val priority: String = "MEDIUM",
    val category: String = "عام",
    val syncStatus: String = SyncStatus.PENDING_SYNC.name,
    val recurrenceType: String = "NONE",
    val recurrenceDays: String = "", // comma separated Calendar day numbers, e.g. "1,4,5"
    val seriesId: String? = null,
    /** CONTINUOUS, AFTER_COUNT or ON_DATE. */
    val recurrenceEnd: String = "CONTINUOUS",
    /** How many occurrences the series holds in all, the first one included. */
    val recurrenceCount: Int? = null,
    /** The last day an occurrence may fall on. */
    val recurrenceUntil: Long? = null,
    /** Where this entry sits in its series, from one. Zero when it does not repeat. */
    val occurrenceIndex: Int = 0
)

fun parseRecurrenceDays(csv: String?): Set<Int> =
    csv.orEmpty().split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..7 }.toSet()

fun Set<Int>.toRecurrenceCsv(): String = sorted().joinToString(",")

fun TaskEntity.toDomain(): Task = Task(
    id = id,
    title = title,
    description = description,
    dueDate = dueDate,
    dueTime = dueTime,
    durationMinutes = durationMinutes,
    deadlineAt = deadlineAt,
    kind = TaskKind.fromName(kind),
    isCompleted = isCompleted,
    createdAt = createdAt,
    completedAt = completedAt,
    priority = try {
        TaskPriority.valueOf(priority)
    } catch (_: Exception) {
        TaskPriority.MEDIUM
    },
    category = category,
    recurrenceType = RecurrenceType.fromName(recurrenceType),
    recurrenceDays = parseRecurrenceDays(recurrenceDays),
    seriesId = seriesId,
    recurrenceEnd = RecurrenceEnd.fromName(recurrenceEnd),
    recurrenceCount = recurrenceCount,
    recurrenceUntil = recurrenceUntil,
    occurrenceIndex = occurrenceIndex
)

fun Task.toEntity(
    syncStatus: SyncStatus = SyncStatus.PENDING_SYNC,
    updatedAt: Long = System.currentTimeMillis()
): TaskEntity = TaskEntity(
    id = id,
    title = title,
    description = description,
    dueDate = dueDate,
    dueTime = dueTime,
    durationMinutes = durationMinutes,
    deadlineAt = deadlineAt,
    kind = kind.name,
    isCompleted = isCompleted,
    createdAt = createdAt,
    completedAt = completedAt,
    updatedAt = updatedAt,
    priority = priority.name,
    category = category,
    syncStatus = syncStatus.name,
    recurrenceType = recurrenceType.name,
    recurrenceDays = recurrenceDays.toRecurrenceCsv(),
    seriesId = seriesId,
    recurrenceEnd = recurrenceEnd.name,
    recurrenceCount = recurrenceCount,
    recurrenceUntil = recurrenceUntil,
    occurrenceIndex = occurrenceIndex
)
