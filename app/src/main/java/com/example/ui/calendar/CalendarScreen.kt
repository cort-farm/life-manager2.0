package com.example.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Task
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.ui.components.HairLine
import com.example.ui.components.AppCard
import com.example.ui.components.SectionHeader
import com.example.ui.tasks.TaskFormBottomSheet
import com.example.ui.tasks.TasksViewModel
import com.example.util.DateTimeUtils

/**
 * The schedule tab: a month of boxes, each showing its day's tasks as small colored bars, and a
 * screen of its own for any day he taps.
 *
 * The month is the month and the day is the day, the way a calendar he already knows works: the
 * grid never carries a list underneath it, and the day screen has its own back path.
 *
 * It shares [TasksViewModel] with the Tasks tab on purpose: one pipeline, one place tasks are
 * written, so a task added here is the same task there, with the same reminders and repeats.
 */
@Composable
fun CalendarScreen(
    viewModel: TasksViewModel,
    isArabic: Boolean,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val today = remember { DateTimeUtils.getTodayStartOfDay() }

    var anchor by rememberSaveable { mutableLongStateOf(today) }
    // Month or week, in the same tab. He asked for both, switchable.
    var showWeek by rememberSaveable { mutableStateOf(false) }
    // The day whose own screen is open, or null while the calendar is showing.
    var openDay by rememberSaveable { mutableStateOf<Long?>(null) }

    val tasksByDay = remember(uiState.allTasks) {
        uiState.allTasks.groupBy { DateTimeUtils.getStartOfDay(it.dueDate) }
    }

    val day = openDay
    if (day != null) {
        CalendarDayScreen(
            day = day,
            tasks = tasksByDay[day].orEmpty(),
            isArabic = isArabic,
            onBack = { openDay = null },
            onToggle = { taskId -> viewModel.toggleTask(taskId) },
            onAdd = { title, description, dueDate, dueTime, durationMinutes, priority, category, recurrenceType, recurrenceDays ->
                viewModel.addTask(
                    title = title,
                    description = description,
                    dueDate = dueDate,
                    dueTime = dueTime,
                    priority = priority,
                    category = category,
                    recurrenceType = recurrenceType,
                    recurrenceDays = recurrenceDays,
                    durationMinutes = durationMinutes
                )
            },
            modifier = modifier
        )
        return
    }

    val days = remember(anchor) { CalendarMonth.grid(anchor) }

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 12.dp)) {

        // ── month header ────────────────────────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    anchor = if (showWeek) {
                        CalendarMonth.addDays(anchor, -7)
                    } else {
                        CalendarMonth.addMonths(anchor, -1)
                    }
                },
                modifier = Modifier.testTag("calendar_prev_month")
            ) {
                // The row is RTL, so the first button sits on the right; in RTL a "previous"
                // chevron points right, which is what the mirrored Left arrow draws.
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = if (isArabic) "الشهر السابق" else "Previous month"
                )
            }
            Text(
                text = if (showWeek) {
                    CalendarMonth.weekTitle(anchor, isArabic)
                } else {
                    CalendarMonth.monthTitle(anchor, isArabic)
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).testTag("calendar_month_title")
            )
            IconButton(
                onClick = {
                    anchor = if (showWeek) {
                        CalendarMonth.addDays(anchor, 7)
                    } else {
                        CalendarMonth.addMonths(anchor, 1)
                    }
                },
                modifier = Modifier.testTag("calendar_next_month")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = if (isArabic) "الشهر القادم" else "Next month"
                )
            }
            TextButton(
                onClick = { anchor = today },
                modifier = Modifier.testTag("calendar_today")
            ) {
                Text(if (isArabic) "اليوم" else "Today", fontSize = 13.sp)
            }
        }

        // ── month / week switch ─────────────────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            listOf(false to (if (isArabic) "شهر" else "Month"), true to (if (isArabic) "أسبوع" else "Week"))
                .forEach { (week, label) ->
                    val selected = week == showWeek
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
                            .clickable { showWeek = week }
                            .padding(horizontal = 14.dp, vertical = 5.dp)
                            .testTag(if (week) "calendar_mode_week" else "calendar_mode_month")
                    )
                }
        }

        // ── weekday header (the month grid needs it; the week columns label themselves) ──
        if (!showWeek) Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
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

        if (showWeek) {
            WeekColumns(
                anchor = anchor,
                tasksByDay = tasksByDay,
                today = today,
                isArabic = isArabic,
                onOpenDay = { openDay = it },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
            Spacer(Modifier.height(4.dp))
            return@Column
        }

        // ── the month: six rows of boxes, filling the screen ────────────────
        Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                        onClick = { openDay = DateTimeUtils.getStartOfDay(cellDay) }
                    )
                }
            }
        }
        }

        Spacer(Modifier.height(4.dp))
    }
}

