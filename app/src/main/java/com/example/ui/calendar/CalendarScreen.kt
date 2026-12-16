package com.example.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import com.example.settings.AppSettings
import com.example.model.RecurrenceScope
import com.example.model.Task
import com.example.model.TaskKind
import com.example.ui.tasks.TaskFormBottomSheet
import com.example.ui.tasks.TasksViewModel
import com.example.ui.tasks.durationLabel
import com.example.util.DateTimeUtils
import kotlinx.coroutines.launch

/**
 * The schedule tab: a month of boxes, each showing its day's entries as small colored bars, a
 * week drawn as a real hour grid, and a screen of its own for any day he opens.
 *
 * The month is the month and the day is the day, the way a calendar he already knows works: the
 * grid never carries a list underneath it, and the day screen has its own back path.
 *
 * Everything on the calendar can be worked with from here: a tap opens an entry to edit it, the
 * same sheet deletes it, and a long press picks a block up to drag it to another hour or day.
 * Deleting and moving both offer an undo in the snackbar instead of asking first.
 *
 * It shares [TasksViewModel] with the Tasks tab on purpose: one pipeline, one place entries are
 * written, so a task edited here is the same task there, with the same reminders and repeats.
 */
@Composable
fun CalendarScreen(
    viewModel: TasksViewModel,
    isArabic: Boolean,
    /** A fixed clock, for renders: the real one is used when this is null. */
    nowMinutesOverride: Int? = null,
    /** A fixed starting state for the completed entries, for renders. */
    showCompletedOverride: Boolean? = null,
    /** The day to open on, when the home-screen widget was tapped. */
    initialDay: Long? = null,
    /**
     * True on a fresh launch of the app: the calendar is what he opens the app for, so it starts
     * on the month, the way a calendar answers "what does my month look like". A rotation or a
     * return to the screen keeps whatever he was looking at.
     */
    startOnMonth: Boolean = false,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    // Completed entries are out of the way by default, and the choice is kept on the device.
    val context = LocalContext.current
    val settings = remember { AppSettings(context) }
    var showCompleted by remember {
        mutableStateOf(showCompletedOverride ?: settings.showCompleted)
    }
    val today = remember { DateTimeUtils.getTodayStartOfDay() }

    var anchor by rememberSaveable {
        mutableLongStateOf(initialDay?.let { DateTimeUtils.getStartOfDay(it) } ?: today)
    }
    // Day, week or month in the same tab, and the day the calendar is on. It opens on today,
    // on the day itself, because that is the question a calendar answers when it is opened.
    var mode by rememberSaveable {
        mutableStateOf(if (startOnMonth) CalendarMode.MONTH else CalendarMode.DAY)
    }
    var selectedDay by rememberSaveable {
        mutableLongStateOf(initialDay?.let { DateTimeUtils.getStartOfDay(it) } ?: today)
    }

    // A repeating entry's occurrences are written down ahead of the day they fall on, so paging
    // to a later week or month fills that range in rather than showing it empty.
    LaunchedEffect(anchor, mode) {
        viewModel.ensureOccurrences(CalendarMonth.addDays(anchor, 60))
    }

    // The entry whose sheet is open, from any of the places one is drawn.
    var editingTask by remember { mutableStateOf<Task?>(null) }
    // An entry being added at the hour he tapped: which day, and which minute (NO_TIME: none).
    var addingAt by remember { mutableStateOf<AddAt?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val tasksByDay = remember(uiState.allTasks) {
        uiState.allTasks.groupBy { DateTimeUtils.getStartOfDay(it.dueDate) }
    }

    // What is actually behind him: an unfinished, timed task from an earlier day. A block of
    // today whose hour has passed is not overdue until the day is over, and a done entry or an
    // occasion never is, so none of those reach this list.
    val nowMillis = System.currentTimeMillis()
    val overdue = remember(uiState.allTasks, today, nowMillis / 60_000L) {
        uiState.allTasks
            // Late is the deadline when there is one, and the scheduled time when there is not.
            // An untimed entry with a deadline can be late; one without can never be.
            .filter { task -> Deadlines.isLate(task, nowMillis, today) }
            // The most recently missed first: that is the one the button acts on.
            .sortedWith(
                compareByDescending<Task> { Deadlines.latenessOrder(it) }
            )
    }

    // Saves every field of an entry, changing only what the calendar touched.
    fun save(
        task: Task,
        dueDate: Long,
        dueTime: String?,
        durationMinutes: Int = task.durationMinutes
    ) {
        viewModel.updateTask(
            id = task.id,
            title = task.title,
            description = task.description,
            dueDate = dueDate,
            dueTime = dueTime,
            priority = task.priority,
            category = task.category,
            recurrenceType = task.recurrenceType,
            recurrenceDays = task.recurrenceDays,
            durationMinutes = durationMinutes,
            kind = task.kind
        )
    }

    // Deleting from the calendar asks nothing first: it deletes and offers the way back, which
    // is one tap on an entry he just deleted rather than a dialog in front of every delete.
    fun deleteWithUndo(task: Task, howFar: RecurrenceScope = RecurrenceScope.THIS_ONLY) {
        scope.launch {
            // A repeating entry can take the ones after it too, so the undo puts back whatever
            // actually went, not just the one that was tapped.
            val removed = viewModel.deleteTaskNow(task.id, howFar)
            val result = snackbarHostState.showSnackbar(
                message = if (isArabic) "تم حذف \"${task.title}\"" else "Deleted \"${task.title}\"",
                actionLabel = if (isArabic) "تراجع" else "Undo",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.restoreTasks(removed.ifEmpty { listOf(task) })
            }
        }
    }

    // A dropped block keeps the new time and offers the old one back.
    fun moveWithUndo(task: Task, newDay: Long, newTime: String?) {
        if (DateTimeUtils.getStartOfDay(newDay) == DateTimeUtils.getStartOfDay(task.dueDate) &&
            newTime == task.dueTime
        ) {
            return
        }
        scope.launch {
            save(task, newDay, newTime)
            val movedTo = if (DateTimeUtils.getStartOfDay(newDay) ==
                DateTimeUtils.getStartOfDay(task.dueDate)
            ) {
                newTime.orEmpty()
            } else {
                // Another day: name it, or the hour alone would read as the same day.
                CalendarMonth.dayTitle(newDay, isArabic) + newTime?.let { ", $it" }.orEmpty()
            }
            val result = snackbarHostState.showSnackbar(
                message = if (isArabic) "تم النقل إلى $movedTo" else "Moved to $movedTo",
                actionLabel = if (isArabic) "تراجع" else "Undo",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) save(task, task.dueDate, task.dueTime)
        }
    }

    // A stretched edge keeps the new length, and the old one is one tap away.
    fun resizeWithUndo(task: Task, newDay: Long, newTime: String?, newDuration: Int) {
        if (newDuration == task.durationMinutes && newTime == task.dueTime) return
        scope.launch {
            save(task, newDay, newTime, newDuration)
            val result = snackbarHostState.showSnackbar(
                message = if (isArabic) {
                    "المدة الآن ${durationLabel(newDuration, isArabic)}"
                } else {
                    "Now ${durationLabel(newDuration, isArabic)} long"
                },
                actionLabel = if (isArabic) "تراجع" else "Undo",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                save(task, task.dueDate, task.dueTime, task.durationMinutes)
            }
        }
    }

    // "Move to now": the next quarter hour, so it lands ahead of him rather than in the past.
    // Any write to a task reschedules its alarm, so the reminder follows the new time, and the
    // undo writes the old time back, which puts the old alarm back.
    fun moveOverdueToNow(task: Task) {
        val time = TimeGrid.formatHourMinute(TimeGrid.nextQuarterHour(TimeGrid.nowMinutes()))
        scope.launch {
            save(task, today, time)
            val result = snackbarHostState.showSnackbar(
                message = if (isArabic) "تم نقلها إلى $time" else "Moved to $time",
                actionLabel = if (isArabic) "تراجع" else "Undo",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) save(task, task.dueDate, task.dueTime)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {

            // ── header: the arrows page by the unit on screen ────────────────
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        when (mode) {
                            CalendarMode.DAY -> selectedDay = CalendarMonth.addDays(selectedDay, -1)
                            CalendarMode.WEEK -> anchor = CalendarMonth.addDays(anchor, -7)
                            CalendarMode.MONTH -> anchor = CalendarMonth.addMonths(anchor, -1)
                        }
                    },
                    modifier = Modifier.testTag("calendar_prev")
                ) {
                    // The row is RTL, so the first button sits on the right; in RTL a
                    // "previous" chevron points right, which is what the mirrored arrow draws.
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = if (isArabic) "السابق" else "Previous"
                    )
                }
                Text(
                    text = when (mode) {
                        CalendarMode.DAY -> CalendarMonth.dayTitle(selectedDay, isArabic)
                        CalendarMode.WEEK -> CalendarMonth.weekTitle(anchor, isArabic)
                        CalendarMode.MONTH -> CalendarMonth.monthTitle(anchor, isArabic)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).testTag("calendar_title")
                )
                IconButton(
                    onClick = {
                        when (mode) {
                            CalendarMode.DAY -> selectedDay = CalendarMonth.addDays(selectedDay, 1)
                            CalendarMode.WEEK -> anchor = CalendarMonth.addDays(anchor, 7)
                            CalendarMode.MONTH -> anchor = CalendarMonth.addMonths(anchor, 1)
                        }
                    },
                    modifier = Modifier.testTag("calendar_next")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = if (isArabic) "التالي" else "Next"
                    )
                }
            }

            // ── one control for the three views, under the title ─────────────
            // Paging away from today leaves a small way back, and it disappears again the
            // moment he is on today, so the header stays quiet.
            val onToday = when (mode) {
                CalendarMode.DAY -> CalendarMonth.isSameDay(selectedDay, today)
                CalendarMode.WEEK -> CalendarMonth.isSameWeek(anchor, today)
                CalendarMode.MONTH -> CalendarMonth.isSameMonth(anchor, today)
            }
            Box(modifier = Modifier.fillMaxWidth()) {
                CalendarModeRow(
                    mode = mode,
                    isArabic = isArabic,
                    onSelect = { picked ->
                        mode = picked
                        // A day picked from a paged month or week is the day that is on screen.
                        if (picked == CalendarMode.DAY &&
                            !CalendarMonth.isSameMonth(anchor, selectedDay)
                        ) {
                            selectedDay = anchor
                        }
                    },
                    modifier = Modifier.align(Alignment.Center)
                )
                if (!onToday) {
                    Text(
                        text = if (isArabic) "اليوم" else "Today",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .background(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                // Back to today in whichever unit is on screen.
                                when (mode) {
                                    CalendarMode.DAY -> selectedDay = today
                                    CalendarMode.WEEK -> anchor = today
                                    CalendarMode.MONTH -> anchor = today
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("calendar_today_chip")
                    )
                }
            }

            when (mode) {
                CalendarMode.DAY -> DayPane(
                    day = selectedDay,
                    nowMinutesOverride = nowMinutesOverride,
                    showCompleted = showCompleted,
                    onToggleCompleted = {
                        showCompleted = !showCompleted
                        settings.setShowCompleted(showCompleted)
                    },
                    tasks = tasksByDay[selectedDay].orEmpty(),
                    overdue = if (CalendarMonth.isSameDay(selectedDay, today)) overdue else emptyList(),
                    isArabic = isArabic,
                    onCompleteOverdue = { viewModel.toggleTask(it.id) },
                    onMoveOverdueToNow = { moveOverdueToNow(it) },
                    onOpenTask = { editingTask = it },
                    onMoveTask = { task, newDay, newTime -> moveWithUndo(task, newDay, newTime) },
                    onResizeTask = { task, newDay, newTime, duration ->
                        resizeWithUndo(task, newDay, newTime, duration)
                    },
                    onTapMinutes = { minutes -> addingAt = AddAt(selectedDay, minutes) },
                    onCreateAt = { day, start, duration ->
                        addingAt = AddAt(day, start, duration)
                    },
                    onAddWithoutTime = { addingAt = AddAt(selectedDay, NO_TIME) },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )

                CalendarMode.WEEK -> WeekTimeGrid(
                    anchor = anchor,
                    tasksByDay = tasksByDay,
                    showCompleted = showCompleted,
                    today = today,
                    isArabic = isArabic,
                    onOpenDay = { day ->
                        selectedDay = day
                        mode = CalendarMode.DAY
                    },
                    onOpenTask = { editingTask = it },
                    onMoveTask = { task, newDay, newTime -> moveWithUndo(task, newDay, newTime) },
                    onResizeTask = { task, newDay, newTime, duration ->
                        resizeWithUndo(task, newDay, newTime, duration)
                    },
                    onCreateAt = { day, start, duration ->
                        addingAt = AddAt(day, start, duration)
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )

                CalendarMode.MONTH -> {
                    // The month is a way in: a day opens its timeline, and the boxes keep their
                    // pills and their overflow count.
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        CalendarMonth.weekdayLabels(isArabic).forEach { label ->
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    val days = remember(anchor) { CalendarMonth.grid(anchor) }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("calendar_month_grid")
                    ) {
                        days.chunked(7).forEach { week ->
                            Row(
                                modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                week.forEach { cellDay ->
                                    DayBox(
                                        day = cellDay,
                                        inMonth = CalendarMonth.isSameMonth(cellDay, anchor),
                                        isToday = CalendarMonth.isSameDay(cellDay, today),
                                        tasks = tasksByDay[DateTimeUtils.getStartOfDay(cellDay)].orEmpty(),
                                        isArabic = isArabic,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            selectedDay = DateTimeUtils.getStartOfDay(cellDay)
                                            mode = CalendarMode.DAY
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        )
    }

    // ── editing an entry from the calendar ─────────────────────────────────
    // No time field: the block's place on the grid is the time, and its height is the duration.
    editingTask?.let { task ->
        TaskFormBottomSheet(
            taskToEdit = task,
            hideTimeField = true,
            showDurationField = true,
            // An occasion has nothing to tick off, so the sheet does not offer it.
            onToggleDone = if (task.isOccasion) {
                null
            } else {
                { done -> if (done != task.isCompleted) viewModel.toggleTask(task.id) }
            },
            onDelete = { howFar ->
                editingTask = null
                deleteWithUndo(task, howFar)
            },
            isArabic = isArabic,
            onDismiss = { editingTask = null },
            onSubmit = { form ->
                viewModel.updateTask(
                    id = task.id,
                    title = form.title,
                    description = form.description,
                    dueDate = form.dueDate,
                    dueTime = form.dueTime,
                    priority = form.priority,
                    category = form.category,
                    recurrenceType = form.recurrenceType,
                    recurrenceDays = form.recurrenceDays,
                    durationMinutes = form.durationMinutes,
                    kind = form.kind,
                    deadlineAt = form.deadlineAt,
                    deadlineTouched = true,
                    recurrenceEnd = form.recurrenceEnd,
                    recurrenceCount = form.recurrenceCount,
                    recurrenceUntil = form.recurrenceUntil,
                    scope = form.scope
                )
                editingTask = null
            }
        )
    }

    // ── a new entry, starting at the hour he tapped ────────────────────────
    addingAt?.let { at ->
        TaskFormBottomSheet(
            initialDueDate = at.day,
            initialDueTime = if (at.minutes == NO_TIME) null else TimeGrid.formatHourMinute(at.minutes),
            initialDurationMinutes = at.duration,
            hideTimeField = true,
            showDurationField = true,
            isArabic = isArabic,
            onDismiss = { addingAt = null },
            onSubmit = { form ->
                viewModel.addTask(
                    title = form.title,
                    description = form.description,
                    dueDate = form.dueDate,
                    dueTime = form.dueTime,
                    priority = form.priority,
                    category = form.category,
                    recurrenceType = form.recurrenceType,
                    recurrenceDays = form.recurrenceDays,
                    durationMinutes = form.durationMinutes,
                    kind = form.kind,
                    deadlineAt = form.deadlineAt,
                    recurrenceEnd = form.recurrenceEnd,
                    recurrenceCount = form.recurrenceCount,
                    recurrenceUntil = form.recurrenceUntil
                )
                addingAt = null
            }
        )
    }
}

/** Which of the three views the calendar is showing. */
private enum class CalendarMode { DAY, WEEK, MONTH }

/**
 * One control for the three views, under the title: يوم, أسبوع, شهر. It replaces the old two-way
 * switch and the separate "today" button, so there is one way to change what the calendar shows
 * and it opens on the day.
 */
@Composable
private fun CalendarModeRow(
    mode: CalendarMode,
    isArabic: Boolean,
    onSelect: (CalendarMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(bottom = 4.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        listOf(
            CalendarMode.DAY to (if (isArabic) "يوم" else "Day"),
            CalendarMode.WEEK to (if (isArabic) "أسبوع" else "Week"),
            CalendarMode.MONTH to (if (isArabic) "شهر" else "Month")
        ).forEach { (option, label) ->
            val selected = option == mode
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .background(
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable { onSelect(option) }
                    .padding(horizontal = 16.dp, vertical = 5.dp)
                    .testTag(
                        when (option) {
                            CalendarMode.DAY -> "calendar_mode_day"
                            CalendarMode.WEEK -> "calendar_mode_week"
                            CalendarMode.MONTH -> "calendar_mode_month"
                        }
                    )
            )
        }
    }
}

/** A new entry starting on [day] at [minutes] past midnight, or with no hour at all. */
private data class AddAt(val day: Long, val minutes: Int, val duration: Int? = null)

private const val NO_TIME = -1

/**
 * One day in the month. The number, then a small bar per entry in that entry's category color, and
 * "+N" when there are more than fit, so the box never overflows.
 */
@Composable
private fun DayBox(
    day: Long,
    inMonth: Boolean,
    isToday: Boolean,
    tasks: List<Task>,
    isArabic: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    // Pending tasks first so the visible bars are the ones still to do.
    val ordered = tasks.sortedBy { it.isCompleted }
    // Three bars fit when nothing else is in the box; with a remainder to print, one bar
    // makes way so the count never spills over the edge.
    val maxBars = if (ordered.size > 4) 3 else 4
    val shown = ordered.take(maxBars)
    val extra = ordered.size - shown.size

    val shape = RoundedCornerShape(10.dp)
    val borderColor = when {
        isToday -> MaterialTheme.colorScheme.primary
        inMonth -> MaterialTheme.colorScheme.outlineVariant
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(
                color = if (inMonth) {
                    MaterialTheme.colorScheme.surface
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
                },
                shape = shape
            )
            .border(if (isToday) 1.5.dp else 1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 3.dp)
            .testTag("calendar_day_" + CalendarMonth.dayOfMonth(day)),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = CalendarMonth.dayOfMonth(day).toString(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
            color = when {
                !inMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                isToday -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            }
        )
        Spacer(Modifier.height(2.dp))
        shown.forEach { task ->
            val color = CategoryColors.colorFor(task.category)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .height(6.dp)
                    .then(
                        // An occasion is a fixed thing, so its bar is a hollow one: the box shows
                        // at a glance what is left to do and what is only happening.
                        if (task.isOccasion) {
                            Modifier.border(1.dp, color, RoundedCornerShape(2.dp))
                        } else {
                            Modifier.background(
                                color = color.copy(alpha = if (task.isCompleted) 0.35f else 1f),
                                shape = RoundedCornerShape(2.dp)
                            )
                        }
                    )
            )
        }
        if (extra > 0) {
            Text(
                text = "+$extra",
                // "+2" is a sign and a number, not an Arabic sentence: keep it left to right so
                // the plus does not jump to the other side of the digit.
                style = MaterialTheme.typography.labelSmall.copy(
                    textDirection = androidx.compose.ui.text.style.TextDirection.Ltr
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

/**
 * Today, or any day he lands on: the 24 hours of it on the same hour scale as the week, the
 * entries placed at their hours and as tall as they last, and the ones without a time in a strip
 * above.
 *
 * Tapping an entry opens it. Tapping an empty hour starts one there, so the sheet never asks for
 * a time.
 */
@Composable
private fun DayPane(
    day: Long,
    nowMinutesOverride: Int? = null,
    showCompleted: Boolean = false,
    onToggleCompleted: () -> Unit = {},
    tasks: List<Task>,
    /** Unfinished entries from earlier days, shown above today's own timeline. */
    overdue: List<Task>,
    isArabic: Boolean,
    onOpenTask: (Task) -> Unit,
    onCompleteOverdue: (Task) -> Unit,
    onMoveOverdueToNow: (Task) -> Unit,
    onMoveTask: (Task, Long, String?) -> Unit,
    onResizeTask: (Task, Long, String?, Int) -> Unit,
    onTapMinutes: (Int) -> Unit,
    onCreateAt: (Long, Int, Int) -> Unit,
    onAddWithoutTime: () -> Unit,
    modifier: Modifier = Modifier
) {
    val now = nowMinutesOverride ?: rememberNowMinutes()
    // The progress figure is about things to finish, so occasions are not in it.
    val thingsToDo = tasks.filter { !it.isOccasion }
    val doneCount = thingsToDo.count { it.isCompleted }
    // A completed entry that is collapsed is not drawn, but it still counts in the day's
    // scheduled figure: the figures are about the plan, not about what is on screen.
    val drawn = remember(tasks, showCompleted) {
        if (showCompleted) tasks else tasks.filter { !it.isCompleted }
    }
    val unscheduled = remember(drawn) {
        TimelineLayout.unscheduled(drawn).sortedBy { it.isCompleted }
    }
    val isToday = CalendarMonth.isSameDay(day, DateTimeUtils.getTodayStartOfDay())

    // How full the day is. The row keeps its height whether or not there is a line to show, so
    // the grid under it never moves as blocks come and go.
    val fillLine = remember(tasks, isToday, now) {
        DayLoad.line(tasks, isToday, now, isArabic)
    }
    // A header line must never wrap, at any font scale: if the words do not fit, the figures stay
    // and the words go.
    val compactFillLine = remember(tasks, isToday, now) {
        DayLoad.compactLine(tasks, isToday, now, isArabic)
    }
    var fillIsCompact by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("calendar_day_screen")
    ) {
        if (thingsToDo.isNotEmpty()) {
            Text(
                text = if (isArabic) {
                    "تم $doneCount من ${thingsToDo.size}"
                } else {
                    "$doneCount of ${thingsToDo.size} done"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = 16.dp, top = 2.dp, bottom = 2.dp)
                    .testTag("calendar_day_progress")
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (fillLine != null) {
                Text(
                    text = if (fillIsCompact && compactFillLine != null) compactFillLine else fillLine,
                    // A line height that fits the row, so a vertical squeeze is never mistaken
                    // for the words not fitting.
                    style = MaterialTheme.typography.labelSmall.copy(lineHeight = 13.sp),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { result ->
                        // It did not fit: the words go, the two figures stay.
                        if (result.hasVisualOverflow && !fillIsCompact) fillIsCompact = true
                    },
                    modifier = Modifier.testTag("calendar_day_fill")
                )
            }
        }

        // The completed entries have a line of their own under the header: it is there on a day
        // that has one, and it never covers the grid or moves it.
        val completedCount = remember(tasks) { tasks.count { it.isCompleted } }
        if (completedCount > 0) {
            CompletedRow(
                count = completedCount,
                expanded = showCompleted,
                isArabic = isArabic,
                onToggle = onToggleCompleted
            )
        }

        if (overdue.isNotEmpty()) {
            OverdueBand(
                tasks = overdue,
                isArabic = isArabic,
                onOpen = onOpenTask,
                onComplete = onCompleteOverdue,
                onMoveToNow = onMoveOverdueToNow
            )
        }

        if (unscheduled.isNotEmpty()) {
            UnscheduledStrip(tasks = unscheduled, isArabic = isArabic, onOpen = onOpenTask)
        }

        DayTimeline(
            day = day,
            nowMinutesOverride = nowMinutesOverride,
            // Only what is shown is drawn. The figures above are computed from every entry, so a
            // hidden completed one still counts as scheduled.
            tasks = drawn,
            isArabic = isArabic,
            isToday = isToday,
            onOpenTask = onOpenTask,
            onMoveTask = onMoveTask,
            onResizeTask = onResizeTask,
            onTapMinutes = onTapMinutes,
            onCreateAt = onCreateAt,
            modifier = Modifier.weight(1f).fillMaxWidth()
        )

        Button(
            onClick = onAddWithoutTime,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 16.dp)
                .testTag("calendar_add_task"),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
            Text(
                text = if (isArabic) "إضافة مهمة بدون وقت" else "Add a task without a time",
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

/**
 * Completed entries are out of the way by default, with one quiet line to bring them back: how
 * many are hidden, and a chevron that opens them. The line keeps its height either way, so the
 * grid under it does not move when the count changes.
 */
@Composable
private fun CompletedRow(
    count: Int,
    expanded: Boolean,
    isArabic: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .clickable { onToggle() }
            .padding(horizontal = 16.dp)
            .testTag("calendar_completed_row"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (isArabic) "$count منجز" else "$count done",
            style = MaterialTheme.typography.labelMedium,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.testTag("calendar_completed_count")
        )
        Icon(
            imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(start = 4.dp)
                .size(16.dp)
                .testTag("calendar_completed_chevron")
        )
    }
}

/**
 * The backlog, folded into one row above today: what was left unfinished on an earlier day.
 *
 * A repeating entry is one chip, not one per missed day: it says what it is, how many are missed
 * and when the last one was, and opening it lists the days themselves, each with its own way to
 * finish it or bring it to now. An entry that does not repeat keeps a chip of its own with its
 * day. The single button moves the most recently missed occurrence of all, and the red ring marks
 * the chip that holds it.
 */
@Composable
private fun OverdueBand(
    tasks: List<Task>,
    isArabic: Boolean,
    today: Long = DateTimeUtils.getTodayStartOfDay(),
    onOpen: (Task) -> Unit,
    onComplete: (Task) -> Unit,
    onMoveToNow: (Task) -> Unit,
    modifier: Modifier = Modifier
) {
    val groups = remember(tasks, today) { groupOverdue(tasks) }
    val newest = tasks.firstOrNull() ?: return
    // Which series he opened, to see the days inside it.
    var openSeries by remember(tasks) { mutableStateOf<String?>(null) }
    val opened = groups.firstOrNull { it.seriesId != null && it.seriesId == openSeries }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .testTag("calendar_overdue_band")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isArabic) "متأخر · ${tasks.size}" else "Overdue · ${tasks.size}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("calendar_overdue_label")
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = if (isArabic) "انقل إلى الآن" else "Move to now",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.error, RoundedCornerShape(10.dp))
                    .clickable { onMoveToNow(newest) }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("calendar_overdue_move")
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.testTag("calendar_overdue_strip")
        ) {
            items(groups, key = { it.seriesId ?: it.newest.id }) { group ->
                val color = CategoryColors.colorFor(group.newest.category)
                // The ring sits on the chip that holds the occurrence the button would move.
                val isTarget = group.tasks.any { it.id == newest.id }
                Row(
                    modifier = Modifier
                        .background(color.copy(alpha = 0.18f), RoundedCornerShape(10.dp))
                        .border(
                            width = if (isTarget) 2.dp else 1.dp,
                            color = if (isTarget) {
                                MaterialTheme.colorScheme.error
                            } else {
                                color.copy(alpha = 0.55f)
                            },
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            if (group.isSeries) {
                                openSeries = if (openSeries == group.seriesId) null else group.seriesId
                            } else {
                                onOpen(group.newest)
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag(
                            if (group.isSeries) {
                                "calendar_overdue_series_${group.seriesId}"
                            } else {
                                "calendar_overdue_${group.newest.id}"
                            }
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (group.isSeries) {
                            seriesChipText(group, isArabic, today)
                        } else {
                            group.title
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!group.isSeries) {
                        val note = if (group.newest.deadlineAt != null) {
                            if (isArabic) "فات آخر معاد" else "Deadline passed"
                        } else {
                            TimelineLayout.startMinutes(group.newest)?.let {
                                TimeGrid.formatHourMinute(it)
                            }
                        }
                        note?.let { text ->
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = text,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // The days inside the series he opened: each with its own date, its own way to finish it
        // and its own way to bring it to now.
        opened?.let { group ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 4.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("calendar_overdue_series_list")
            ) {
                group.tasks.forEach { task ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .testTag("calendar_overdue_occurrence_${task.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = CalendarMonth.dayTitle(task.dueDate, isArabic),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (isArabic) "تم" else "Done",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .background(
                                    MaterialTheme.colorScheme.primary,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { onComplete(task) }
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                .testTag("calendar_overdue_done_${task.id}")
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isArabic) "الآن" else "Now",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .background(
                                    MaterialTheme.colorScheme.error,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { onMoveToNow(task) }
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                .testTag("calendar_overdue_now_${task.id}")
                        )
                    }
                }
            }
        }
    }
}

/**
 * The day as 24 hours, on the same scale as the week: hour lines, half-hour lines, the line for
 * the current time, an entry at its hour and as tall as its duration, and overlapping entries
 * side by side instead of on top of each other.
 */
@Composable
private fun DayTimeline(
    day: Long,
    nowMinutesOverride: Int? = null,
    tasks: List<Task>,
    isArabic: Boolean,
    isToday: Boolean,
    onOpenTask: (Task) -> Unit,
    onMoveTask: (Task, Long, String?) -> Unit,
    onResizeTask: (Task, Long, String?, Int) -> Unit,
    onTapMinutes: (Int) -> Unit,
    onCreateAt: (Long, Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val now = nowMinutesOverride ?: rememberNowMinutes()
    // Today opens with the current hour a third of the way down; any other day opens at eight.
    val scroll = rememberGridScroll(
        key = day,
        openAtMinutes = if (isToday) now else null,
        fallbackHour = 8
    )
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    BoxWithConstraints(modifier = modifier) {
        val gridWidth = maxWidth - rememberHourGutterWidth()
        val drag = remember(day, gridWidth) {
            TimeGridDrag(
                dayStarts = listOf(day),
                density = density,
                hourHeight = TimeGrid.HOUR_HEIGHT,
                columnWidth = gridWidth,
                rtl = rtl
            )
        }
        val resizing = drag.resizePreview
        val preview = drag.preview ?: resizing

        // The list is placed from the entries themselves and never from the drag: the carried
        // block is a layer of its own, so nothing here is rewritten while he moves.
        val slots = remember(tasks) { TimelineLayout.place(tasks) }

        // The block being drawn on empty space, if any.
        var draft by remember { mutableStateOf<DraftBlock?>(null) }

        LaunchedEffect(drag.state != null) {
            if (drag.state != null) drag.autoScroll(scroll)
        }

        // The range he is drawing, in the gutter where the hours are.
        draft?.let { drawn ->
            DraftRangeChip(
                text = draftRangeText(drawn),
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp)
            )
        }

        // A pulled edge has nothing to sit beside, so its length is named along the bottom.
        // A carried block carries its own time under it.
        resizing?.let { landed ->
            DragTargetChip(
                text = TimeGrid.formatHourMinute(landed.minutes) + " · " +
                    durationLabel(landed.task.durationMinutes, isArabic),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)
            )
        }

        Row(modifier = Modifier.fillMaxSize()) {
            HourGutter(scroll = scroll)

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(scroll)
                    .testTag("calendar_timeline")
            ) {
              Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(TimeGrid.totalHeight)
                ) {
                    TimeGridBackground(
                        dayColumns = 1,
                        nowMinutes = if (isToday) now else null,
                        todayColumn = null,
                        modifier = Modifier.matchParentSize()
                    )

                    // Behind the blocks, so a tap on an entry belongs to the entry. A tap starts
                    // an entry at that hour, as it always has; a long press draws one from there.
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .testTag("calendar_day_empty")
                            .pointerInput(day) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val longPress = awaitLongPressOrCancellation(down.id)
                                    if (longPress == null) {
                                        val up = waitForUpOrCancellation()
                                        if (up != null) {
                                            up.consume()
                                            onTapMinutes(
                                                TimeGrid.minutesAt(
                                                    up.position.y,
                                                    size.height.toFloat()
                                                )
                                            )
                                        }
                                    } else {
                                        val gridHeight = size.height.toFloat()
                                        val anchor =
                                            TimeGrid.minutesAt(longPress.position.y, gridHeight)
                                        var drawn = draftFrom(anchor, anchor)
                                        draft = drawn
                                        var ended = false
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change =
                                                event.changes.firstOrNull { it.id == down.id }
                                                    ?: break
                                            drawn = draftFrom(
                                                anchor,
                                                TimeGrid.minutesAt(change.position.y, gridHeight)
                                            )
                                            draft = drawn
                                            if (change.changedToUpIgnoreConsumed()) {
                                                change.consume()
                                                ended = true
                                                break
                                            }
                                            change.consume()
                                        }
                                        draft = null
                                        if (ended) {
                                            onCreateAt(day, drawn.startMinutes, drawn.durationMinutes)
                                        }
                                    }
                                }
                            }
                    )

                    // The block he is carrying: drawn over the grid at his finger, moving in
                    // pixels while the entry below it stays where it was.
                    drag.state?.let { held ->
                        CarriedBlock(
                            task = held.task,
                            minutes = held.minutes,
                            isArabic = isArabic,
                            modifier = Modifier
                                .offset {
                                    androidx.compose.ui.unit.IntOffset(
                                        0,
                                        (
                                            with(density) { TimeGrid.topFor(held.fromMinutes).toPx() } +
                                                held.dy
                                            ).toInt()
                                    )
                                }
                                .testTag("calendar_carried_block")
                        )
                    }

                    slots.forEach { slot ->
                        Box(
                            modifier = Modifier
                                .offset(
                                    x = gridWidth * (slot.column / slot.columns.toFloat()),
                                    y = TimeGrid.topFor(slot.startMinutes)
                                )
                                .fillMaxWidth(1f / slot.columns)
                                .height(TimeGrid.heightFor(slot.durationMinutes))
                                .padding(horizontal = 2.dp, vertical = 1.dp)
                        ) {
                            TimeBlock(
                                slot = slot,
                                narrow = false,
                                dragging = drag.state?.task?.id == slot.task.id,
                                // Only the block the clock is inside counts down, and every one
                                // of a stack of overlapping blocks that holds it counts its own.
                                remainingMinutes = if (
                                    isToday && now >= slot.startMinutes &&
                                    now <= slot.startMinutes + slot.durationMinutes
                                ) {
                                    slot.startMinutes + slot.durationMinutes - now
                                } else {
                                    null
                                },
                                isArabic = isArabic,
                                onOpen = { onOpenTask(slot.task) },
                                onLift = {
                                    drag.lift(
                                        task = slot.task,
                                        fromMinutes = slot.startMinutes,
                                        fromDayIndex = 0
                                    )
                                },
                                onDrag = { dx, dy -> drag.moveBy(deltaX = dx, deltaY = dy) },
                                onDrop = {
                                    // The entry as it was before it was lifted: the slot carries
                                    // the preview.
                                    val original = drag.state?.task
                                    val landed = drag.release()
                                    if (original != null && landed != null) {
                                        onMoveTask(original, landed.day, landed.task.dueTime)
                                    }
                                },
                                onCancel = { drag.cancel() },
                                onResizeStart = { edge ->
                                    drag.beginResize(
                                        task = slot.task,
                                        fromMinutes = slot.startMinutes,
                                        fromDuration = slot.durationMinutes,
                                        edge = edge
                                    )
                                },
                                onResize = { dy -> drag.resizeBy(dy) },
                                onResizeEnd = {
                                    val original = drag.resize?.task
                                    val landed = drag.finishResize()
                                    if (original != null && landed != null) {
                                        onResizeTask(
                                            original,
                                            landed.day,
                                            landed.task.dueTime,
                                            landed.task.durationMinutes
                                        )
                                    }
                                },
                                onResizeCancel = { drag.cancelResize() }
                            )
                        }
                    }

                    // Drawn last, so the block he is drawing shows even over an entry it crosses.
                    draft?.let { drawn -> DraftBlockView(draft = drawn) }
                }
                // Room under the last hour, so a block at the end of the day can scroll clear of
                // the button that sits at the bottom of this screen.
                Spacer(Modifier.height(76.dp))
              }
            }
        }
    }
}
