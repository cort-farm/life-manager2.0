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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import java.util.Calendar

/**
 * The schedule: a month he can page through, the selected day's tasks under it, and a task he
 * adds straight into the day he tapped.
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

    // Any day inside the month being shown; the grid is drawn from it.
    var anchor by rememberSaveable { mutableLongStateOf(today) }
    var selectedDay by rememberSaveable { mutableLongStateOf(today) }
    var addingForDay by remember { mutableStateOf<Long?>(null) }

    val tasksByDay = remember(uiState.allTasks) {
        uiState.allTasks.groupBy { DateTimeUtils.getStartOfDay(it.dueDate) }
    }
    val days = remember(anchor) { CalendarMonth.grid(anchor) }
    val dayTasks = remember(tasksByDay, selectedDay) {
        (tasksByDay[selectedDay] ?: emptyList()).sortedWith(
            compareBy<Task>({ it.isCompleted }, { it.dueTime.orEmpty() }, { it.title })
        )
    }
    val doneCount = dayTasks.count { it.isCompleted }

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 16.dp)) {

        // ── month header ────────────────────────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { anchor = CalendarMonth.addMonths(anchor, -1) },
                modifier = Modifier.testTag("calendar_prev_month")
            ) {
                // RTL: the "back" chevron points the other way.
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = if (isArabic) "الشهر السابق" else "Previous month"
                )
            }
            Text(
                text = CalendarMonth.monthTitle(anchor, isArabic),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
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
                onClick = {
                    anchor = today
                    selectedDay = today
                },
                modifier = Modifier.testTag("calendar_today")
            ) {
                Text(if (isArabic) "اليوم" else "Today", fontSize = 13.sp)
            }
        }

        // ── weekday header ──────────────────────────────────────────────────
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            CalendarMonth.weekdayLabels(isArabic).forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // ── the grid ────────────────────────────────────────────────────────
        days.chunked(7).forEach { week ->
            Row(modifier = Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    DayCell(
                        day = day,
                        inMonth = CalendarMonth.isSameMonth(day, anchor),
                        selected = CalendarMonth.isSameDay(day, selectedDay),
                        isToday = CalendarMonth.isSameDay(day, today),
                        tasks = tasksByDay[DateTimeUtils.getStartOfDay(day)].orEmpty(),
                        isArabic = isArabic,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            selectedDay = DateTimeUtils.getStartOfDay(day)
                            // Paging past a month boundary follows the tap, like a real calendar.
                            if (!CalendarMonth.isSameMonth(day, anchor)) anchor = day
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // ── the selected day ────────────────────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionHeader(
                title = CalendarMonth.dayTitle(selectedDay, isArabic),
                modifier = Modifier.weight(1f)
            )
            if (dayTasks.isNotEmpty()) {
                Text(
                    text = if (isArabic) {
                        "تم $doneCount من ${dayTasks.size}"
                    } else {
                        "$doneCount of ${dayTasks.size} done"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("calendar_day_progress")
                )
            }
        }

        if (dayTasks.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isArabic) {
                        "لا توجد مهام في هذا اليوم"
                    } else {
                        "Nothing on this day yet"
                    },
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
                items(dayTasks, key = { it.id }) { task ->
                    DayTaskRow(
                        task = task,
                        isArabic = isArabic,
                        onToggle = { viewModel.toggleTask(task.id) }
                    )
                }
            }
        }

        // ── add into the selected day ───────────────────────────────────────
        Button(
            onClick = { addingForDay = selectedDay },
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

    addingForDay?.let { day ->
        TaskFormBottomSheet(
            initialDueDate = day,
            isArabic = isArabic,
            onDismiss = { addingForDay = null },
            onSubmit = { title, description, dueDate, dueTime, priority, category, recurrenceType, recurrenceDays ->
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
                addingForDay = null
            }
        )
    }
}

/** One square in the month: the number, a ring when it is today, a dot when the day has tasks. */
@Composable
private fun DayCell(
    day: Long,
    inMonth: Boolean,
    selected: Boolean,
    isToday: Boolean,
    tasks: List<Task>,
    isArabic: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val pending = tasks.count { !it.isCompleted }
    val dotColor = when {
        pending > 0 -> MaterialTheme.colorScheme.primary
        tasks.isNotEmpty() -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> Color.Transparent
    }
    val numberColor = when {
        selected -> MaterialTheme.colorScheme.onPrimary
        !inMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        isToday -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Box(
        modifier = modifier
            .height(46.dp)
            .clickable(onClick = onClick)
            .testTag("calendar_day_" + CalendarMonth.dayOfMonth(day)),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        shape = CircleShape
                    )
                    .then(
                        if (isToday && !selected) {
                            Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = CalendarMonth.dayOfMonth(day).toString(),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected || isToday) FontWeight.Bold else FontWeight.Normal,
                    color = numberColor
                )
            }
            Spacer(Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .background(dotColor, CircleShape)
                    .alpha(if (!inMonth) 0.4f else 1f)
            )
        }
    }
}

/** A task in the selected day: tap the whole row to mark it done. */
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
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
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
