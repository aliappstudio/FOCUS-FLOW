package com.example.ui.dashboard

import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.FocusNote
import com.example.data.model.FocusReminder
import com.example.data.model.FocusSessionRecord
import com.example.data.model.FocusTask
import com.example.data.model.Goal
import com.example.data.model.GoalMilestone
import com.example.data.model.Habit
import com.example.data.model.HabitCompletion
import com.example.data.model.PlannerEvent
import com.example.data.model.PomodoroMode
import com.example.data.model.UserProfile
import com.example.domain.ProductivityAnalytics
import com.example.ui.components.CircularFocusProgress
import com.example.ui.components.FocusCard
import com.example.ui.components.PriorityPill
import com.example.ui.components.SectionHeader
import com.example.ui.components.TagPill
import com.example.ui.components.accentColor
import com.example.ui.components.containerColor
import com.example.ui.theme.FocusBlue
import com.example.ui.theme.FocusBlueSoft
import com.example.ui.theme.FocusCoral
import com.example.ui.theme.FocusCoralSoft
import com.example.ui.theme.FocusMintDark
import com.example.ui.theme.FocusMintSoft
import com.example.ui.theme.FocusPurple
import com.example.ui.theme.FocusPurpleSoft
import com.example.ui.theme.FocusYellowSoft
import com.example.ui.theme.FocusYellowText
import com.example.viewmodel.PomodoroTimerState
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun DashboardScreen(
    profile: UserProfile?,
    tasks: List<FocusTask>,
    events: List<PlannerEvent>,
    notes: List<FocusNote>,
    reminders: List<FocusReminder>,
    sessions: List<FocusSessionRecord>,
    habits: List<Habit>,
    habitCompletions: List<HabitCompletion>,
    goals: List<Goal>,
    milestones: List<GoalMilestone>,
    timerState: PomodoroTimerState,
    onQuickAddTask: () -> Unit,
    onToggleTask: (FocusTask) -> Unit,
    onToggleHabit: (Habit, Boolean) -> Unit,
    onToggleReminder: (FocusReminder) -> Unit,
    onOpenTasks: () -> Unit,
    onOpenPlanner: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenTimer: () -> Unit,
    onOpenHabits: () -> Unit,
    onOpenGoals: () -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenAiAssistant: () -> Unit,
    onOpenProfile: () -> Unit
) {
    val today = remember { LocalDate.now() }
    val todayKey = remember(today) { ProductivityAnalytics.dateKey(today) }
    val dateLabel = remember(today) { today.format(DateTimeFormatter.ofPattern("EEEE, MMM d")) }
    val greeting = remember { ProductivityAnalytics.greetingForHour() }

    val todayTasks = remember(tasks, todayKey) {
        tasks.filter { it.scheduledDateKey == todayKey || (!it.completed && it.scheduledDateKey == null) }
    }
    val completedTodayTasks = remember(todayTasks) { todayTasks.count { it.completed } }
    val pendingAllTasks = remember(tasks) { tasks.count { !it.completed } }
    val completedAllTasks = remember(tasks) { tasks.count { it.completed } }
    val dailyProgress = remember(completedTodayTasks, todayTasks.size) {
        if (todayTasks.isEmpty()) 0f else completedTodayTasks.toFloat() / todayTasks.size.toFloat()
    }

    val focusSessionsToday = remember(sessions, todayKey) {
        sessions.filter { it.safeMode() == PomodoroMode.FOCUS && it.dateKey == todayKey }
    }
    val focusMinutesToday = remember(focusSessionsToday) { focusSessionsToday.sumOf { it.durationMinutes } }
    val totalFocusMinutes = remember(sessions) {
        sessions.filter { it.safeMode() == PomodoroMode.FOCUS }.sumOf { it.durationMinutes }
    }

    val activeHabits = remember(habits) { habits.filter { !it.archived } }
    val todayDoneHabitIds = remember(habitCompletions, todayKey) {
        habitCompletions.filter { it.dateKey == todayKey }.map { it.habitId }.toSet()
    }
    val habitsDoneToday = remember(activeHabits, todayDoneHabitIds) {
        activeHabits.count { it.id in todayDoneHabitIds }
    }

    val motivationalText = remember(completedTodayTasks, todayTasks.size, focusMinutesToday, habitsDoneToday) {
        ProductivityAnalytics.motivationalMessage(
            completedToday = completedTodayTasks,
            totalToday = todayTasks.size,
            focusMinutesToday = focusMinutesToday,
            habitsDoneToday = habitsDoneToday
        )
    }

    val todayEvents = remember(events, todayKey) {
        events.filter { it.dateKey == todayKey }.sortedBy { it.startMinute }
    }
    val upcomingReminders = remember(reminders) {
        reminders.filter { !it.completed }.sortedBy { it.triggerAtEpochMillis }.take(4)
    }
    val activeGoals = remember(goals) { goals.filter { !it.completed }.take(3) }
    val quickNotes = remember(notes) {
        notes.filter { !it.archived }.sortedByDescending { it.pinned }.take(5)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 1. Greeting Header & Profile Avatar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "$greeting, ${profile?.displayName?.split(" ")?.firstOrNull() ?: "Friend"}",
                        style = MaterialTheme.typography.headlineLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(FocusPurpleSoft)
                        .clickable(onClick = onOpenProfile)
                        .testTag("dashboard_avatar_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (!profile?.photoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = profile?.photoUrl,
                            contentDescription = "User profile avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = (profile?.displayName?.firstOrNull() ?: 'F').uppercase(),
                            style = MaterialTheme.typography.titleLarge,
                            color = FocusPurple
                        )
                    }
                }
            }
        }

        // 2. Daily Progress Hero Card + Motivational Banner
        item {
            FocusCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_dashboard_hero),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .alpha(0.22f)
                    )
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            CircularFocusProgress(progress = dailyProgress, size = 82.dp) {
                                Text(
                                    text = "${(dailyProgress * 100).toInt()}%",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Daily Progress",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "$completedAllTasks completed • $pendingAllTasks pending",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TagPill(
                                        label = "${focusMinutesToday}m today",
                                        backgroundColor = FocusBlueSoft,
                                        contentColor = FocusBlue
                                    )
                                    TagPill(
                                        label = "$habitsDoneToday/${activeHabits.size} habits",
                                        backgroundColor = FocusMintSoft,
                                        contentColor = FocusMintDark
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = motivationalText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        }

        // 3. Quick Actions & FocusFlow AI Shortcut
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    QuickActionTile(
                        icon = Icons.Rounded.AddTask,
                        label = "Quick Task",
                        bg = FocusPurpleSoft,
                        fg = FocusPurple,
                        testTag = "quick_add_task_button",
                        onClick = onQuickAddTask
                    )
                }
                item {
                    val mins = timerState.remainingSeconds / 60
                    val secs = timerState.remainingSeconds % 60
                    val timerLabel = if (timerState.running) "%02d:%02d".format(mins, secs) else "Focus Timer"
                    QuickActionTile(
                        icon = Icons.Rounded.Timer,
                        label = timerLabel,
                        bg = FocusCoralSoft,
                        fg = FocusCoral,
                        testTag = "quick_timer_button",
                        onClick = onOpenTimer
                    )
                }
                item {
                    QuickActionTile(
                        icon = Icons.Rounded.Repeat,
                        label = "Habits",
                        bg = FocusMintSoft,
                        fg = FocusMintDark,
                        testTag = "quick_habits_button",
                        onClick = onOpenHabits
                    )
                }
                item {
                    QuickActionTile(
                        icon = Icons.Rounded.Description,
                        label = "Notes",
                        bg = FocusYellowSoft,
                        fg = FocusYellowText,
                        testTag = "quick_notes_button",
                        onClick = onOpenNotes
                    )
                }
                item {
                    QuickActionTile(
                        icon = Icons.Rounded.BarChart,
                        label = "Analytics",
                        bg = FocusBlueSoft,
                        fg = FocusBlue,
                        testTag = "quick_analytics_button",
                        onClick = onOpenAnalytics
                    )
                }
            }
        }

        // 4. FocusFlow AI Assistant Shortcut Card
        item {
            FocusCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_ai_card"),
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                onClick = onOpenAiAssistant
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_ai_orb),
                        contentDescription = "FocusFlow AI orb",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = FocusPurple,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("FocusFlow AI", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Plan your day, prioritize tasks, or break big goals into realistic steps.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(onClick = onOpenAiAssistant) {
                        Text("Ask")
                    }
                }
            }
        }

        // 5. Today's Schedule & Top Tasks
        item {
            SectionHeader(
                title = "Today's Plan",
                actionLabel = "Planner",
                onActionClick = onOpenPlanner
            )
            Spacer(Modifier.height(10.dp))
            if (todayEvents.isEmpty() && todayTasks.isEmpty()) {
                FocusCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Nothing scheduled for today yet", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Tap Quick Task or Planner to map out your day.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    todayEvents.take(3).forEach { event ->
                        FocusCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenPlanner) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(5.dp)
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(event.safeColorTag().accentColor())
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(event.title, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${ProductivityAnalytics.formatMinuteOfDay(event.startMinute)} • ${event.durationMinutes}m",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    Icons.Rounded.Event,
                                    contentDescription = null,
                                    tint = event.safeColorTag().accentColor()
                                )
                            }
                        }
                    }
                    todayTasks.take(4).forEach { task ->
                        FocusCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenTasks) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = task.completed,
                                    onCheckedChange = { onToggleTask(task) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${task.category} • ${task.durationMinutes}m",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                PriorityPill(task.safePriority())
                            }
                        }
                    }
                }
            }
        }

        // 6. Habits Overview
        item {
            SectionHeader(
                title = "Today's Habits",
                actionLabel = "All Habits",
                onActionClick = onOpenHabits
            )
            Spacer(Modifier.height(10.dp))
            if (activeHabits.isEmpty()) {
                FocusCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenHabits) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Repeat, contentDescription = null, tint = FocusMintDark)
                        Spacer(Modifier.width(12.dp))
                        Text("Create your first daily or weekly habit to track streaks.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(activeHabits, key = { it.id }) { habit ->
                        val done = habit.id in todayDoneHabitIds
                        val streak = ProductivityAnalytics.calculateHabitStreak(habit, habitCompletions, today)
                        FocusCard(
                            modifier = Modifier.width(175.dp),
                            containerColor = if (done) habit.safeColorTag().containerColor() else MaterialTheme.colorScheme.surface,
                            onClick = { onToggleHabit(habit, done) }
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = if (done) "Completed" else "Incomplete",
                                        tint = if (done) FocusMintDark else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Rounded.LocalFireDepartment,
                                            contentDescription = null,
                                            tint = FocusCoral,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            "$streak",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = habit.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 7. Focus Time Stats + Upcoming Reminders + Active Goals + Quick Notes
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FocusCard(
                    modifier = Modifier.weight(1f),
                    onClick = onOpenTimer
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = FocusCoral)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "${totalFocusMinutes / 60}h ${totalFocusMinutes % 60}m",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "${sessions.count { it.safeMode() == PomodoroMode.FOCUS }} Pomodoro sessions",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FocusCard(
                    modifier = Modifier.weight(1f),
                    onClick = onOpenAnalytics
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Icon(Icons.Rounded.BarChart, contentDescription = null, tint = FocusBlue)
                        Spacer(Modifier.height(8.dp))
                        val weeklyHabitRate = ProductivityAnalytics.habitWeeklyCompletionRate(habits, habitCompletions, today)
                        Text(
                            text = "${(weeklyHabitRate * 100).toInt()}%",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "7-day habit consistency",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (upcomingReminders.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Upcoming Reminders",
                    actionLabel = "Notes & Alerts",
                    onActionClick = onOpenNotes
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    upcomingReminders.forEach { rem ->
                        FocusCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Notifications, contentDescription = null, tint = FocusPurple)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rem.title, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        rem.note.ifBlank { rem.safeSourceType().label },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Checkbox(checked = rem.completed, onCheckedChange = { onToggleReminder(rem) })
                            }
                        }
                    }
                }
            }
        }

        if (activeGoals.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Active Goals",
                    actionLabel = "All Goals",
                    onActionClick = onOpenGoals
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    activeGoals.forEach { goal ->
                        val goalMilestones = milestones.filter { it.goalId == goal.id }
                        val progress = goal.progressFraction(goalMilestones)
                        FocusCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenGoals) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.Flag, contentDescription = null, tint = FocusPurple, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(goal.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = FocusPurple)
                                }
                                Spacer(Modifier.height(8.dp))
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
                }
            }
        }

        if (quickNotes.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Quick-Access Notes",
                    actionLabel = "Open Notes",
                    onActionClick = onOpenNotes
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(quickNotes, key = { it.id }) { note ->
                        FocusCard(
                            modifier = Modifier.width(185.dp),
                            containerColor = note.safeColorTag().containerColor().copy(alpha = 0.55f),
                            onClick = onOpenNotes
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = note.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = note.content.replace("\n", " "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    bg: Color,
    fg: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = fg)
        }
    }
}
