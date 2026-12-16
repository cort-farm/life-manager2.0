package com.example.data

import com.example.data.local.RecurrenceSkipDao
import com.example.data.local.RecurrenceSkipEntity
import com.example.data.local.SyncStatus
import com.example.data.local.SyncTombstoneDao
import com.example.data.local.SyncTombstoneEntity
import com.example.data.local.TaskDao
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.model.RecurrenceEnd
import com.example.model.RecurrenceScope
import com.example.model.Task
import com.example.util.DateTimeUtils
import com.example.util.TaskRecurrence
import java.util.Calendar
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Tasks and calendar entries on disk, including the occurrences of a repeating entry.
 *
 * A repeating entry is one series of ordinary entries: each occurrence is a row of its own, so it
 * can be completed, moved, stretched, given a deadline or reminded about without touching its
 * siblings. The series keeps the rule on its first occurrence and the rows are filled in ahead of
 * the day they fall on, so the calendar can draw a week or a month before it arrives.
 */
class RoomTaskRepository(
    private val taskDao: TaskDao,
    private val syncTombstoneDao: SyncTombstoneDao? = null,
    private val skipDao: RecurrenceSkipDao? = null,
    /** How far ahead occurrences are written, in days, when nothing further is asked for. */
    private val aheadDays: Int = 120,
    /** How far back a series is filled in, so a past week still shows what fell in it. */
    private val behindDays: Int = 45
) : TaskRepository {

    override fun getTasks(): Flow<List<Task>> {
        return taskDao.getAllTasks().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun addTask(task: Task) {
        taskDao.insertTask(
            task.toEntity(
                syncStatus = SyncStatus.PENDING_SYNC,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    override suspend fun updateTask(task: Task) {
        val existing = taskDao.getTaskById(task.id)
        val createdAt = existing?.createdAt ?: task.createdAt
        val entity = task.copy(createdAt = createdAt).toEntity(
            syncStatus = SyncStatus.PENDING_SYNC,
            updatedAt = System.currentTimeMillis()
        )
        taskDao.updateTask(entity)
    }

    override suspend fun deleteTask(taskId: String) {
        taskDao.deleteTaskById(taskId)
        syncTombstoneDao?.insertTombstone(
            SyncTombstoneEntity(
                entityType = "TASK",
                entityId = taskId
            )
        )
    }

    override suspend fun toggleTaskCompletion(taskId: String) {
        val entity = taskDao.getTaskById(taskId) ?: return
        val willBeCompleted = !entity.isCompleted
        val completedAt = if (willBeCompleted) System.currentTimeMillis() else null
        val updatedAt = System.currentTimeMillis()

        // Every occurrence is already written down, so finishing one changes nothing but itself:
        // tomorrow's occurrence is not created here and the day after is not disturbed.
        taskDao.updateTaskCompletion(
            id = taskId,
            isCompleted = willBeCompleted,
            completedAt = completedAt,
            updatedAt = updatedAt,
            syncStatus = SyncStatus.PENDING_SYNC.name
        )
    }

    // ── a repeating series ─────────────────────────────────────────────────

    /** Where an entry sits in its series. Rows written before occurrences had a place count as
     *  the first one, which is what they were. */
    private fun indexOf(task: Task): Int = task.occurrenceIndex.takeIf { it > 0 } ?: 1

    private fun addDays(from: Long, days: Int): Long = Calendar.getInstance().apply {
        timeInMillis = DateTimeUtils.getStartOfDay(from)
        add(Calendar.DAY_OF_MONTH, days)
    }.timeInMillis

    /**
     * Writes down every occurrence of every series up to [untilDay] (and at least a few months
     * ahead), skipping the places he cleared and never touching a row that already exists.
     */
    override suspend fun materializeOccurrences(untilDay: Long) {
        val today = DateTimeUtils.getTodayStartOfDay()
        val windowEnd = maxOf(untilDay, addDays(today, aheadDays))
        val windowStart = addDays(today, -behindDays)
        val rows = taskDao.getAllTasksSync()
            .filter { it.syncStatus != SyncStatus.PENDING_DELETE.name }
            .map { it.toDomain() }
        val series = rows.filter { it.seriesId != null && it.isRecurring }
            .groupBy { it.seriesId!! }
        if (series.isEmpty()) return

        val skips = skipDao?.getAllSkips().orEmpty().groupBy { it.seriesId }
        val now = System.currentTimeMillis()

        for ((seriesId, members) in series) {
            val head = members.minWithOrNull(compareBy({ indexOf(it) }, { it.dueDate })) ?: continue
            // The rule lives on the first occurrence, but what a new occurrence looks like is
            // what the latest one looks like: an edit to this one and the ones after it carries
            // forward rather than snapping back to how the series started.
            val template = members.maxWithOrNull(compareBy({ indexOf(it) }, { it.dueDate })) ?: head
            val slots = TaskRecurrence.occurrenceDays(
                startDay = head.dueDate,
                type = head.recurrenceType,
                days = head.recurrenceDays,
                end = head.recurrenceEnd,
                count = head.recurrenceCount,
                untilDay = head.recurrenceUntil,
                windowEndDay = windowEnd
            )
            val skipped = skips[seriesId].orEmpty().map { it.occurrenceIndex }.toSet()
            val takenIndexes = members.map { indexOf(it) }.toMutableSet()
            val takenDays = members.map { DateTimeUtils.getStartOfDay(it.dueDate) }.toMutableSet()
            val headIndex = indexOf(head)

            val created = ArrayList<Task>()
            slots.forEachIndexed { position, day ->
                val index = headIndex + position
                val start = DateTimeUtils.getStartOfDay(day)
                if (index in skipped || index in takenIndexes || start in takenDays) return@forEachIndexed
                // A day already behind him is history: a series does not fill in its own past.
                if (start < windowStart) return@forEachIndexed
                val occurrence = template.copy(
                    id = UUID.randomUUID().toString(),
                    dueDate = start,
                    deadlineAt = TaskRecurrence.deadlineFor(template, start),
                    isCompleted = false,
                    completedAt = null,
                    createdAt = now,
                    occurrenceIndex = index
                )
                created.add(occurrence)
                takenIndexes.add(index)
                takenDays.add(start)
            }
            if (created.isNotEmpty()) {
                taskDao.insertTasks(
                    created.map {
                        it.toEntity(syncStatus = SyncStatus.PENDING_SYNC, updatedAt = now)
                    }
                )
            }

            // The rule may now stop earlier than the rows that are already written: a series
            // that was shortened does not keep the occurrences it no longer has.
            if (head.recurrenceEnd != RecurrenceEnd.CONTINUOUS) {
                val whole = TaskRecurrence.occurrenceDays(
                    startDay = head.dueDate,
                    type = head.recurrenceType,
                    days = head.recurrenceDays,
                    end = head.recurrenceEnd,
                    count = head.recurrenceCount,
                    untilDay = head.recurrenceUntil,
                    windowEndDay = Long.MAX_VALUE
                )
                val lastIndex = headIndex + whole.size - 1
                members.filter { indexOf(it) > lastIndex && !it.isCompleted }
                    .forEach { deleteTask(it.id) }
            }
        }
    }

    /**
     * Saves an entry. A change to one occurrence of a repeating entry reaches the ones after it
     * only when he said so; what is already done stays done, and the series is filled in again
     * from this occurrence onwards under the new rule.
     */
    override suspend fun updateTaskScoped(task: Task, scope: RecurrenceScope) {
        if (scope == RecurrenceScope.THIS_ONLY || !task.isSeriesOccurrence) {
            updateTask(task)
            return
        }
        val seriesId = task.seriesId!!
        val rows = taskDao.getSeries(seriesId).map { it.toDomain() }
        val head = rows.minWithOrNull(compareBy({ indexOf(it) }, { it.dueDate }))
        val fromIndex = indexOf(task)
        val now = System.currentTimeMillis()

        // Where the series stops is a property of the series, so it is written on its first
        // occurrence even when he edited a later one.
        if (head != null && head.id != task.id) {
            taskDao.updateTask(
                head.copy(
                    recurrenceType = task.recurrenceType,
                    recurrenceDays = task.recurrenceDays,
                    recurrenceEnd = task.recurrenceEnd,
                    recurrenceCount = task.recurrenceCount,
                    recurrenceUntil = task.recurrenceUntil
                ).toEntity(syncStatus = SyncStatus.PENDING_SYNC, updatedAt = now)
            )
        }

        // The occurrences still ahead are rewritten from the new rule rather than patched.
        rows.filter { indexOf(it) > fromIndex && !it.isCompleted }
            .forEach { deleteTask(it.id) }

        updateTask(task.copy(occurrenceIndex = fromIndex))
        materializeOccurrences(0L)
    }

    /**
     * Removes an entry. One occurrence on its own leaves a note behind so the series does not put
     * it back; this one and those after it stops the series the day before.
     *
     * Returns everything it removed, so the caller can offer the way back.
     */
    override suspend fun deleteTaskScoped(taskId: String, scope: RecurrenceScope): List<Task> {
        val task = taskDao.getTaskById(taskId)?.toDomain()
        if (task == null) return emptyList()
        if (scope == RecurrenceScope.THIS_ONLY || !task.isSeriesOccurrence) {
            if (scope == RecurrenceScope.THIS_ONLY && task.isSeriesOccurrence) {
                skipDao?.insertSkip(RecurrenceSkipEntity(task.seriesId!!, indexOf(task)))
            }
            deleteTask(taskId)
            return listOf(task)
        }

        val seriesId = task.seriesId!!
        val rows = taskDao.getSeries(seriesId).map { it.toDomain() }
        val fromIndex = indexOf(task)
        val removed = rows.filter { indexOf(it) >= fromIndex }.sortedBy { indexOf(it) }
        val survivors = rows.filter { indexOf(it) < fromIndex }
        removed.forEach { deleteTask(it.id) }

        // The series ends on the last occurrence he kept.
        val head = survivors.minWithOrNull(compareBy({ indexOf(it) }, { it.dueDate }))
        if (head != null && survivors.isNotEmpty()) {
            val lastDay = survivors.maxOf { DateTimeUtils.getStartOfDay(it.dueDate) }
            taskDao.updateTask(
                head.copy(
                    recurrenceEnd = RecurrenceEnd.ON_DATE,
                    recurrenceUntil = lastDay,
                    recurrenceCount = null
                ).toEntity(syncStatus = SyncStatus.PENDING_SYNC, updatedAt = System.currentTimeMillis())
            )
        }
        return removed
    }
}
