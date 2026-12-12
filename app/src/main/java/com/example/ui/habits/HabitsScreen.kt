package com.example.ui.habits

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.ColorTag
import com.example.data.model.Habit
import com.example.data.model.HabitCompletion
import com.example.data.model.HabitScheduleType
import com.example.domain.ProductivityAnalytics
import com.example.ui.components.FocusCard
import com.example.ui.components.FriendlyEmptyState
import com.example.ui.components.TagPill
import com.example.ui.components.accentColor
import com.example.ui.theme.FocusCoral
import com.example.ui.theme.FocusMintDark
import com.example.ui.theme.FocusPurple
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitsScreen(
    habits: List<Habit>,
    completions: List<HabitCompletion>,
    onBack: () -> Unit,
    onToggleHabitDate: (String, String, Boolean) -> Unit,
    onSaveHabit: (Habit) -> Unit,
    onDeleteHabit: (String) -> Unit
) {
    val today = remember { LocalDate.now() }
    val last7Days = remember(today) { (6 downTo 0).map { today.minusDays(it.toLong()) } }
    val activeHabits = remember(habits) { habits.filter { !it.archived } }
    val weeklyRate = remember(activeHabits, completions, today) {
        ProductivityAnalytics.habitWeeklyCompletionRate(activeHabits, completions, today)
    }

    var editingHabit by remember { mutableStateOf<Habit?>(null) }
    var showHabitSheet by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Habit Tracker") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingHabit = null
                    showHabitSheet = true
                },
                containerColor = FocusPurple,
                contentColor = Color.White,
                modifier = Modifier.testTag("add_habit_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Create Habit")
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
            // Weekly Progress Report & Bar Chart
            item {
                FocusCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Weekly Consistency", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    text = if (weeklyRate >= 0.75f) "You're building unstoppable momentum!"
                                    else if (weeklyRate > 0f) "Every check-in strengthens the habit loop."
                                    else "Tap today's circle on any habit to begin.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "${(weeklyRate * 100).toInt()}%",
                                style = MaterialTheme.typography.headlineMedium,
                                color = FocusMintDark
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        val dailyCounts = last7Days.map { d ->
                            val key = ProductivityAnalytics.dateKey(d)
                            completions.count { it.dateKey == key }
                        }
                        val maxCount = (dailyCounts.maxOrNull() ?: 1).coerceAtLeast(activeHabits.size.coerceAtLeast(1))
                        val barBg = MaterialTheme.colorScheme.surfaceVariant
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp)
                        ) {
                            val barWidth = size.width / (dailyCounts.size * 2f)
                            dailyCounts.forEachIndexed { idx, count ->
                                val x = (idx * 2f + 0.5f) * barWidth
                                drawRoundRect(
                                    color = barBg,
                                    topLeft = Offset(x, 0f),
                                    size = Size(barWidth, size.height),
                                    cornerRadius = CornerRadius(12f, 12f)
                                )
                                val fillRatio = (count.toFloat() / maxCount.toFloat()).coerceIn(0f, 1f)
                                val fillH = size.height * fillRatio
                                if (fillH > 0f) {
                                    drawRoundRect(
                                        color = FocusMintDark,
                                        topLeft = Offset(x, size.height - fillH),
                                        size = Size(barWidth, fillH),
                                        cornerRadius = CornerRadius(12f, 12f)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                            last7Days.forEach { d ->
                                Text(
                                    text = d.format(DateTimeFormatter.ofPattern("EEE")).take(2),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (activeHabits.isEmpty()) {
                item {
                    FriendlyEmptyState(
                        icon = Icons.Rounded.Repeat,
                        title = "No habits yet",
                        subtitle = "Create daily, weekly, or custom schedule habits and track your streaks."
                    )
                }
            } else {
                items(activeHabits, key = { it.id }) { habit ->
                    val streak = ProductivityAnalytics.calculateHabitStreak(habit, completions, today)
                    val doneLast7 = last7Days.count { d ->
                        val key = ProductivityAnalytics.dateKey(d)
                        completions.any { it.habitId == habit.id && it.dateKey == key }
                    }
                    val pct = ((doneLast7.toFloat() / habit.targetPerWeek.coerceAtLeast(1)) * 100).toInt().coerceAtMost(100)

                    FocusCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(habit.title, style = MaterialTheme.typography.titleMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        TagPill("${habit.safeScheduleType().label} • $pct%")
                                        if (!habit.reminderTimeText.isNullOrBlank()) {
                                            TagPill("⏰ ${habit.reminderTimeText}")
                                        }
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = FocusCoral, modifier = Modifier.size(18.dp))
                                    Text("$streak d", style = MaterialTheme.typography.labelLarge)
                                    IconButton(onClick = {
                                        editingHabit = habit
                                        showHabitSheet = true
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit habit")
                                    }
                                }
                            }

                            // 7-day Calendar History Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                last7Days.forEach { d ->
                                    val key = ProductivityAnalytics.dateKey(d)
                                    val isDone = completions.any { it.habitId == habit.id && it.dateKey == key }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = d.format(DateTimeFormatter.ofPattern("EEE")).take(1),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isDone) habit.safeColorTag().accentColor()
                                                    else MaterialTheme.colorScheme.surfaceVariant
                                                )
                                                .clickable { onToggleHabitDate(habit.id, key, isDone) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isDone) {
                                                Icon(
                                                    Icons.Rounded.Check,
                                                    contentDescription = "Completed",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            } else {
                                                Text(
                                                    text = d.dayOfMonth.toString(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showHabitSheet) {
        HabitEditorSheet(
            initialHabit = editingHabit,
            onDismiss = { showHabitSheet = false },
            onSave = { h ->
                onSaveHabit(h)
                showHabitSheet = false
            },
            onDelete = if (editingHabit != null) {
                {
                    onDeleteHabit(editingHabit!!.id)
                    showHabitSheet = false
                }
            } else null
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HabitEditorSheet(
    initialHabit: Habit?,
    onDismiss: () -> Unit,
    onSave: (Habit) -> Unit,
    onDelete: (() -> Unit)?
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf(initialHabit?.title ?: "") }
    var description by remember { mutableStateOf(initialHabit?.description ?: "") }
    var scheduleType by remember { mutableStateOf(initialHabit?.safeScheduleType() ?: HabitScheduleType.DAILY) }
    var targetPerWeek by remember { mutableIntStateOf(initialHabit?.targetPerWeek ?: 7) }
    var reminderTime by remember { mutableStateOf(initialHabit?.reminderTimeText ?: "08:00") }
    var colorTag by remember { mutableStateOf(initialHabit?.safeColorTag() ?: ColorTag.MINT) }
    val customDays = remember {
        mutableStateListOf<Int>().apply {
            addAll(initialHabit?.customDays ?: listOf(1, 2, 3, 4, 5, 6, 7))
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (initialHabit == null) "New Habit" else "Edit Habit", style = MaterialTheme.typography.headlineSmall)
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete habit", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Habit name *") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("habit_title_input")
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Cue or motivation") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Text("Schedule", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HabitScheduleType.entries.forEach { st ->
                    FilterChip(
                        selected = scheduleType == st,
                        onClick = {
                            scheduleType = st
                            targetPerWeek = when (st) {
                                HabitScheduleType.DAILY -> 7
                                HabitScheduleType.WEEKLY -> 3
                                HabitScheduleType.CUSTOM -> customDays.size.coerceAtLeast(1)
                            }
                        },
                        label = { Text(st.label) }
                    )
                }
            }

            if (scheduleType == HabitScheduleType.CUSTOM) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1 to "M", 2 to "T", 3 to "W", 4 to "T", 5 to "F", 6 to "S", 7 to "S").forEach { (dayNum, lbl) ->
                        val active = dayNum in customDays
                        FilterChip(
                            selected = active,
                            onClick = {
                                if (active && customDays.size > 1) customDays.remove(dayNum)
                                else if (!active) customDays.add(dayNum)
                                targetPerWeek = customDays.size.coerceAtLeast(1)
                            },
                            label = { Text(lbl) }
                        )
                    }
                }
            }

            Text("Reminder Time", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("", "07:30", "09:00", "12:30", "18:00", "21:00")) { t ->
                    FilterChip(
                        selected = reminderTime == t,
                        onClick = { reminderTime = t },
                        label = { Text(if (t.isBlank()) "Off" else t) }
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ColorTag.entries) { c ->
                    FilterChip(selected = colorTag == c, onClick = { colorTag = c }, label = { Text(c.label) })
                }
            }

            Button(
                onClick = {
                    onSave(
                        (initialHabit ?: Habit()).copy(
                            title = title.trim(),
                            description = description.trim(),
                            scheduleType = scheduleType.name,
                            customDays = customDays.toList(),
                            targetPerWeek = targetPerWeek,
                            reminderTimeText = reminderTime.takeIf { it.isNotBlank() },
                            colorTag = colorTag.name
                        )
                    )
                },
                enabled = title.trim().isNotEmpty(),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_habit_button")
            ) {
                Text("Save Habit")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
