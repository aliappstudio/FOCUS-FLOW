package com.example.ui.tasks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.model.FocusTask
import com.example.data.model.Goal
import com.example.data.model.RecurrenceType
import com.example.data.model.Subtask
import com.example.data.model.TaskPriority
import com.example.domain.ProductivityAnalytics
import com.example.ui.components.FocusCard
import com.example.ui.components.FriendlyEmptyState
import com.example.ui.components.PriorityPill
import com.example.ui.components.TagPill
import com.example.ui.theme.FocusCoral
import com.example.ui.theme.FocusCoralSoft
import com.example.ui.theme.FocusPurple
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class TaskTimeFilter(val label: String) {
    ALL("All"),
    TODAY("Today"),
    WEEK("This Week"),
    OVERDUE("Overdue")
}

private enum class TaskSortOption(val label: String) {
    PRIORITY("Priority"),
    DATE("Date"),
    CATEGORY("Category")
}

@Composable
fun TasksScreen(
    tasks: List<FocusTask>,
    subtasks: List<Subtask>,
    goals: List<Goal>,
    openNewTaskSheetSignal: Int,
    onToggleTask: (FocusTask) -> Unit,
    onSaveTask: (FocusTask, List<String>) -> Unit,
    onDeleteTask: (String) -> Unit,
    onAddSubtask: (String, String, Long) -> Unit,
    onToggleSubtask: (Subtask) -> Unit,
    onDeleteSubtask: (String) -> Unit,
    onAskAiBreakdown: (FocusTask) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var timeFilter by remember { mutableStateOf(TaskTimeFilter.ALL) }
    var priorityFilter by remember { mutableStateOf<TaskPriority?>(null) }
    var sortOption by remember { mutableStateOf(TaskSortOption.PRIORITY) }
    var showCompleted by remember { mutableStateOf(true) }

    var editingTask by remember { mutableStateOf<FocusTask?>(null) }
    var showSheet by remember { mutableStateOf(false) }

    // Open new task sheet when signaled from Dashboard Quick Add
    androidx.compose.runtime.LaunchedEffect(openNewTaskSheetSignal) {
        if (openNewTaskSheetSignal > 0) {
            editingTask = null
            showSheet = true
        }
    }

    val today = remember { LocalDate.now() }
    val todayKey = remember(today) { ProductivityAnalytics.dateKey(today) }
    val weekKeys = remember(today) { (0..6).map { ProductivityAnalytics.dateKey(today.plusDays(it.toLong())) }.toSet() }

    val filteredTasks = remember(tasks, searchQuery, timeFilter, priorityFilter, sortOption, showCompleted, todayKey, weekKeys) {
        tasks.filter { task ->
            val matchesSearch = searchQuery.isBlank() ||
                task.title.contains(searchQuery, ignoreCase = true) ||
                task.description.contains(searchQuery, ignoreCase = true) ||
                task.category.contains(searchQuery, ignoreCase = true) ||
                task.labels.any { it.contains(searchQuery, ignoreCase = true) }
            val matchesCompleted = showCompleted || !task.completed
            val matchesPriority = priorityFilter == null || task.safePriority() == priorityFilter
            val matchesTime = when (timeFilter) {
                TaskTimeFilter.ALL -> true
                TaskTimeFilter.TODAY -> task.scheduledDateKey == todayKey ||
                    (task.dueDateEpochMillis?.let { ProductivityAnalytics.epochMillisToDateKey(it) == todayKey } == true)
                TaskTimeFilter.WEEK -> task.scheduledDateKey in weekKeys ||
                    (task.dueDateEpochMillis?.let { ProductivityAnalytics.epochMillisToDateKey(it) in weekKeys } == true)
                TaskTimeFilter.OVERDUE -> ProductivityAnalytics.isTaskOverdue(task)
            }
            matchesSearch && matchesCompleted && matchesPriority && matchesTime
        }.sortedWith { a, b ->
            if (a.completed != b.completed) {
                if (a.completed) 1 else -1
            } else {
                when (sortOption) {
                    TaskSortOption.PRIORITY -> b.safePriority().weight.compareTo(a.safePriority().weight)
                    TaskSortOption.DATE -> (a.dueDateEpochMillis ?: Long.MAX_VALUE).compareTo(b.dueDateEpochMillis ?: Long.MAX_VALUE)
                    TaskSortOption.CATEGORY -> a.category.compareTo(b.category, ignoreCase = true)
                }
            }
        }
    }

    val completedCount = remember(tasks) { tasks.count { it.completed } }
    val overdueCount = remember(tasks) { tasks.count { ProductivityAnalytics.isTaskOverdue(it) } }
    val progress = if (tasks.isEmpty()) 0f else completedCount.toFloat() / tasks.size.toFloat()

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingTask = null
                    showSheet = true
                },
                containerColor = FocusPurple,
                contentColor = Color.White,
                modifier = Modifier.testTag("add_task_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Create Task")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("Tasks", style = MaterialTheme.typography.headlineLarge)
                Spacer(Modifier.height(8.dp))
                FocusCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$completedCount of ${tasks.size} completed",
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (overdueCount > 0) {
                                TagPill(
                                    label = "$overdueCount overdue",
                                    backgroundColor = FocusCoralSoft,
                                    contentColor = Color(0xFFB91C1C)
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search tasks, categories, labels...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tasks_search_input")
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(TaskTimeFilter.entries) { filter ->
                        FilterChip(
                            selected = timeFilter == filter,
                            onClick = { timeFilter = filter },
                            label = { Text(filter.label) }
                        )
                    }
                    items(TaskPriority.entries) { prio ->
                        FilterChip(
                            selected = priorityFilter == prio,
                            onClick = { priorityFilter = if (priorityFilter == prio) null else prio },
                            label = { Text(prio.label) }
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(TaskSortOption.entries) { sort ->
                            FilterChip(
                                selected = sortOption == sort,
                                onClick = { sortOption = sort },
                                label = { Text("Sort: ${sort.label}") }
                            )
                        }
                    }
                    TextButton(onClick = { showCompleted = !showCompleted }) {
                        Text(if (showCompleted) "Hide Done" else "Show Done")
                    }
                }
            }

            if (filteredTasks.isEmpty()) {
                item {
                    FriendlyEmptyState(
                        icon = Icons.Rounded.CheckCircle,
                        title = "No matching tasks",
                        subtitle = "Tap the + button to create a task with deadlines, priority, and subtasks."
                    )
                }
            } else {
                items(filteredTasks, key = { it.id }) { task ->
                    val taskSubtasks = subtasks.filter { it.taskId == task.id }.sortedBy { it.sortOrder }
                    TaskItemCard(
                        task = task,
                        subtasks = taskSubtasks,
                        onToggleTask = { onToggleTask(task) },
                        onEdit = {
                            editingTask = task
                            showSheet = true
                        },
                        onToggleSubtask = onToggleSubtask,
                        onAddSubtask = { title ->
                            onAddSubtask(task.id, title, taskSubtasks.size.toLong())
                        },
                        onDeleteSubtask = onDeleteSubtask,
                        onAskAiBreakdown = { onAskAiBreakdown(task) }
                    )
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showSheet) {
        TaskEditorSheet(
            initialTask = editingTask,
            goals = goals,
            onDismiss = { showSheet = false },
            onSave = { task, newSubtasks ->
                onSaveTask(task, newSubtasks)
                showSheet = false
            },
            onDelete = if (editingTask != null) {
                {
                    onDeleteTask(editingTask!!.id)
                    showSheet = false
                }
            } else null
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskItemCard(
    task: FocusTask,
    subtasks: List<Subtask>,
    onToggleTask: () -> Unit,
    onEdit: () -> Unit,
    onToggleSubtask: (Subtask) -> Unit,
    onAddSubtask: (String) -> Unit,
    onDeleteSubtask: (String) -> Unit,
    onAskAiBreakdown: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var newSubTitle by remember { mutableStateOf("") }
    val overdue = ProductivityAnalytics.isTaskOverdue(task)

    FocusCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("task_card_${task.id}"),
        borderColor = if (overdue) FocusCoral else MaterialTheme.colorScheme.outlineVariant
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Checkbox(
                    checked = task.completed,
                    onCheckedChange = { onToggleTask() }
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onEdit)
                ) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium,
                        textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None,
                        color = if (task.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                    )
                    if (task.description.isNotBlank()) {
                        Text(
                            text = task.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit task")
                }
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(
                        if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = "Expand subtasks"
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PriorityPill(task.safePriority())
                TagPill(label = task.category)
                if (task.scheduledDateKey != null) {
                    TagPill(
                        label = task.scheduledDateKey,
                        backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (task.safeRecurrence() != RecurrenceType.NONE) {
                    TagPill(label = task.safeRecurrence().label)
                }
                if (overdue) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = "Overdue", tint = FocusCoral, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Overdue", style = MaterialTheme.typography.labelSmall, color = FocusCoral, fontWeight = FontWeight.Bold)
                    }
                }
                if (subtasks.isNotEmpty()) {
                    TagPill(label = "${subtasks.count { it.completed }}/${subtasks.size} steps")
                }
                task.labels.forEach { lbl ->
                    TagPill(
                        label = "#$lbl",
                        backgroundColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    subtasks.forEach { sub ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(checked = sub.completed, onCheckedChange = { onToggleSubtask(sub) })
                            Text(
                                text = sub.title,
                                style = MaterialTheme.typography.bodyMedium,
                                textDecoration = if (sub.completed) TextDecoration.LineThrough else TextDecoration.None,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { onDeleteSubtask(sub.id) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Delete subtask", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newSubTitle,
                            onValueChange = { newSubTitle = it },
                            placeholder = { Text("Add subtask...") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (newSubTitle.isNotBlank()) {
                                    onAddSubtask(newSubTitle.trim())
                                    newSubTitle = ""
                                }
                            }
                        ) {
                            Text("Add")
                        }
                    }
                    OutlinedButton(
                        onClick = onAskAiBreakdown,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Ask FocusFlow AI to suggest steps")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorSheet(
    initialTask: FocusTask?,
    goals: List<Goal>,
    onDismiss: () -> Unit,
    onSave: (FocusTask, List<String>) -> Unit,
    onDelete: (() -> Unit)?
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf(initialTask?.title ?: "") }
    var description by remember { mutableStateOf(initialTask?.description ?: "") }
    var priority by remember { mutableStateOf(initialTask?.safePriority() ?: TaskPriority.MEDIUM) }
    var category by remember { mutableStateOf(initialTask?.category ?: "Work") }
    var labelsText by remember { mutableStateOf(initialTask?.labels?.joinToString(", ") ?: "") }
    var recurrence by remember { mutableStateOf(initialTask?.safeRecurrence() ?: RecurrenceType.NONE) }
    var durationMinutes by remember { mutableIntStateOf(initialTask?.durationMinutes ?: 30) }
    var selectedDateKey by remember {
        mutableStateOf(initialTask?.scheduledDateKey ?: ProductivityAnalytics.todayDateKey())
    }
    var selectedGoalId by remember { mutableStateOf(initialTask?.goalId) }
    var subtaskDraft by remember { mutableStateOf("") }
    val newSubtasks = remember { mutableStateListOf<String>() }

    val today = remember { LocalDate.now() }
    val datePresets = remember(today) {
        listOf(
            "Today" to ProductivityAnalytics.dateKey(today),
            "Tomorrow" to ProductivityAnalytics.dateKey(today.plusDays(1)),
            "Next Week" to ProductivityAnalytics.dateKey(today.plusDays(7))
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initialTask == null) "New Task" else "Edit Task",
                    style = MaterialTheme.typography.headlineSmall
                )
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete task", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Task title *") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_title_input")
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Text("Priority", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TaskPriority.entries.forEach { p ->
                    FilterChip(
                        selected = priority == p,
                        onClick = { priority = p },
                        label = { Text(p.label) }
                    )
                }
            }

            Text("Category", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Work", "Personal", "Health", "Learning", "Finance").forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat) }
                    )
                }
            }

            OutlinedTextField(
                value = labelsText,
                onValueChange = { labelsText = it },
                label = { Text("Custom labels (comma-separated)") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Text("Schedule Date", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                datePresets.forEach { (label, key) ->
                    FilterChip(
                        selected = selectedDateKey == key,
                        onClick = { selectedDateKey = key },
                        label = { Text(label) }
                    )
                }
            }

            Text("Duration & Recurrence", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(15, 25, 30, 45, 60, 90)) { mins ->
                    FilterChip(
                        selected = durationMinutes == mins,
                        onClick = { durationMinutes = mins },
                        label = { Text("${mins}m") }
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(RecurrenceType.entries) { rec ->
                    FilterChip(
                        selected = recurrence == rec,
                        onClick = { recurrence = rec },
                        leadingIcon = if (rec != RecurrenceType.NONE) {
                            { Icon(Icons.Rounded.Repeat, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        label = { Text(rec.label) }
                    )
                }
            }

            if (goals.isNotEmpty()) {
                Text("Link to Goal (Optional)", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedGoalId == null,
                            onClick = { selectedGoalId = null },
                            label = { Text("None") }
                        )
                    }
                    items(goals.filter { !it.completed }) { g ->
                        FilterChip(
                            selected = selectedGoalId == g.id,
                            onClick = { selectedGoalId = g.id },
                            label = { Text(g.title.take(24)) }
                        )
                    }
                }
            }

            if (initialTask == null) {
                Text("Checklist Subtasks", style = MaterialTheme.typography.titleSmall)
                newSubtasks.forEachIndexed { idx, sub ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("• $sub", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = { newSubtasks.removeAt(idx) }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove step")
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = subtaskDraft,
                        onValueChange = { subtaskDraft = it },
                        placeholder = { Text("Add step...") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            if (subtaskDraft.isNotBlank()) {
                                newSubtasks.add(subtaskDraft.trim())
                                subtaskDraft = ""
                            }
                        }
                    ) { Text("Add") }
                }
            }

            Button(
                onClick = {
                    val parsedDate = runCatching { LocalDate.parse(selectedDateKey) }.getOrNull() ?: today
                    val dueEpoch = parsedDate.atTime(18, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    val labels = labelsText.split(",").map { it.trim() }.filter { it.isNotBlank() }.take(10)
                    val resultTask = (initialTask ?: FocusTask()).copy(
                        title = title.trim(),
                        description = description.trim(),
                        priority = priority.name,
                        category = category,
                        labels = labels,
                        scheduledDateKey = selectedDateKey,
                        dueDateEpochMillis = initialTask?.dueDateEpochMillis ?: dueEpoch,
                        durationMinutes = durationMinutes,
                        recurrence = recurrence.name,
                        goalId = selectedGoalId
                    )
                    onSave(resultTask, newSubtasks.toList())
                },
                enabled = title.trim().isNotEmpty(),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_task_button")
            ) {
                Text(if (initialTask == null) "Create Task" else "Save Changes")
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
