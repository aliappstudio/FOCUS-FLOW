package com.example.ui.goals

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.model.FocusTask
import com.example.data.model.Goal
import com.example.data.model.GoalHorizon
import com.example.data.model.GoalMilestone
import com.example.ui.components.FocusCard
import com.example.ui.components.FriendlyEmptyState
import com.example.ui.components.TagPill
import com.example.ui.theme.FocusMintDark
import com.example.ui.theme.FocusMintSoft
import com.example.ui.theme.FocusPurple
import com.example.ui.theme.FocusYellowSoft
import com.example.ui.theme.FocusYellowText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class GoalFilter(val label: String) {
    ALL("All"),
    SHORT_TERM("Short-term"),
    LONG_TERM("Long-term"),
    ACHIEVED("Achieved")
}

@Composable
fun GoalsScreen(
    goals: List<Goal>,
    milestones: List<GoalMilestone>,
    tasks: List<FocusTask>,
    onSaveGoal: (Goal, List<String>) -> Unit,
    onDeleteGoal: (String) -> Unit,
    onAddMilestone: (String, String, Long) -> Unit,
    onToggleMilestone: (GoalMilestone) -> Unit,
    onDeleteMilestone: (String) -> Unit,
    onOpenAnalytics: () -> Unit
) {
    var filter by remember { mutableStateOf(GoalFilter.ALL) }
    var editingGoal by remember { mutableStateOf<Goal?>(null) }
    var showGoalSheet by remember { mutableStateOf(false) }

    val filteredGoals = remember(goals, filter) {
        when (filter) {
            GoalFilter.ALL -> goals
            GoalFilter.SHORT_TERM -> goals.filter { it.safeHorizon() == GoalHorizon.SHORT_TERM && !it.completed }
            GoalFilter.LONG_TERM -> goals.filter { it.safeHorizon() == GoalHorizon.LONG_TERM && !it.completed }
            GoalFilter.ACHIEVED -> goals.filter { it.completed }
        }
    }

    val achievedCount = remember(goals) { goals.count { it.completed } }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingGoal = null
                    showGoalSheet = true
                },
                containerColor = FocusPurple,
                contentColor = Color.White,
                modifier = Modifier.testTag("add_goal_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Create Goal")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Goals", style = MaterialTheme.typography.headlineLarge)
                        Text(
                            "$achievedCount achieved • ${goals.size - achievedCount} active",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = onOpenAnalytics) {
                        Text("Analytics")
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(GoalFilter.entries) { f ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text(f.label) }
                        )
                    }
                }
            }

            if (filteredGoals.isEmpty()) {
                item {
                    FriendlyEmptyState(
                        icon = Icons.Rounded.Flag,
                        title = "No goals here yet",
                        subtitle = "Set short-term or long-term goals with milestones and measurable targets."
                    )
                }
            } else {
                items(filteredGoals, key = { it.id }) { goal ->
                    val goalMilestones = milestones.filter { it.goalId == goal.id }.sortedBy { it.sortOrder }
                    val linkedTasks = tasks.filter { it.goalId == goal.id }
                    GoalCard(
                        goal = goal,
                        milestones = goalMilestones,
                        linkedTaskCount = linkedTasks.size,
                        linkedCompletedCount = linkedTasks.count { it.completed },
                        onIncrementMetric = {
                            val nextVal = (goal.currentMetricValue + 1.0).coerceAtMost(goal.targetMetricValue.coerceAtLeast(1.0))
                            val nowDone = nextVal >= goal.targetMetricValue && goal.targetMetricValue > 0.0
                            onSaveGoal(
                                goal.copy(
                                    currentMetricValue = nextVal,
                                    completed = goal.completed || nowDone,
                                    achievedAtEpochMillis = if (nowDone && goal.achievedAtEpochMillis == null) System.currentTimeMillis() else goal.achievedAtEpochMillis
                                ),
                                emptyList()
                            )
                        },
                        onEdit = {
                            editingGoal = goal
                            showGoalSheet = true
                        },
                        onAddMilestone = { title ->
                            onAddMilestone(goal.id, title, goalMilestones.size.toLong())
                        },
                        onToggleMilestone = onToggleMilestone,
                        onDeleteMilestone = onDeleteMilestone
                    )
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showGoalSheet) {
        GoalEditorSheet(
            initialGoal = editingGoal,
            onDismiss = { showGoalSheet = false },
            onSave = { g, newMs ->
                onSaveGoal(g, newMs)
                showGoalSheet = false
            },
            onDelete = if (editingGoal != null) {
                {
                    onDeleteGoal(editingGoal!!.id)
                    showGoalSheet = false
                }
            } else null
        )
    }
}

