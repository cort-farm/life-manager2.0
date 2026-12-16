package com.example.ui.tasks

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AssignmentTurnedIn
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.Task
import com.example.ui.components.EmptyStateView
import com.example.ui.components.AppCard
import com.example.ui.components.ProgressLine
import com.example.ui.theme.Sizes
import com.example.ui.theme.Space
import com.example.util.DateTimeUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(
    viewModel: TasksViewModel,
    isArabic: Boolean,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshCurrentDay()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        viewModel.refreshCurrentDay()
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val uiState by viewModel.uiState.collectAsState()
    val taskToDelete by viewModel.taskToDelete.collectAsState()
    val taskToEdit by viewModel.taskToEdit.collectAsState()

    var showAddSheet by remember { mutableStateOf(false) }
    var showImportSheet by remember { mutableStateOf(false) }
    var showBulkDeleteDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()

    // Track collapsed state for groups
    val collapsedGroups = remember { mutableStateMapOf<String, Boolean>() }

    // Bulk delete: long press starts picking, then every tap ticks or unticks.
    val selectionMode = uiState.isSelectionMode
    val selectedIds = uiState.selectedTaskIds

    // System back leaves picking first, before it changes tab or closes the app.
    BackHandler(enabled = selectionMode) { viewModel.clearSelection() }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (!selectionMode) {
                FloatingActionButton(
                    onClick = {
                        viewModel.setTaskToEdit(null)
                        showAddSheet = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(56.dp)
                        .testTag("add_task_fab")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = if (isArabic) "إضافة مهمة" else "Add Task",
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (selectionMode) {
                TaskSelectionToolbar(
                    selectedCount = selectedIds.size,
                    isArabic = isArabic,
                    onClose = { viewModel.clearSelection() },
                    onSelectAll = { viewModel.selectAll(uiState.displayedTasks.map { it.id }) },
                    onDelete = { showBulkDeleteDialog = true }
                )
            } else {
                val progress = if (uiState.todayTotalCount > 0) {
                    uiState.todayCompletedCount.toFloat() / uiState.todayTotalCount
                } else 0f

                AppCard(
                    modifier = Modifier.padding(horizontal = Space.screen),
                    contentPadding = PaddingValues(horizontal = Space.card, vertical = Space.md)
                ) {
                    ProgressLine(
                        title = if (isArabic) "مهام اليوم" else "Today's tasks",
                        supporting = if (isArabic) {
                            "${uiState.todayCompletedCount} من ${uiState.todayTotalCount} · ${(progress * 100).toInt()}%"
                        } else {
                            "${uiState.todayCompletedCount} of ${uiState.todayTotalCount} · ${(progress * 100).toInt()}%"
                        },
                        progress = progress
                    )
                }

                // Filters: one scrolling row, same chip shape as every other screen.
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = Space.screen, vertical = Space.md),
                    horizontalArrangement = Arrangement.spacedBy(Space.sm)
                ) {
                    items(TaskFilter.values()) { filter ->
                        val selected = uiState.selectedFilter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.setFilter(filter) },
                            label = { Text(if (isArabic) filter.titleAr else filter.titleEn) },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}")
                        )
                    }
                }

                // Import is a secondary action, so it sits as a quiet text button
                // instead of a full-width outlined button above the list.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Space.screen),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = { showImportSheet = true },
                        modifier = Modifier.testTag("import_tasks_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentPaste,
                            contentDescription = null,
                            modifier = Modifier.size(Sizes.iconSmall)
                        )
                        Spacer(modifier = Modifier.width(Space.xs))
                        Text(if (isArabic) "استيراد مهام" else "Import tasks")
                    }
                }
            }

            // Task Content: Grouped List or Filtered List
            if (uiState.displayedTasks.isEmpty()) {
                // Empty state
                val emptyTitle = when (uiState.selectedFilter) {
                    TaskFilter.TODAY -> if (isArabic) "لا توجد مهام مجدولة لليوم" else "No tasks for today"
                    TaskFilter.ALL -> if (isArabic) "قائمتك خالية من المهام" else "Your task list is empty"
                }

                val emptySubtitle = if (isArabic) {
                    "أضف مهامك الجديدة لتنظيم يومك وزيادة إنتاجيتك بسهولة."
                } else {
                    "Add tasks to keep your schedule organized and stay on track."
                }

                EmptyStateView(
                    icon = Icons.Default.AssignmentTurnedIn,
                    title = emptyTitle,
                    subtitle = emptySubtitle,
                    actionButtonText = if (isArabic) "+ إضافة مهمة جديدة" else "+ Add New Task",
                    onActionClick = {
                        viewModel.setTaskToEdit(null)
                        showAddSheet = true
                    },
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().testTag("tasks_list"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (uiState.selectedFilter == TaskFilter.ALL) {
                        // Display by Groups (Overdue, Today, Tomorrow, Upcoming, Completed)
                        uiState.groupedTasks.forEach { group ->
                            val groupKey = group.titleEn
                            val isCollapsed = collapsedGroups[groupKey] ?: false

                            item(key = "header_$groupKey") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 10.dp, bottom = 4.dp)
                                        .clickable(enabled = group.isCollapsible) {
                                            collapsedGroups[groupKey] = !isCollapsed
                                        },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isArabic) group.titleAr else group.titleEn,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (group.titleEn.startsWith("Overdue")) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )

                                    if (group.isCollapsible) {
                                        Icon(
                                            imageVector = if (isCollapsed) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                                            contentDescription = if (isCollapsed) "Expand" else "Collapse",
                                            tint = MaterialTheme.colorScheme.outline
                                        )
                                    }
                                }
                            }

                            if (!isCollapsed) {
                                items(group.tasks, key = { it.id }) { task ->
                                    TaskItemCard(
                                        task = task,
                                        isArabic = isArabic,
                                        onToggleCompletion = { viewModel.toggleTask(task.id) },
                                        onEdit = {
                                            viewModel.setTaskToEdit(task)
                                            showAddSheet = true
                                        },
                                        onDelete = { viewModel.setTaskToDelete(task) },
                                        selectionMode = selectionMode,
                                        isSelected = task.id in selectedIds,
                                        onLongPress = { viewModel.startSelection(task.id) },
                                        onToggleSelection = { viewModel.toggleSelection(task.id) }
                                    )
                                }
                            }
                        }
                    } else {
                        // Display flat list for the selected filter
                        items(uiState.displayedTasks, key = { it.id }) { task ->
                            TaskItemCard(
                                task = task,
                                isArabic = isArabic,
                                onToggleCompletion = { viewModel.toggleTask(task.id) },
                                onEdit = {
                                    viewModel.setTaskToEdit(task)
                                    showAddSheet = true
                                },
                                onDelete = { viewModel.setTaskToDelete(task) },
                                selectionMode = selectionMode,
                                isSelected = task.id in selectedIds,
                                onLongPress = { viewModel.startSelection(task.id) },
                                onToggleSelection = { viewModel.toggleSelection(task.id) }
                            )
                        }
                    }
                }
            }
        }

        // Add / Edit Task Bottom Sheet
        if (showAddSheet) {
            TaskFormBottomSheet(
                taskToEdit = taskToEdit,
                isArabic = isArabic,
                onDismiss = {
                    showAddSheet = false
                    viewModel.setTaskToEdit(null)
                },
                onSubmit = { form ->
                    if (taskToEdit != null) {
                        viewModel.updateTask(
                            id = taskToEdit!!.id,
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
                    } else {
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
                    }
                }
            )
        }

        if (showImportSheet) {
            TaskImportSheet(
                isArabic = isArabic,
                existing = uiState.allTasks,
                onConfirm = { tasks ->
                    showImportSheet = false
                    viewModel.importTasks(tasks) { ids ->
                        uiScope.launch {
                            val r = snackbarHostState.showSnackbar(
                                message = if (isArabic) "تمت إضافة ${ids.size} مهمة" else "Added ${ids.size} tasks",
                                actionLabel = if (isArabic) "تراجع" else "Undo",
                                duration = SnackbarDuration.Long
                            )
                            if (r == SnackbarResult.ActionPerformed) viewModel.undoImport(ids)
                        }
                    }
                },
                onDismiss = { showImportSheet = false }
            )
        }

        // Delete Confirmation Dialog (single task)
        taskToDelete?.let { task ->
            DeleteTaskConfirmationDialog(
                task = task,
                isArabic = isArabic,
                onConfirm = { viewModel.confirmDeleteTask() },
                onDismiss = { viewModel.setTaskToDelete(null) }
            )
        }

        // Delete Confirmation Dialog (everything ticked in picking mode)
        if (showBulkDeleteDialog) {
            BulkDeleteTasksDialog(
                count = selectedIds.size,
                includesRecurring = uiState.allTasks.any { it.id in selectedIds && it.isRecurring },
                isArabic = isArabic,
                onConfirm = {
                    val deletedCount = selectedIds.size
                    showBulkDeleteDialog = false
                    viewModel.deleteSelectedTasks()
                    uiScope.launch {
                        snackbarHostState.showSnackbar(
                            message = if (isArabic) {
                                "تم حذف $deletedCount من المهام"
                            } else {
                                "Deleted $deletedCount tasks"
                            }
                        )
                    }
                },
                onDismiss = { showBulkDeleteDialog = false }
            )
        }
    }
}

/**
 * Replaces the progress card and the filter chips while tasks are being picked:
 * how many are ticked, select all, and delete everything ticked.
 */
@Composable
private fun TaskSelectionToolbar(
    selectedCount: Int,
    isArabic: Boolean,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("selection_toolbar"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("selection_close_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = if (isArabic) "إنهاء التحديد" else "Exit selection",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = if (isArabic) "تم تحديد $selectedCount" else "$selectedCount selected",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("selection_count")
            )

            Spacer(modifier = Modifier.weight(1f))

            TextButton(
                onClick = onSelectAll,
                modifier = Modifier.testTag("selection_select_all_btn")
            ) {
                Text(if (isArabic) "تحديد الكل" else "Select all")
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("selection_delete_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = if (isArabic) "حذف المحدد" else "Delete selected",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
