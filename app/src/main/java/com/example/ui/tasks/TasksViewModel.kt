package com.example.ui.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppContainer
import com.example.data.TaskRepository
import com.example.model.RecurrenceEnd
import com.example.model.RecurrenceScope
import com.example.model.RecurrenceType
import com.example.model.Task
import com.example.model.TaskKind
import com.example.model.TaskPriority
import com.example.ui.celebration.CelebrationCenter
import com.example.ui.celebration.CelebrationKind
import com.example.util.DateTimeUtils
import com.example.util.TaskRecurrence
import java.util.Calendar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class TaskFilter(val titleAr: String, val titleEn: String) {
    TODAY("اليوم", "Today"),
    ALL("الكل", "All")
}

data class TaskGroup(
    val titleAr: String,
    val titleEn: String,
    val tasks: List<Task>,
    val isCollapsible: Boolean = false,
    val isInitiallyCollapsed: Boolean = false
)

data class TasksUiState(
    val allTasks: List<Task> = emptyList(),
    val displayedTasks: List<Task> = emptyList(),
    val groupedTasks: List<TaskGroup> = emptyList(),
    val selectedFilter: TaskFilter = TaskFilter.TODAY,
    val todayCompletedCount: Int = 0,
    val todayTotalCount: Int = 0,
    val overdueCount: Int = 0,
    // Ids ticked for bulk delete. Selection mode is on whenever this is not empty.
    val selectedTaskIds: Set<String> = emptySet()
) {
    val isSelectionMode: Boolean get() = selectedTaskIds.isNotEmpty()
}