@Composable
private fun GoalCard(
    goal: Goal,
    milestones: List<GoalMilestone>,
    linkedTaskCount: Int,
    linkedCompletedCount: Int,
    onIncrementMetric: () -> Unit,
    onEdit: () -> Unit,
    onAddMilestone: (String) -> Unit,
    onToggleMilestone: (GoalMilestone) -> Unit,
    onDeleteMilestone: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var newMsTitle by remember { mutableStateOf("") }
    val progress = goal.progressFraction(milestones)

    FocusCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (goal.completed) {
                            Icon(Icons.Rounded.EmojiEvents, contentDescription = "Achieved", tint = FocusYellowText, modifier = Modifier.size(20.dp))
                        }
                        Text(goal.title, style = MaterialTheme.typography.titleMedium)
                    }
                    if (goal.description.isNotBlank()) {
                        Text(goal.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    }
                }
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit goal")
                    }
                    IconButton(onClick = { expanded = !expanded }) {
                        Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = "Milestones")
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                TagPill(goal.safeHorizon().label)
                TagPill(goal.category)
                if (goal.completed) {
                    TagPill("Achieved", FocusMintSoft, FocusMintDark)
                } else if (goal.targetDateEpochMillis != null) {
                    val dateStr = Instant.ofEpochMilli(goal.targetDateEpochMillis)
                        .atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("MMM d"))
                    TagPill("Due $dateStr", FocusYellowSoft, FocusYellowText)
                }
                if (linkedTaskCount > 0) {
                    TagPill("$linkedCompletedCount/$linkedTaskCount tasks")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${goal.currentMetricValue.toInt()} / ${goal.targetMetricValue.toInt()} ${goal.metricUnit}".trim(),
                    style = MaterialTheme.typography.labelLarge
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!goal.completed && goal.targetMetricValue > 0.0) {
                        FilledTonalButton(onClick = onIncrementMetric) {
                            Text("+1 ${goal.metricUnit}".trim())
                        }
                    }
                    Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.titleSmall, color = FocusPurple)
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Milestones (${milestones.count { it.completed }}/${milestones.size})", style = MaterialTheme.typography.titleSmall)
                    milestones.forEach { ms ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = ms.completed, onCheckedChange = { onToggleMilestone(ms) })
                            Text(
                                text = ms.title,
                                style = MaterialTheme.typography.bodyMedium,
                                textDecoration = if (ms.completed) TextDecoration.LineThrough else TextDecoration.None,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { onDeleteMilestone(ms.id) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Delete milestone", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newMsTitle,
                            onValueChange = { newMsTitle = it },
                            placeholder = { Text("Add milestone...") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (newMsTitle.isNotBlank()) {
                                    onAddMilestone(newMsTitle.trim())
                                    newMsTitle = ""
                                }
                            }
                        ) { Text("Add") }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GoalEditorSheet(
    initialGoal: Goal?,
    onDismiss: () -> Unit,
    onSave: (Goal, List<String>) -> Unit,
    onDelete: (() -> Unit)?
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf(initialGoal?.title ?: "") }
    var description by remember { mutableStateOf(initialGoal?.description ?: "") }
    var horizon by remember { mutableStateOf(initialGoal?.safeHorizon() ?: GoalHorizon.SHORT_TERM) }
    var category by remember { mutableStateOf(initialGoal?.category ?: "Personal") }
    var targetText by remember { mutableStateOf((initialGoal?.targetMetricValue ?: 10.0).toInt().toString()) }
    var currentText by remember { mutableStateOf((initialGoal?.currentMetricValue ?: 0.0).toInt().toString()) }
    var unit by remember { mutableStateOf(initialGoal?.metricUnit ?: "steps") }
    var completed by remember { mutableStateOf(initialGoal?.completed ?: false) }
    var targetDaysOffset by remember { mutableStateOf(30L) }
    var msDraft by remember { mutableStateOf("") }
    val newMilestones = remember { mutableStateListOf<String>() }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (initialGoal == null) "New Goal" else "Edit Goal", style = MaterialTheme.typography.headlineSmall)
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete goal", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Goal title *") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("goal_title_input")
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Why this goal matters") },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GoalHorizon.entries.forEach { h ->
                    FilterChip(selected = horizon == h, onClick = { horizon = h }, label = { Text(h.label) })
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("Personal", "Career", "Health", "Learning", "Finance")) { cat ->
                    FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = currentText,
                    onValueChange = { currentText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Current") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Target") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = unit,
                    onValueChange = { unit = it },
                    label = { Text("Unit") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            Text("Target Date", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(14L to "2 weeks", 30L to "1 month", 90L to "3 months", 180L to "6 months", 365L to "1 year")) { (days, lbl) ->
                    FilterChip(selected = targetDaysOffset == days, onClick = { targetDaysOffset = days }, label = { Text(lbl) })
                }
            }

            if (initialGoal == null) {
                Text("Initial Milestones", style = MaterialTheme.typography.titleSmall)
                newMilestones.forEachIndexed { idx, m ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("• $m", modifier = Modifier.weight(1f))
                        IconButton(onClick = { newMilestones.removeAt(idx) }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove milestone")
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = msDraft,
                        onValueChange = { msDraft = it },
                        placeholder = { Text("Add milestone...") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = {
                        if (msDraft.isNotBlank()) {
                            newMilestones.add(msDraft.trim())
                            msDraft = ""
                        }
                    }) { Text("Add") }
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Mark Goal Achieved", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = completed, onCheckedChange = { completed = it })
                }
            }

            Button(
                onClick = {
                    val targetVal = (targetText.toDoubleOrNull() ?: 10.0).coerceAtLeast(1.0)
                    val currentVal = (currentText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 1000000.0)
                    val targetEpoch = initialGoal?.targetDateEpochMillis ?: LocalDate.now()
                        .plusDays(targetDaysOffset)
                        .atTime(18, 0)
                        .atZone(ZoneId.systemDefault())
                        .toInstant()
                        .toEpochMilli()
                    onSave(
                        (initialGoal ?: Goal()).copy(
                            title = title.trim(),
                            description = description.trim(),
                            horizon = horizon.name,
                            category = category,
                            targetDateEpochMillis = targetEpoch,
                            targetMetricValue = targetVal,
                            currentMetricValue = currentVal,
                            metricUnit = unit.trim(),
                            completed = completed,
                            achievedAtEpochMillis = if (completed && initialGoal?.achievedAtEpochMillis == null) System.currentTimeMillis() else initialGoal?.achievedAtEpochMillis
                        ),
                        newMilestones.toList()
                    )
                },
                enabled = title.trim().isNotEmpty(),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_goal_button")
            ) {
                Text("Save Goal")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
