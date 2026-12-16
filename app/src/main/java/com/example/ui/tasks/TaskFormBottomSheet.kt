package com.example.ui.tasks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.RecurrenceEnd
import com.example.model.RecurrenceScope
import com.example.model.RecurrenceType
import com.example.model.Task
import com.example.model.TaskKind
import com.example.ui.calendar.DayLoad
import com.example.model.TaskPriority
import com.example.util.DateTimeUtils
import java.util.Calendar
import java.util.Locale

/**
 * Everything the form collected, so the sheet can hand it over in one piece and ask which
 * occurrences a change reaches on the way out.
 */
data class TaskFormSubmission(
    val title: String,
    val description: String,
    val dueDate: Long,
    val dueTime: String?,
    val priority: TaskPriority,
    val category: String,
    val recurrenceType: RecurrenceType,
    val recurrenceDays: Set<Int>,
    val durationMinutes: Int,
    val kind: TaskKind,
    /** The moment it turns late, or null when it has no deadline of its own. */
    val deadlineAt: Long?,
    val recurrenceEnd: RecurrenceEnd,
    /** How many occurrences in all, for a series that ends after a number of times. */
    val recurrenceCount: Int?,
    /** The last day an occurrence may fall on, for a series that ends on a date. */
    val recurrenceUntil: Long?,
    /** Which occurrences the change reaches. Only a repeating entry has more than one. */
    val scope: RecurrenceScope
)

