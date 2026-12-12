package com.example.ui.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.data.model.FocusSessionRecord
import com.example.data.model.FocusTask
import com.example.data.model.Goal
import com.example.data.model.GoalMilestone
import com.example.data.model.Habit
import com.example.data.model.HabitCompletion
import com.example.data.model.PomodoroMode
import com.example.domain.AnalyticsRange
import com.example.domain.ProductivityAnalytics
import com.example.ui.components.FocusCard
import com.example.ui.components.FriendlyEmptyState
import com.example.ui.components.TagPill
import com.example.ui.theme.FocusBlue
import com.example.ui.theme.FocusCoral
import com.example.ui.theme.FocusMintDark
import com.example.ui.theme.FocusPurple
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    tasks: List<FocusTask>,
    sessions: List<FocusSessionRecord>,
    habits: List<Habit>,
    habitCompletions: List<HabitCompletion>,
    goals: List<Goal>,
    milestones: List<GoalMilestone>,
    onBack: () -> Unit
) {
    var range by remember { mutableStateOf(AnalyticsRange.DAILY) }
    var selectedPointIdx by remember { mutableIntStateOf(-1) }
    val today = remember { LocalDate.now() }
    val todayKey = remember(today) { ProductivityAnalytics.dateKey(today) }

    val completedTasks = remember(tasks) { tasks.count { it.completed } }
    val remainingTasks = remember(tasks) { tasks.count { !it.completed } }
    val todayTasks = remember(tasks, todayKey) { tasks.filter { it.scheduledDateKey == todayKey } }
    val dailyCompletionRate = remember(todayTasks) {
        if (todayTasks.isEmpty()) 0f else todayTasks.count { it.completed }.toFloat() / todayTasks.size.toFloat()
    }

    val focusSessions = remember(sessions) { sessions.filter { it.safeMode() == PomodoroMode.FOCUS } }
    val totalFocusMinutes = remember(focusSessions) { focusSessions.sumOf { it.durationMinutes } }
    val habitConsistency = remember(habits, habitCompletions, today) {
        ProductivityAnalytics.habitWeeklyCompletionRate(habits, habitCompletions, today)
    }
    val goalCompletionRate = remember(goals, milestones) {
        if (goals.isEmpty()) 0f
        else goals.map { g -> g.progressFraction(milestones.filter { it.goalId == g.id }) }.average().toFloat()
    }

    val trendPoints = remember(range, tasks, sessions, habitCompletions, today) {
        ProductivityAnalytics.buildTrendPoints(range, tasks, sessions, habitCompletions, today)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Analytics & Stats") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnalyticsRange.entries.forEach { r ->
                        FilterChip(
                            selected = range == r,
                            onClick = {
                                range = r
                                selectedPointIdx = -1
                            },
                            label = { Text(r.label) }
                        )
                    }
                }
            }

            // Real KPI Cards
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricBox(
                        title = "Tasks Done",
                        value = "$completedTasks",
                        subtitle = "$remainingTasks remaining",
                        color = FocusPurple,
                        modifier = Modifier.weight(1f)
                    )
                    MetricBox(
                        title = "Today Rate",
                        value = "${(dailyCompletionRate * 100).toInt()}%",
                        subtitle = "${todayTasks.count { it.completed }}/${todayTasks.size} today",
                        color = FocusMintDark,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricBox(
                        title = "Focus Hours",
                        value = "%.1fh".format(totalFocusMinutes / 60f),
                        subtitle = "${focusSessions.size} Pomodoros",
                        color = FocusCoral,
                        modifier = Modifier.weight(1f)
                    )
                    MetricBox(
                        title = "Habits & Goals",
                        value = "${(habitConsistency * 100).toInt()}%",
                        subtitle = "Goal avg ${(goalCompletionRate * 100).toInt()}%",
                        color = FocusBlue,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Interactive Bar Chart (Tasks & Focus Minutes)
            item {
                FocusCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${range.label} Productivity Trend", style = MaterialTheme.typography.titleMedium)
                            TagPill("Tap bar to inspect")
                        }
                        Spacer(Modifier.height(8.dp))
                        val activePoint = trendPoints.getOrNull(selectedPointIdx) ?: trendPoints.lastOrNull()
                        if (activePoint != null) {
                            Text(
                                text = "${activePoint.label}: ${activePoint.completedTasks} tasks • ${activePoint.focusMinutes}m focus • ${activePoint.habitChecks} habits",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        val maxTasks = (trendPoints.maxOfOrNull { it.completedTasks } ?: 1).coerceAtLeast(1)
                        val maxFocus = (trendPoints.maxOfOrNull { it.focusMinutes } ?: 1).coerceAtLeast(25)
                        val track = MaterialTheme.colorScheme.surfaceVariant
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .pointerInput(trendPoints) {
                                    detectTapGestures { offset ->
                                        if (trendPoints.isNotEmpty()) {
                                            val idx = ((offset.x / size.width) * trendPoints.size).toInt()
                                                .coerceIn(0, trendPoints.lastIndex)
                                            selectedPointIdx = idx
                                        }
                                    }
                                }
                        ) {
                            val groupWidth = size.width / trendPoints.size.coerceAtLeast(1)
                            val barW = (groupWidth * 0.28f).coerceAtLeast(10f)
                            trendPoints.forEachIndexed { idx, p ->
                                val center = idx * groupWidth + groupWidth / 2f
                                val taskH = (p.completedTasks.toFloat() / maxTasks) * (size.height - 16f)
                                val focusH = (p.focusMinutes.toFloat() / maxFocus) * (size.height - 16f)

                                drawRoundRect(
                                    color = track,
                                    topLeft = Offset(center - barW - 3f, 8f),
                                    size = Size(barW, size.height - 16f),
                                    cornerRadius = CornerRadius(8f, 8f)
                                )
                                if (taskH > 0f) {
                                    drawRoundRect(
                                        color = FocusPurple,
                                        topLeft = Offset(center - barW - 3f, size.height - 8f - taskH),
                                        size = Size(barW, taskH),
                                        cornerRadius = CornerRadius(8f, 8f)
                                    )
                                }

                                drawRoundRect(
                                    color = track,
                                    topLeft = Offset(center + 3f, 8f),
                                    size = Size(barW, size.height - 16f),
                                    cornerRadius = CornerRadius(8f, 8f)
                                )
                                if (focusH > 0f) {
                                    drawRoundRect(
                                        color = FocusBlue,
                                        topLeft = Offset(center + 3f, size.height - 8f - focusH),
                                        size = Size(barW, focusH),
                                        cornerRadius = CornerRadius(8f, 8f)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                            trendPoints.forEach { p ->
                                Text(p.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TagPill("Purple: Tasks", backgroundColor = FocusPurple.copy(alpha = 0.14f), contentColor = FocusPurple)
                            TagPill("Blue: Focus Min", backgroundColor = FocusBlue.copy(alpha = 0.14f), contentColor = FocusBlue)
                        }
                    }
                }
            }

            // Habit & Activity Line Chart
            item {
                FocusCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Habit & Activity Momentum", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        val maxScore = trendPoints.maxOfOrNull { it.completedTasks + it.habitChecks }?.coerceAtLeast(1) ?: 1
                        val gridColor = MaterialTheme.colorScheme.outlineVariant
                        Canvas(modifier = Modifier.fillMaxWidth().height(110.dp)) {
                            drawLine(gridColor, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), strokeWidth = 2f)
                            if (trendPoints.size > 1) {
                                val stepX = size.width / (trendPoints.size - 1)
                                val path = Path()
                                trendPoints.forEachIndexed { idx, pt ->
                                    val score = (pt.completedTasks + pt.habitChecks).toFloat()
                                    val x = idx * stepX
                                    val y = size.height - 12f - ((score / maxScore) * (size.height - 24f))
                                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                    drawCircle(FocusMintDark, radius = 8f, center = Offset(x, y))
                                }
                                drawPath(path, color = FocusMintDark, style = Stroke(width = 6f, cap = StrokeCap.Round))
                            }
                        }
                    }
                }
            }

            // Goal Progress Breakdown
            item {
                FocusCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Goal Completion Breakdown", style = MaterialTheme.typography.titleMedium)
                        if (goals.isEmpty()) {
                            Text("Create goals to track milestone completion here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            goals.forEach { goal ->
                                val ms = milestones.filter { it.goalId == goal.id }
                                val frac = goal.progressFraction(ms)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(goal.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                        Text("${(frac * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = FocusPurple)
                                    }
                                    LinearProgressIndicator(
                                        progress = { frac },
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (tasks.isEmpty() && sessions.isEmpty() && habits.isEmpty() && goals.isEmpty()) {
                item {
                    FriendlyEmptyState(
                        icon = Icons.Rounded.BarChart,
                        title = "Waiting for your first wins",
                        subtitle = "Complete tasks, run Pomodoro sessions, or check off habits to populate live statistics."
                    )
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun MetricBox(
    title: String,
    value: String,
    subtitle: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    FocusCard(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.headlineMedium, color = color)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