/**
 * The week: seven columns, Saturday first, each showing its day's tasks as colored bars in time
 * order. Tapping a column opens that day's own screen, same as tapping a box in the month.
 */
@Composable
private fun WeekColumns(
    anchor: Long,
    tasksByDay: Map<Long, List<Task>>,
    today: Long,
    isArabic: Boolean,
    onOpenDay: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val days = remember(anchor) { CalendarMonth.week(anchor) }
    val labels = CalendarMonth.weekdayLabels(isArabic)

    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        days.forEachIndexed { index, day ->
            val start = DateTimeUtils.getStartOfDay(day)
            val dayTasks = (tasksByDay[start] ?: emptyList()).sortedWith(
                compareBy<Task>({ it.isCompleted }, { it.dueTime.orEmpty() }, { it.title })
            )
            val isToday = CalendarMonth.isSameDay(day, today)
            val shown = dayTasks.take(8)
            val extra = dayTasks.size - shown.size

            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 220.dp, max = 460.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .border(
                        if (isToday) 1.5.dp else 1.dp,
                        if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(10.dp)
                    )
                    .clickable { onOpenDay(start) }
                    .padding(3.dp)
                    .testTag("calendar_week_day_" + CalendarMonth.dayOfMonth(day)),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = labels[index],
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = CalendarMonth.dayOfMonth(day).toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(3.dp))
                shown.forEach { task ->
                    val color = CategoryColors.colorFor(task.category)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 1.dp)
                            .background(
                                color = if (task.isCompleted) color.copy(alpha = 0.16f) else color,
                                shape = RoundedCornerShape(4.dp)
                            )
                            .padding(horizontal = 2.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (task.isCompleted) color else Color.White,
                            textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (extra > 0) {
                    Text(
                        text = "+$extra",
                        style = MaterialTheme.typography.labelSmall.copy(
                            textDirection = androidx.compose.ui.text.style.TextDirection.Ltr
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * One day in the month. The number, then a small bar per task in that task's category color, and
 * "+N" when there are more tasks than fit, so the box never overflows.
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .height(6.dp)
                    .background(
                        color = CategoryColors.colorFor(task.category)
                            .copy(alpha = if (task.isCompleted) 0.35f else 1f),
                        shape = RoundedCornerShape(2.dp)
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
 * One day on its own screen: the 24 hours of it, the tasks placed at their hours, the tasks
 * without a time in a strip above, and a way back to the month.
 *
 * Tapping an empty hour adds a task starting there; the hour he taps is the time, so the sheet
 * never asks for one.
 */
@Composable
private fun CalendarDayScreen(
    day: Long,
    tasks: List<Task>,
    isArabic: Boolean,
    onBack: () -> Unit,
    onToggle: (String) -> Unit,
    onAdd: (
        String, String, Long, String?, Int, com.example.model.TaskPriority, String,
        com.example.model.RecurrenceType, Set<Int>
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    // null: closed. NO_TIME: add a task with no hour, into the strip. Anything else: that minute.
    var addingAt by remember { mutableStateOf<Int?>(null) }

    val doneCount = tasks.count { it.isCompleted }
    val slots = remember(tasks) { TimelineLayout.place(tasks) }
    val unscheduled = remember(tasks) {
        TimelineLayout.unscheduled(tasks).sortedBy { it.isCompleted }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("calendar_day_screen")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("calendar_day_back")) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = if (isArabic) "رجوع" else "Back"
                )
            }
            Text(
                text = CalendarMonth.dayTitle(day, isArabic),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (tasks.isNotEmpty()) {
                Text(
                    text = if (isArabic) {
                        "تم $doneCount من ${tasks.size}"
                    } else {
                        "$doneCount of ${tasks.size} done"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("calendar_day_progress")
                )
            }
        }

        if (unscheduled.isNotEmpty()) {
            UnscheduledStrip(tasks = unscheduled, isArabic = isArabic, onToggle = onToggle)
        }

        DayTimeline(
            slots = slots,
            isArabic = isArabic,
            onToggle = onToggle,
            onTapHour = { hour -> addingAt = hour * 60 },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )

        Button(
            onClick = { addingAt = NO_TIME },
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

    addingAt?.let { minutes ->
        val time = if (minutes == NO_TIME) null else formatHourMinute(minutes)
        TaskFormBottomSheet(
            initialDueDate = day,
            initialDueTime = time,
            hideTimeField = true,
            isArabic = isArabic,
            onDismiss = { addingAt = null },
            onSubmit = { title, description, dueDate, dueTime, priority, category, recurrenceType, recurrenceDays ->
                onAdd(
                    title, description, dueDate, dueTime,
                    if (time == null) TimelineLayout.DEFAULT_DURATION_MINUTES else 60,
                    priority, category, recurrenceType, recurrenceDays
                )
                addingAt = null
            }
        )
    }
}

private const val NO_TIME = -1

/** "09:00" from minutes past midnight. */
private fun formatHourMinute(minutes: Int): String {
    val h = (minutes / 60).coerceIn(0, 23)
    val m = (minutes % 60).coerceIn(0, 59)
    return String.format(java.util.Locale.US, "%02d:%02d", h, m)
}

/** Tasks with no hour yet: a horizontal strip of colored chips above the timeline. */
@Composable
private fun UnscheduledStrip(
    tasks: List<Task>,
    isArabic: Boolean,
    onToggle: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Text(
            text = if (isArabic) "بدون وقت" else "No time yet",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp)
                .testTag("calendar_unscheduled_label")
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.testTag("calendar_unscheduled_strip")
        ) {
            items(tasks, key = { it.id }) { task ->
                val color = CategoryColors.colorFor(task.category)
                Row(
                    modifier = Modifier
                        .background(color.copy(alpha = if (task.isCompleted) 0.35f else 1f), RoundedCornerShape(10.dp))
                        .clickable { onToggle(task.id) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("calendar_unscheduled_${task.id}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * The day as 24 hours. A task sits at its start hour and is as tall as its duration; tasks that
 * overlap share the width instead of covering each other. Tapping an empty hour starts a task
 * there.
 */
@Composable
private fun DayTimeline(
    slots: List<TimelineLayout.Slot>,
    isArabic: Boolean,
    onToggle: (String) -> Unit,
    onTapHour: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val hourHeight = 46.dp
    val totalHeight = hourHeight * TimelineLayout.HOURS_IN_DAY
    val scroll = rememberScrollState()
    // A day starts at midnight but nobody reads it there: open around the morning.
    LaunchedEffect(Unit) {
        scroll.scrollTo((7 * hourHeight.value).toInt().let { (it * 2.75f).toInt() })
    }

    Row(modifier = modifier) {
        // Hour gutter: on the right in Arabic, on the left in English, because the row is RTL.
        Column(modifier = Modifier.width(46.dp).verticalScroll(scroll)) {
            repeat(TimelineLayout.HOURS_IN_DAY) { hour ->
                Box(modifier = Modifier.height(hourHeight).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    Text(
                        text = formatHourMinute(hour * 60),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .testTag("calendar_timeline")
        ) {
            val gridWidth = maxWidth
            Column(modifier = Modifier.fillMaxWidth().height(totalHeight)) {
                repeat(TimelineLayout.HOURS_IN_DAY) { hour ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(hourHeight)
                            .clickable { onTapHour(hour) }
                    ) {
                        HairLine()
                    }
                }
            }

            slots.forEach { slot ->
                val columnWidth = gridWidth / slot.columns
                val top = hourHeight * (slot.startMinutes / 60f)
                val height = (hourHeight * (slot.durationMinutes / 60f)).coerceAtLeast(18.dp)
                Box(
                    modifier = Modifier
                        .offset(x = columnWidth * slot.column, y = top)
                        .width(columnWidth)
                        .height(height)
                        .padding(2.dp)
                ) {
                    TimelineBlock(slot = slot, onToggle = { onToggle(slot.task.id) })
                }
            }
        }
    }
}

/** A task on the timeline, carrying its category color across the whole card. */
@Composable
private fun TimelineBlock(
    slot: TimelineLayout.Slot,
    onToggle: () -> Unit
) {
    val color = CategoryColors.colorFor(slot.task.category)
    // A 15 or 30 minute block is shorter than a line of Arabic text, so the label is measured
    // without the block's height limit and allowed to spill rather than being cut in half.
    val isShort = slot.durationMinutes <= 30

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                // A done task keeps its color as a wash with colored text: readable, still
                // obviously the same task, and not a grey ghost.
                color = if (slot.task.isCompleted) color.copy(alpha = 0.16f) else color,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onToggle)
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .testTag("calendar_block_${slot.task.id}")
    ) {
        Text(
            text = slot.task.title,
            style = if (isShort) {
                MaterialTheme.typography.labelSmall
            } else {
                MaterialTheme.typography.labelMedium
            },
            color = if (slot.task.isCompleted) color else Color.White,
            fontWeight = FontWeight.SemiBold,
            textDecoration = if (slot.task.isCompleted) TextDecoration.LineThrough else null,
            maxLines = if (isShort) 1 else 3,
            softWrap = !isShort,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                .testTag("calendar_block_text_${slot.task.id}")
        )
    }
}