enum class QuickDateOption(val titleAr: String, val titleEn: String) {
    TODAY("اليوم", "Today"),
    TOMORROW("غداً", "Tomorrow"),
    CUSTOM("تاريخ مخصص", "Custom Date")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskFormBottomSheet(
    taskToEdit: Task? = null,
    /** A day already chosen before the sheet opens, so the calendar can add a task to that day. */
    initialDueDate: Long? = null,
    /** An hour already chosen on the calendar's timeline, as "HH:mm". */
    initialDueTime: String? = null,
    /** The calendar sets the time by where he taps, so it does not ask for it again. */
    hideTimeField: Boolean = false,
    /** The calendar draws a block as tall as its duration, so it offers the length here. */
    showDurationField: Boolean = false,
    /** A length already chosen by drawing a block on the grid, so the sheet starts from it. */
    initialDurationMinutes: Int? = null,
    /**
     * Draws the form in the screen it is given instead of in a sheet of its own. A sheet lives
     * in a separate window, which a screenshot cannot reach.
     */
    embedded: Boolean = false,
    /** Marks the task done without leaving the sheet; the calendar used a tap for this. */
    onToggleDone: ((Boolean) -> Unit)? = null,
    /**
     * Deletes the entry. The caller offers an undo, so this asks nothing first; the scope says
     * whether removing one occurrence of a repeating entry takes the ones after it too.
     */
    onDelete: ((RecurrenceScope) -> Unit)? = null,
    isArabic: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (TaskFormSubmission) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val isEditing = taskToEdit != null

    var title by remember { mutableStateOf(taskToEdit?.title ?: "") }
    var description by remember { mutableStateOf(taskToEdit?.description ?: "") }

    val presetDate = taskToEdit?.dueDate ?: initialDueDate

    var selectedDueDate by remember {
        mutableLongStateOf(presetDate ?: DateTimeUtils.getTodayStartOfDay())
    }

    var selectedDateOption by remember {
        mutableStateOf(
            when {
                presetDate == null -> QuickDateOption.TODAY
                DateTimeUtils.isToday(presetDate) -> QuickDateOption.TODAY
                DateTimeUtils.isTomorrow(presetDate) -> QuickDateOption.TOMORROW
                else -> QuickDateOption.CUSTOM
            }
        )
    }

    var dueTime by remember { mutableStateOf(taskToEdit?.dueTime ?: initialDueTime ?: "") }
    var kind by remember { mutableStateOf(taskToEdit?.kind ?: TaskKind.TASK) }
    // A length he chose himself, by drawing a block or by tapping a chip, is never overridden by
    // the type. Until then the type decides it: half an hour for a task, an hour for an occasion.
    var durationChosen by remember {
        mutableStateOf(taskToEdit != null || initialDurationMinutes != null)
    }
    var durationMinutes by remember {
        mutableStateOf(
            taskToEdit?.durationMinutes
                ?: initialDurationMinutes
                ?: DayLoad.defaultDurationFor(taskToEdit?.kind ?: TaskKind.TASK)
        )
    }
    // A deadline is optional and off until he asks for one: the scheduled time decides until
    // then. It is a moment of its own and never moves the entry on the grid.
    var deadlineOn by remember { mutableStateOf(taskToEdit?.deadlineAt != null) }
    var deadlineAt by remember { mutableLongStateOf(taskToEdit?.deadlineAt ?: 0L) }
    var deadlineError by remember { mutableStateOf(false) }
    var showDeadlineDatePicker by remember { mutableStateOf(false) }
    var showDeadlineTimePicker by remember { mutableStateOf(false) }

    var done by remember { mutableStateOf(taskToEdit?.isCompleted ?: false) }
    var priority by remember { mutableStateOf(taskToEdit?.priority ?: TaskPriority.MEDIUM) }
    var category by remember { mutableStateOf(taskToEdit?.category ?: if (isArabic) "عمل" else "Work") }

    /** The entry's own start as a moment, which a deadline may not come before. */
    fun startMoment(): Long? {
        val minutes = DateTimeUtils.parseHourMinute(dueTime) ?: return null
        return java.util.Calendar.getInstance().apply {
            timeInMillis = DateTimeUtils.getStartOfDay(selectedDueDate)
            set(java.util.Calendar.HOUR_OF_DAY, minutes.first)
            set(java.util.Calendar.MINUTE, minutes.second)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    var showDatePickerDialog by remember { mutableStateOf(false) }
    // Notes, repeat and the reminder are the long tail: folded away so the
    // common task is a title, a date and a priority.
    var showMore by remember { mutableStateOf(taskToEdit != null) }
    // Done on the keyboard followed by Save can arrive twice; the first one wins.
    var submitting by remember { mutableStateOf(false) }
    val titleFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (taskToEdit == null) runCatching { titleFocus.requestFocus() }
    }
    var titleError by remember { mutableStateOf(false) }

    var recurrenceType by remember { mutableStateOf(taskToEdit?.recurrenceType ?: RecurrenceType.NONE) }
    var customDays by remember {
        mutableStateOf(
            taskToEdit?.takeIf { it.recurrenceType == RecurrenceType.CUSTOM }?.recurrenceDays ?: emptySet()
        )
    }
    var daysError by remember { mutableStateOf(false) }

    // Where the repetition stops. It only appears once the entry repeats.
    var recurrenceEnd by remember {
        mutableStateOf(taskToEdit?.recurrenceEnd ?: RecurrenceEnd.CONTINUOUS)
    }
    var recurrenceCount by remember { mutableStateOf(taskToEdit?.recurrenceCount ?: 10) }
    var recurrenceUntil by remember {
        mutableLongStateOf(
            taskToEdit?.recurrenceUntil ?: Calendar.getInstance().apply {
                timeInMillis = DateTimeUtils.getStartOfDay(presetDate ?: DateTimeUtils.getTodayStartOfDay())
                add(Calendar.DAY_OF_MONTH, 30)
            }.timeInMillis
        )
    }
    var showEndDatePicker by remember { mutableStateOf(false) }

    // Which occurrences a save or a delete reaches. He is asked here, in the sheet he is already
    // looking at, not in a dialog on top of it.
    var askingSaveScope by remember { mutableStateOf(false) }
    var askingDeleteScope by remember { mutableStateOf(false) }

    /** Hands the form over, saying which occurrences the change reaches. */
    fun submit(scope: RecurrenceScope) {
        if (submitting) return
        submitting = true
        onSubmit(
            TaskFormSubmission(
                title = title,
                description = description,
                dueDate = selectedDueDate,
                dueTime = dueTime.ifBlank { null },
                priority = priority,
                category = category,
                recurrenceType = recurrenceType,
                recurrenceDays = if (recurrenceType == RecurrenceType.CUSTOM) customDays else emptySet(),
                durationMinutes = durationMinutes,
                kind = kind,
                deadlineAt = if (deadlineOn) deadlineAt else null,
                recurrenceEnd = recurrenceEnd,
                recurrenceCount = if (recurrenceEnd == RecurrenceEnd.AFTER_COUNT) recurrenceCount else null,
                recurrenceUntil = if (recurrenceEnd == RecurrenceEnd.ON_DATE) recurrenceUntil else null,
                scope = scope
            )
        )
        onDismiss()
    }

    /** True when everything the form would save makes sense; says so where the problem is. */
    fun formIsValid(): Boolean {
        if (title.isBlank()) {
            titleError = true
            return false
        }
        if (recurrenceType == RecurrenceType.CUSTOM && customDays.isEmpty()) {
            daysError = true
            return false
        }
        if (deadlineOn && startMoment()?.let { deadlineAt < it } == true) {
            deadlineError = true
            return false
        }
        return true
    }

    // Calendar.SUNDAY(1) .. Calendar.SATURDAY(7)
    val daysInfo = if (isArabic) {
        listOf(
            Calendar.SUNDAY to "الأحد", Calendar.MONDAY to "الإثنين", Calendar.TUESDAY to "الثلاثاء",
            Calendar.WEDNESDAY to "الأربعاء", Calendar.THURSDAY to "الخميس",
            Calendar.FRIDAY to "الجمعة", Calendar.SATURDAY to "السبت"
        )
    } else {
        listOf(
            Calendar.SUNDAY to "Sun", Calendar.MONDAY to "Mon", Calendar.TUESDAY to "Tue",
            Calendar.WEDNESDAY to "Wed", Calendar.THURSDAY to "Thu",
            Calendar.FRIDAY to "Fri", Calendar.SATURDAY to "Sat"
        )
    }

    val sheetContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .imePadding()
                .testTag("task_form_sheet")
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isEditing) {
                        if (isArabic) "تعديل المهمة" else "Edit Task"
                    } else {
                        if (isArabic) "إضافة مهمة جديدة" else "Add New Task"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.outline
                    )
                }
            }

            // Editing a task from the calendar offers delete right here, where he is looking.
            if (onDelete != null) {
                TextButton(
                    onClick = {
                        // A repeating entry asks whether this one goes or this one and the rest.
                        if (taskToEdit?.isSeriesOccurrence == true) {
                            askingDeleteScope = true
                        } else {
                            onDelete?.invoke(RecurrenceScope.THIS_ONLY)
                        }
                    },
                    modifier = Modifier.testTag("task_delete_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(
                        text = if (isArabic) "حذف المهمة" else "Delete task",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp
                    )
                }
            }

            // Everything below the title scrolls; the primary action does not,
            // so it stays under the thumb and above the keyboard.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {

            Spacer(modifier = Modifier.height(10.dp))

            // What this entry is. A task is something to finish; an occasion is something that
            // happens, so it is shown and it reminds, and there is nothing to tick off.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TaskKind.values().forEach { option ->
                    val selected = kind == option
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                kind = option
                                if (!durationChosen) {
                                    durationMinutes = DayLoad.defaultDurationFor(option)
                                }
                            }
                            .testTag("task_kind_" + option.name.lowercase())
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (isArabic) option.titleAr else option.titleEn,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = if (option == TaskKind.TASK) {
                                    if (isArabic) "إنجاز" else "To finish"
                                } else {
                                    if (isArabic) "عرض وتذكير" else "Shown and reminds"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Title input
            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    if (titleError && it.isNotBlank()) titleError = false
                },
                label = { Text(if (isArabic) "عنوان المهمة *" else "Task Title *") },
                placeholder = { Text(if (isArabic) "مثال: مراجعة الميزانية السنوية" else "e.g., Review annual budget") },
                isError = titleError,
                supportingText = if (titleError) {
                    { Text(if (isArabic) "عنوان المهمة مطلوب" else "Title is required") }
                } else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(titleFocus)
                    .testTag("task_title_input"),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Done belongs to the task, not the block: the calendar used to flip it on a tap,
            // and a tap now opens the task, so the same one tap lives here.
            if (onToggleDone != null && isEditing && kind == TaskKind.TASK) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (done) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            done = !done
                            onToggleDone(done)
                        }
                        .testTag("task_done_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = if (done) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = if (done) {
                                if (isArabic) "منجزة" else "Done"
                            } else {
                                if (isArabic) "تمييزها كمنجزة" else "Mark as done"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (done) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            TextButton(
                onClick = { showMore = !showMore },
                modifier = Modifier.testTag("task_more_options")
            ) {
                Icon(
                    imageVector = if (showMore) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.size(4.dp))
                Text(
                    text = if (showMore) {
                        if (isArabic) "خيارات أقل" else "Fewer options"
                    } else {
                        if (isArabic) "وصف، تكرار، تنبيه" else "Notes, repeat, reminder"
                    },
                    fontSize = 13.sp
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            if (showMore) {
            // Description input
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text(if (isArabic) "الوصف (اختياري)" else "Description (optional)") },
                placeholder = { Text(if (isArabic) "أضف تفاصيل إضافية أو خطوات المهمة..." else "Add extra notes or sub-steps...") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_desc_input"),
                maxLines = 3,
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(18.dp))
            }

            // A deadline of its own: off until he asks for one, and never a second schedule.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isArabic) "آخر معاد" else "Deadline",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = deadlineOn,
                    onCheckedChange = { on ->
                        deadlineOn = on
                        deadlineError = false
                        if (on && deadlineAt == 0L) {
                            deadlineAt = (startMoment() ?: System.currentTimeMillis()) + 60 * 60_000L
                        }
                    },
                    modifier = Modifier.testTag("task_deadline_switch")
                )
            }

            if (deadlineOn) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val deadlineCal = java.util.Calendar.getInstance().apply { timeInMillis = deadlineAt }
                    Text(
                        text = "%02d/%02d/%04d".format(
                            deadlineCal.get(java.util.Calendar.DAY_OF_MONTH),
                            deadlineCal.get(java.util.Calendar.MONTH) + 1,
                            deadlineCal.get(java.util.Calendar.YEAR)
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(10.dp))
                            .clickable { showDeadlineDatePicker = true }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("task_deadline_date")
                    )
                    Text(
                        text = "%02d:%02d".format(
                            deadlineCal.get(java.util.Calendar.HOUR_OF_DAY),
                            deadlineCal.get(java.util.Calendar.MINUTE)
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(10.dp))
                            .clickable { showDeadlineTimePicker = true }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("task_deadline_time")
                    )
                }
                if (deadlineError) {
                    Text(
                        text = if (isArabic) {
                            "آخر معاد قبل بداية المهمة"
                        } else {
                            "The deadline is before the start"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .testTag("task_deadline_error")
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Date Selection with Quick Options
            Text(
                text = if (isArabic) "تاريخ الإنجاز (الموعد)" else "Due Date",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickDateOption.values().forEach { option ->
                    val selected = selectedDateOption == option
                    FilterChip(
                        selected = selected,
                        onClick = {
                            selectedDateOption = option
                            when (option) {
                                QuickDateOption.TODAY -> {
                                    selectedDueDate = DateTimeUtils.getTodayStartOfDay()
                                }
                                QuickDateOption.TOMORROW -> {
                                    selectedDueDate = DateTimeUtils.getTomorrowStartOfDay()
                                }
                                QuickDateOption.CUSTOM -> {
                                    showDatePickerDialog = true
                                }
                            }
                        },
                        label = {
                            Text(
                                text = if (isArabic) option.titleAr else option.titleEn,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_date_${option.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }

            // Display current selected date preview
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showDatePickerDialog = true }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = DateTimeUtils.formatTaskDate(selectedDueDate, isArabic),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = if (isArabic) "تغيير" else "Change",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // How long the task takes. On the calendar this is the block's height, so changing
            // it here makes the block taller or shorter without asking for a time.
            if (showDurationField) {
                Spacer(modifier = Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isArabic) "المدة" else "Duration",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = durationLabel(durationMinutes, isArabic),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("task_duration_value")
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DURATION_CHOICES.forEach { minutes ->
                        FilterChip(
                            selected = durationMinutes == minutes,
                            onClick = {
                                durationMinutes = minutes
                                durationChosen = true
                            },
                            label = { Text(durationLabel(minutes, isArabic)) },
                            modifier = Modifier.testTag("task_duration_$minutes"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            if (showMore) {
            // Repeat Selector
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Repeat,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isArabic) "التكرار" else "Repeat",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RecurrenceType.values().forEach { type ->
                    FilterChip(
                        selected = recurrenceType == type,
                        onClick = {
                            recurrenceType = type
                            if (type != RecurrenceType.CUSTOM) daysError = false
                        },
                        label = { Text(if (isArabic) type.titleAr else type.titleEn) },
                        modifier = Modifier.testTag("recurrence_${type.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }

            AnimatedVisibility(visible = recurrenceType == RecurrenceType.CUSTOM) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    Text(
                        text = if (isArabic) "اختر أيام التكرار:" else "Select repeat days:",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (daysError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        daysInfo.forEach { (dayInt, label) ->
                            val isSelected = customDays.contains(dayInt)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    customDays = if (isSelected) customDays - dayInt else customDays + dayInt
                                    daysError = false
                                },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }
                    if (daysError) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isArabic) "اختار يوم واحد على الأقل" else "Pick at least one day",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("recurrence_days_error")
                        )
                    }
                }
            }

            if (recurrenceType == RecurrenceType.WEEKLY) {
                val weekdayName = java.text.SimpleDateFormat("EEEE", if (isArabic) Locale("ar") else Locale.ENGLISH)
                    .format(java.util.Date(selectedDueDate))
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (isArabic) "تتكرر كل $weekdayName" else "Repeats every $weekdayName",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (recurrenceType == RecurrenceType.MONTHLY) {
                val dayOfMonth = Calendar.getInstance().apply { timeInMillis = selectedDueDate }
                    .get(Calendar.DAY_OF_MONTH)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (isArabic) {
                        "تتكرر كل شهر يوم $dayOfMonth، والشهور اللي ملهاش يوم $dayOfMonth بتتخطى"
                    } else {
                        "Repeats on day $dayOfMonth of every month; months without it are skipped"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("recurrence_monthly_note")
                )
            }

            // Where the repetition stops: never, after a number of times, or on a day.
            AnimatedVisibility(visible = recurrenceType != RecurrenceType.NONE) {
                Column(modifier = Modifier.testTag("recurrence_end_section")) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = if (isArabic) "ينتهي" else "Ends",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RecurrenceEnd.values().forEach { option ->
                            FilterChip(
                                selected = recurrenceEnd == option,
                                onClick = { recurrenceEnd = option },
                                label = { Text(if (isArabic) option.titleAr else option.titleEn) },
                                modifier = Modifier.testTag("recurrence_end_" + option.name.lowercase()),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }

                    if (recurrenceEnd == RecurrenceEnd.AFTER_COUNT) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (isArabic) "عدد المرات" else "How many times",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = recurrenceCount.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("recurrence_count_value")
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(5, 10, 20, 30).forEach { option ->
                                FilterChip(
                                    selected = recurrenceCount == option,
                                    onClick = { recurrenceCount = option },
                                    label = { Text(option.toString()) },
                                    modifier = Modifier.testTag("recurrence_count_$option"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    shape = RoundedCornerShape(12.dp)
                                )
                            }
                        }
                    }

                    if (recurrenceEnd == RecurrenceEnd.ON_DATE) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { showEndDatePicker = true },
                            modifier = Modifier.testTag("recurrence_until_chip"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DateRange,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isArabic) {
                                    "آخر يوم: " + DateTimeUtils.formatShortDate(recurrenceUntil, true)
                                } else {
                                    "Last day: " + DateTimeUtils.formatShortDate(recurrenceUntil, false)
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            if (!hideTimeField) {
            // Time Selection (Optional)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isArabic) "الوقت المحدد (اختياري)" else "Due Time (optional)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (dueTime.isNotBlank()) {
                    TextButton(onClick = { dueTime = "" }) {
                        Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isArabic) "إزالة الوقت" else "Clear time", fontSize = 12.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            OutlinedTextField(
                value = dueTime,
                onValueChange = { dueTime = it },
                label = { Text(if (isArabic) "وقت التنبيه" else "Time") },
                placeholder = { Text(if (isArabic) "مثال: 09:30 ص أو 04:00 م" else "e.g., 09:30 AM") },
                leadingIcon = {
                    Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(20.dp))
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            // Quick time chips
            val quickTimes = if (isArabic) {
                listOf("09:00 ص", "01:30 م", "05:00 م", "08:30 م")
            } else {
                listOf("09:00 AM", "01:30 PM", "05:00 PM", "08:30 PM")
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickTimes.forEach { qTime ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (dueTime == qTime) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable { dueTime = qTime }
                    ) {
                        Text(
                            text = qTime,
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            color = if (dueTime == qTime) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (dueTime == qTime) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            }
            }

            // Priority Selector
            Text(
                text = if (isArabic) "مستوى الأولوية" else "Priority Level",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TaskPriority.values().forEach { p ->
                    FilterChip(
                        selected = priority == p,
                        onClick = { priority = p },
                        label = { Text(if (isArabic) p.titleAr else p.titleEn) },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = when (p) {
                                TaskPriority.HIGH -> androidx.compose.ui.graphics.Color(0xFFEF4444).copy(alpha = 0.2f)
                                TaskPriority.MEDIUM -> androidx.compose.ui.graphics.Color(0xFFF59E0B).copy(alpha = 0.2f)
                                TaskPriority.LOW -> androidx.compose.ui.graphics.Color(0xFF10B981).copy(alpha = 0.2f)
                            }
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Category Selector
            Text(
                text = if (isArabic) "التصنيف" else "Category",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            val categories = if (isArabic) {
                listOf("عمل", "شخصي", "صحة", "تطوير", "مالية", "عام")
            } else {
                listOf("Work", "Personal", "Health", "Growth", "Finance", "General")
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }

            }

            Spacer(modifier = Modifier.height(12.dp))

            if (askingSaveScope || askingDeleteScope) {
                RecurrenceScopeQuestion(
                    deleting = askingDeleteScope,
                    isArabic = isArabic,
                    onCancel = {
                        askingSaveScope = false
                        askingDeleteScope = false
                    },
                    onPick = { picked ->
                        val deleting = askingDeleteScope
                        askingSaveScope = false
                        askingDeleteScope = false
                        if (deleting) {
                            onDelete?.invoke(picked)
                            onDismiss()
                        } else {
                            submit(picked)
                        }
                    }
                )
            } else {
                // Action Button
                Button(
                    onClick = {
                        if (submitting) return@Button
                        if (!formIsValid()) return@Button
                        // A repeating entry asks which occurrences the change reaches, here in
                        // the sheet rather than in a dialog on top of it.
                        if (isEditing && taskToEdit?.isSeriesOccurrence == true) {
                            askingSaveScope = true
                        } else {
                            submit(RecurrenceScope.THIS_ONLY)
                        }
                    },
                    enabled = !submitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("submit_task_form_btn"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(if (isEditing) Icons.Default.Check else Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isEditing) {
                            if (isArabic) "حفظ التعديلات" else "Save Changes"
                        } else {
                            if (isArabic) "إضافة المهمة" else "Create Task"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
            }
        }
    }

    if (embedded) {
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            sheetContent()
        }
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            sheetContent()
        }
    }

    // The deadline's own date, then its time.
    if (showDeadlineDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = deadlineAt)
        DatePickerDialog(
            onDismissRequest = { showDeadlineDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { picked ->
                        val cal = java.util.Calendar.getInstance().apply {
                            timeInMillis = deadlineAt
                            val day = java.util.Calendar.getInstance().apply { timeInMillis = picked }
                            set(java.util.Calendar.YEAR, day.get(java.util.Calendar.YEAR))
                            set(java.util.Calendar.MONTH, day.get(java.util.Calendar.MONTH))
                            set(java.util.Calendar.DAY_OF_MONTH, day.get(java.util.Calendar.DAY_OF_MONTH))
                        }
                        deadlineAt = cal.timeInMillis
                        deadlineError = false
                    }
                    showDeadlineDatePicker = false
                }) { Text(if (isArabic) "تأكيد" else "OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDeadlineDatePicker = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel")
                }
            }
        ) { DatePicker(state = state) }
    }

    if (showDeadlineTimePicker) {
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = deadlineAt }
        val state = rememberTimePickerState(
            initialHour = cal.get(java.util.Calendar.HOUR_OF_DAY),
            initialMinute = cal.get(java.util.Calendar.MINUTE),
            is24Hour = true
        )
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDeadlineTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val picked = java.util.Calendar.getInstance().apply {
                        timeInMillis = deadlineAt
                        set(java.util.Calendar.HOUR_OF_DAY, state.hour)
                        set(java.util.Calendar.MINUTE, state.minute)
                        set(java.util.Calendar.SECOND, 0)
                    }
                    deadlineAt = picked.timeInMillis
                    deadlineError = false
                    showDeadlineTimePicker = false
                }) { Text(if (isArabic) "تأكيد" else "OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDeadlineTimePicker = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel")
                }
            },
            text = { androidx.compose.material3.TimePicker(state = state) }
        )
    }

    // Material 3 Date Picker Dialog
    if (showDatePickerDialog) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDueDate
        )

        DatePickerDialog(
            onDismissRequest = { showDatePickerDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val millis = datePickerState.selectedDateMillis
                        if (millis != null) {
                            selectedDueDate = DateTimeUtils.getStartOfDay(millis)
                            selectedDateOption = QuickDateOption.CUSTOM
                        }
                        showDatePickerDialog = false
                    }
                ) {
                    Text(if (isArabic) "تأكيد" else "OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePickerDialog = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // The last day the repetition may fall on.
    if (showEndDatePicker) {
        val endState = rememberDatePickerState(initialSelectedDateMillis = recurrenceUntil)
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    endState.selectedDateMillis?.let { picked ->
                        recurrenceUntil = DateTimeUtils.getStartOfDay(picked)
                    }
                    showEndDatePicker = false
                }) { Text(if (isArabic) "تأكيد" else "OK") }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel")
                }
            }
        ) {
            DatePicker(state = endState)
        }
    }
}

/**
 * The one question a repeating entry asks when it is saved or deleted: this occurrence on its
 * own, or this one and the ones still to come. It takes the place of the save button, so the
 * answer is a tap where his thumb already is.
 */
@Composable
private fun RecurrenceScopeQuestion(
    deleting: Boolean,
    isArabic: Boolean,
    onCancel: () -> Unit,
    onPick: (RecurrenceScope) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(if (deleting) "recurrence_delete_scope_question" else "recurrence_scope_question")
    ) {
        Text(
            text = when {
                deleting && isArabic -> "تحذف إيه؟"
                deleting -> "What should be deleted?"
                isArabic -> "التعديل يجري على إيه؟"
                else -> "What should the change apply to?"
            },
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onPick(RecurrenceScope.THIS_ONLY) },
                modifier = Modifier.weight(1f).testTag("recurrence_scope_this"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = if (isArabic) "هذا فقط" else "This one",
                    maxLines = 1,
                    softWrap = false,
                    fontSize = 13.sp
                )
            }
            Button(
                onClick = { onPick(RecurrenceScope.THIS_AND_AFTER) },
                modifier = Modifier.weight(1f).testTag("recurrence_scope_after"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Text(
                    text = if (isArabic) "هذا وما بعده" else "This and after",
                    maxLines = 1,
                    softWrap = false,
                    fontSize = 13.sp
                )
            }
        }
        TextButton(
            onClick = onCancel,
            modifier = Modifier.align(Alignment.End).testTag("recurrence_scope_cancel")
        ) {
            Text(if (isArabic) "إلغاء" else "Cancel", fontSize = 13.sp)
        }
    }
}

/** The lengths a task can take. The calendar draws a block as tall as the one picked here. */
private val DURATION_CHOICES = listOf(15, 30, 45, 60, 90, 120, 180)

/** "30 د" / "ساعة ونصف" / "2h", with the Arabic plural forms a count of hours actually takes. */
internal fun durationLabel(minutes: Int, isArabic: Boolean): String {
    if (!isArabic) {
        return when (minutes) {
            60 -> "1h"
            90 -> "1.5h"
            120 -> "2h"
            180 -> "3h"
            else -> "${minutes}m"
        }
    }
    return when (minutes) {
        60 -> "ساعة"
        90 -> "ساعة ونصف"
        120 -> "ساعتان"
        180 -> "3 ساعات"
        else -> "$minutes د"
    }
}
