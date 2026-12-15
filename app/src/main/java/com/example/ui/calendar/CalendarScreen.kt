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
    // The day whose own screen is open, or null while the month is showing.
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
            onAdd = { title, description, dueDate, dueTime, priority, category, recurrenceType, recurrenceDays ->
                viewModel.addTask(
                    title = title,
                    description = description,
                    dueDate = dueDate,
                    dueTime = dueTime,
                    priority = priority,
                    category = category,
                    recurrenceType = recurrenceType,
                    recurrenceDays = recurrenceDays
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
                onClick = { anchor = CalendarMonth.addMonths(anchor, -1) },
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
                text = CalendarMonth.monthTitle(anchor, isArabic),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).testTag("calendar_month_title")
            )
            IconButton(
                onClick = { anchor = CalendarMonth.addMonths(anchor, 1) },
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

        // ── weekday header ──────────────────────────────────────────────────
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

/** One day on its own screen: its tasks, the add action, and a way back to the month. */
@Composable
private fun CalendarDayScreen(
    day: Long,
    tasks: List<Task>,
    isArabic: Boolean,
    onBack: () -> Unit,
    onToggle: (String) -> Unit,
    onAdd: (
        String, String, Long, String?, com.example.model.TaskPriority, String,
        com.example.model.RecurrenceType, Set<Int>
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    var adding by remember { mutableStateOf(false) }

    val ordered = remember(tasks) {
        tasks.sortedWith(compareBy<Task>({ it.isCompleted }, { it.dueTime.orEmpty() }, { it.title }))
    }
    val doneCount = ordered.count { it.isCompleted }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("calendar_day_screen")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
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
            if (ordered.isNotEmpty()) {
                Text(
                    text = if (isArabic) {
                        "تم $doneCount من ${ordered.size}"
                    } else {
                        "$doneCount of ${ordered.size} done"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("calendar_day_progress")
                )
            }
        }

        if (ordered.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isArabic) "لا توجد مهام في هذا اليوم" else "Nothing on this day yet",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("calendar_day_empty")
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).testTag("calendar_day_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(ordered, key = { it.id }) { task ->
                    DayTaskRow(
                        task = task,
                        isArabic = isArabic,
                        onToggle = { onToggle(task.id) }
                    )
                }
            }
        }

        Button(
            onClick = { adding = true },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(bottom = 4.dp)
                .testTag("calendar_add_task"),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
            Text(
                text = if (isArabic) "إضافة مهمة لهذا اليوم" else "Add a task to this day",
                fontWeight = FontWeight.SemiBold
            )
        }
    }

    if (adding) {
        TaskFormBottomSheet(
            initialDueDate = day,
            isArabic = isArabic,
            onDismiss = { adding = false },
            onSubmit = { title, description, dueDate, dueTime, priority, category, recurrenceType, recurrenceDays ->
                onAdd(title, description, dueDate, dueTime, priority, category, recurrenceType, recurrenceDays)
                adding = false
            }
        )
    }
}

/** A task on the day screen: a color stripe for its category, and a tap anywhere to toggle it. */
@Composable
private fun DayTaskRow(
    task: Task,
    isArabic: Boolean,
    onToggle: () -> Unit
) {
    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calendar_task_${task.id}"),
        onClick = onToggle,
        contentPadding = PaddingValues(0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(width = 4.dp, height = 40.dp)
                    .background(
                        color = CategoryColors.colorFor(task.category),
                        shape = RoundedCornerShape(2.dp)
                    )
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(
                            color = if (task.isCompleted) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.Transparent
                            },
                            shape = CircleShape
                        )
                        .then(
                            if (task.isCompleted) {
                                Modifier
                            } else {
                                Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (task.isCompleted) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Spacer(Modifier.size(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                        color = if (task.isCompleted) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = listOfNotNull(
                        task.dueTime?.takeIf { it.isNotBlank() },
                        task.category.takeIf { it.isNotBlank() }
                    ).joinToString("  ·  ")
                    if (subtitle.isNotEmpty()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