class TasksViewModel(
    private val repository: TaskRepository = AppContainer.taskRepository,
    private val startOfToday: () -> Long = { DateTimeUtils.getTodayStartOfDay() },
    private val dayCheckIntervalMs: Long = 60_000L
) : ViewModel() {

    private val _selectedFilter = MutableStateFlow(TaskFilter.TODAY)
    val selectedFilter: StateFlow<TaskFilter> = _selectedFilter.asStateFlow()

    private val _taskToDelete = MutableStateFlow<Task?>(null)
    val taskToDelete: StateFlow<Task?> = _taskToDelete.asStateFlow()

    private val _taskToEdit = MutableStateFlow<Task?>(null)
    val taskToEdit: StateFlow<Task?> = _taskToEdit.asStateFlow()

    private val _selectedTaskIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedTaskIds: StateFlow<Set<String>> = _selectedTaskIds.asStateFlow()

    // Bumped at midnight so the list switches to the new day while the app stays open.
    private val _dayTick = MutableStateFlow(startOfToday())

    val uiState: StateFlow<TasksUiState> = combine(
        repository.getTasks(),
        _selectedFilter,
        _dayTick,
        _selectedTaskIds
    ) { storedTasks, filter, today, selectedIds ->
        // "Today" shows only today's tasks; "All" shows every saved task grouped by date.
        // Tasks of other dates stay saved either way; nothing is deleted here.
        // Occasions live in the calendar: they are not things to finish, so they are not listed
        // here and they never move the progress figure.
        val allTasks = storedTasks
        val tasks = allTasks.filter { it.kind == TaskKind.TASK }
        val todayTasks = tasks.filter { DateTimeUtils.getStartOfDay(it.dueDate) == today }
        val todayCompleted = todayTasks.count { it.isCompleted }
        val overdueTasks = tasks.filter { !it.isCompleted && DateTimeUtils.isPast(it.dueDate) }

        // Filtered list
        val filtered = when (filter) {
            TaskFilter.TODAY -> todayTasks
            TaskFilter.ALL -> tasks
        }

        // Build logical date groups
        val groups = mutableListOf<TaskGroup>()

        if (filter == TaskFilter.ALL) {
            // Overdue group if any
            if (overdueTasks.isNotEmpty()) {
                groups.add(
                    TaskGroup(
                        titleAr = "متأخرة (${overdueTasks.size})",
                        titleEn = "Overdue (${overdueTasks.size})",
                        tasks = overdueTasks
                    )
                )
            }

            // Today group
            val todayPending = todayTasks.filter { !it.isCompleted }
            if (todayPending.isNotEmpty() || todayCompleted == 0) {
                groups.add(
                    TaskGroup(
                        titleAr = "اليوم (${todayPending.size})",
                        titleEn = "Today (${todayPending.size})",
                        tasks = todayPending
                    )
                )
            }

            // Tomorrow group
            val tomorrowTasks = tasks.filter { !it.isCompleted && DateTimeUtils.isTomorrow(it.dueDate) }
            if (tomorrowTasks.isNotEmpty()) {
                groups.add(
                    TaskGroup(
                        titleAr = "غداً (${tomorrowTasks.size})",
                        titleEn = "Tomorrow (${tomorrowTasks.size})",
                        tasks = tomorrowTasks
                    )
                )
            }

            // Upcoming group (later dates)
            val upcomingTasks = tasks.filter { !it.isCompleted && !DateTimeUtils.isToday(it.dueDate) && !DateTimeUtils.isTomorrow(it.dueDate) && !DateTimeUtils.isPast(it.dueDate) }
            if (upcomingTasks.isNotEmpty()) {
                groups.add(
                    TaskGroup(
                        titleAr = "الأيام القادمة (${upcomingTasks.size})",
                        titleEn = "Upcoming (${upcomingTasks.size})",
                        tasks = upcomingTasks
                    )
                )
            }

            // Completed group (all completed tasks)
            val completedTasks = tasks.filter { it.isCompleted }
            if (completedTasks.isNotEmpty()) {
                groups.add(
                    TaskGroup(
                        titleAr = "المكتملة (${completedTasks.size})",
                        titleEn = "Completed (${completedTasks.size})",
                        tasks = completedTasks,
                        isCollapsible = true
                    )
                )
            }
        }

        TasksUiState(
            allTasks = allTasks,
            displayedTasks = filtered,
            groupedTasks = groups,
            selectedFilter = filter,
            todayCompletedCount = todayCompleted,
            todayTotalCount = todayTasks.size,
            overdueCount = overdueTasks.size,
            selectedTaskIds = selectedIds
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TasksUiState()
    )

    init {
        viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(dayCheckIntervalMs)
                val today = startOfToday()
                if (_dayTick.value != today) _dayTick.value = today
            }
        }
        // A repeating entry is a series of real entries: the ones ahead are written down so the
        // calendar can show a week or a month before the day arrives.
        viewModelScope.launch { repository.materializeOccurrences(0L) }
    }

    fun refreshCurrentDay() {
        _dayTick.value = startOfToday()
    }

    fun setFilter(filter: TaskFilter) {
        // Changing the list under a selection would leave ticked tasks the user cannot see.
        _selectedTaskIds.value = emptySet()
        _selectedFilter.value = filter
    }

    /** Long press: enters selection mode with this task ticked. */
    fun startSelection(taskId: String) {
        _selectedTaskIds.value = setOf(taskId)
    }

    /** Tap while selecting: ticks or unticks the task. */
    fun toggleSelection(taskId: String) {
        val current = _selectedTaskIds.value
        _selectedTaskIds.value = if (taskId in current) current - taskId else current + taskId
    }

    fun clearSelection() {
        _selectedTaskIds.value = emptySet()
    }

    fun selectAll(taskIds: Collection<String>) {
        _selectedTaskIds.value = taskIds.toSet()
    }

    /** Permanent delete of every ticked task, then leaves selection mode. */
    fun deleteSelectedTasks() {
        val ids = _selectedTaskIds.value
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { repository.deleteTask(it) }
            _selectedTaskIds.value = emptySet()
        }
    }

    fun toggleTask(taskId: String) {
        val state = uiState.value
        val task = state.allTasks.find { it.id == taskId }
        // An occasion has nothing to finish, so there is nothing to toggle.
        if (task == null || task.isOccasion) return
        val completing = !task.isCompleted
        viewModelScope.launch {
            repository.toggleTaskCompletion(taskId)
            if (completing) celebrateCompletion(state)
        }
    }

    // Surprise encouragement: picks the rarest milestone this completion unlocked,
    // falling back to an ordinary pat on the back.
    private fun celebrateCompletion(state: TasksUiState) {
        val newTodayCount = state.todayCompletedCount + 1
        when {
            state.todayTotalCount > 0 && newTodayCount >= state.todayTotalCount ->
                CelebrationCenter.celebrate(CelebrationKind.ALL_TASKS_DONE)
            taskDayStreak(state) in dayStreakMilestones ->
                CelebrationCenter.celebrate(CelebrationKind.TASK_DAY_STREAK, taskDayStreak(state))
            totalCompleted(state) in totalMilestones ->
                CelebrationCenter.celebrate(CelebrationKind.TASK_TOTAL_MILESTONE, totalCompleted(state))
            newTodayCount in todayCountMilestones ->
                CelebrationCenter.celebrate(CelebrationKind.TASK_COUNT_MILESTONE, newTodayCount)
            else ->
                CelebrationCenter.celebrate(CelebrationKind.TASK_DONE)
        }
    }

    // Consecutive days ending today with at least one completed task, counting the
    // completion that just happened (its completedAt is written asynchronously).
    private fun taskDayStreak(state: TasksUiState): Int {
        val days = state.allTasks.mapNotNull { it.completedAt }
            .map { DateTimeUtils.getStartOfDay(it) }.toMutableSet()
        days.add(DateTimeUtils.getTodayStartOfDay())
        val cal = Calendar.getInstance().apply { timeInMillis = DateTimeUtils.getTodayStartOfDay() }
        var streak = 0
        while (cal.timeInMillis in days) {
            streak++
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return streak
    }

    private fun totalCompleted(state: TasksUiState) =
        state.allTasks.count { it.isCompleted } + 1

    private companion object {
        val dayStreakMilestones = setOf(3, 7, 15, 21, 30, 50, 100, 200, 365)
        val totalMilestones = setOf(10, 25, 50, 100, 250, 500, 1000)
        val todayCountMilestones = setOf(5, 10, 20)
    }

    fun setTaskToDelete(task: Task?) {
        _taskToDelete.value = task
    }

    fun confirmDeleteTask() {
        val task = _taskToDelete.value ?: return
        viewModelScope.launch {
            repository.deleteTask(task.id)
            _taskToDelete.value = null
        }
    }

    fun setTaskToEdit(task: Task?) {
        _taskToEdit.value = task
    }

    /**
     * Deletes an entry straight away. The caller offers an undo, so nothing is confirmed first.
     * Removing one occurrence of a repeating entry removes just that one unless he said
     * otherwise. Returns what went, so the undo can put all of it back.
     */
    suspend fun deleteTaskNow(
        taskId: String,
        scope: RecurrenceScope = RecurrenceScope.THIS_ONLY
    ): List<Task> = repository.deleteTaskScoped(taskId, scope)

    /** Undo of [deleteTaskNow]: the same entries, same ids, back where they were. */
    fun restoreTask(task: Task) = restoreTasks(listOf(task))

    fun restoreTasks(tasks: List<Task>) {
        if (tasks.isEmpty()) return
        viewModelScope.launch {
            tasks.forEach { repository.addTask(it) }
            repository.materializeOccurrences(0L)
        }
    }

    fun addTask(
        title: String,
        description: String,
        dueDate: Long,
        dueTime: String?,
        priority: TaskPriority,
        category: String,
        recurrenceType: RecurrenceType = RecurrenceType.NONE,
        recurrenceDays: Set<Int> = emptySet(),
        durationMinutes: Int = 30,
        kind: TaskKind = TaskKind.TASK,
        deadlineAt: Long? = null,
        recurrenceEnd: RecurrenceEnd = RecurrenceEnd.CONTINUOUS,
        recurrenceCount: Int? = null,
        recurrenceUntil: Long? = null
    ) {
        viewModelScope.launch {
            val days = TaskRecurrence.effectiveDays(recurrenceType, recurrenceDays, dueDate)
            // For "specific days", the first occurrence is the first matching day on/after the chosen date.
            val firstDate = if (recurrenceType == RecurrenceType.CUSTOM) {
                TaskRecurrence.firstOccurrenceOnOrAfter(dueDate, days)
            } else dueDate
            val repeating = recurrenceType != RecurrenceType.NONE
            val newTask = Task(
                title = title.trim(),
                description = description.trim(),
                dueDate = firstDate,
                dueTime = dueTime?.trim().takeIf { !it.isNullOrBlank() },
                durationMinutes = durationMinutes.coerceAtLeast(15),
                kind = kind,
                deadlineAt = deadlineAt,
                priority = priority,
                category = category.trim().ifBlank { "عام" },
                recurrenceType = recurrenceType,
                recurrenceDays = days,
                recurrenceEnd = if (repeating) recurrenceEnd else RecurrenceEnd.CONTINUOUS,
                recurrenceCount = if (repeating && recurrenceEnd == RecurrenceEnd.AFTER_COUNT) {
                    (recurrenceCount ?: 10).coerceAtLeast(1)
                } else null,
                recurrenceUntil = if (repeating && recurrenceEnd == RecurrenceEnd.ON_DATE) {
                    recurrenceUntil
                } else null,
                occurrenceIndex = if (repeating) 1 else 0
            ).let { if (repeating) it.copy(seriesId = it.id) else it }
            repository.addTask(newTask)
            if (repeating) repository.materializeOccurrences(0L)
        }
    }

    /** Makes sure the occurrences exist as far ahead as [untilDay], for the range on screen. */
    fun ensureOccurrences(untilDay: Long) {
        viewModelScope.launch { repository.materializeOccurrences(untilDay) }
    }

    /** Saves imported tasks, then reports their ids so the caller can offer Undo. */
    fun importTasks(tasks: List<Task>, onDone: (List<String>) -> Unit) {
        viewModelScope.launch {
            tasks.forEach { repository.addTask(it) }
            onDone(tasks.map { it.id })
        }
    }

    /** Undo of an import: deletes exactly the tasks that import added. */
    fun undoImport(ids: List<String>) {
        viewModelScope.launch { ids.forEach { repository.deleteTask(it) } }
    }

    fun updateTask(
        id: String,
        title: String,
        description: String,
        dueDate: Long,
        dueTime: String?,
        priority: TaskPriority,
        category: String,
        recurrenceType: RecurrenceType = RecurrenceType.NONE,
        recurrenceDays: Set<Int> = emptySet(),
        durationMinutes: Int? = null,
        kind: TaskKind? = null,
        /** Left out when the caller does not offer a deadline, so an unrelated edit keeps it. */
        deadlineAt: Long? = null,
        deadlineTouched: Boolean = false,
        recurrenceEnd: RecurrenceEnd? = null,
        recurrenceCount: Int? = null,
        recurrenceUntil: Long? = null,
        /** Which occurrences the change reaches, when the entry repeats. */
        scope: RecurrenceScope = RecurrenceScope.THIS_ONLY
    ) {
        viewModelScope.launch {
            val current = uiState.value.allTasks.find { it.id == id } ?: return@launch
            val days = TaskRecurrence.effectiveDays(recurrenceType, recurrenceDays, dueDate)
            val repeating = recurrenceType != RecurrenceType.NONE
            val updated = current.copy(
                recurrenceType = recurrenceType,
                recurrenceDays = days,
                seriesId = if (!repeating) null else (current.seriesId ?: current.id),
                occurrenceIndex = if (!repeating) 0 else current.occurrenceIndex.coerceAtLeast(1),
                recurrenceEnd = recurrenceEnd ?: current.recurrenceEnd,
                recurrenceCount = if (!repeating) {
                    null
                } else if ((recurrenceEnd ?: current.recurrenceEnd) == RecurrenceEnd.AFTER_COUNT) {
                    (recurrenceCount ?: current.recurrenceCount ?: 10).coerceAtLeast(1)
                } else {
                    null
                },
                recurrenceUntil = if (!repeating) {
                    null
                } else if ((recurrenceEnd ?: current.recurrenceEnd) == RecurrenceEnd.ON_DATE) {
                    recurrenceUntil ?: current.recurrenceUntil
                } else {
                    null
                },
                title = title.trim(),
                description = description.trim(),
                dueDate = dueDate,
                dueTime = dueTime?.trim().takeIf { !it.isNullOrBlank() },
                priority = priority,
                category = category.trim().ifBlank { "عام" },
                // Left out when the caller does not offer a length, so an edit that has nothing
                // to do with duration keeps the one the task already had.
                durationMinutes = (durationMinutes ?: current.durationMinutes).coerceAtLeast(15),
                kind = kind ?: current.kind,
                deadlineAt = if (deadlineTouched) deadlineAt else current.deadlineAt
            )
            repository.updateTaskScoped(updated, scope)
            if (updated.isSeriesOccurrence) repository.materializeOccurrences(0L)
            _taskToEdit.value = null
        }
    }
}
