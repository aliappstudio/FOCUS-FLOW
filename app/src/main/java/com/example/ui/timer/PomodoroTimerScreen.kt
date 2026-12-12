package com.example.ui.timer

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.FocusSessionRecord
import com.example.data.model.FocusTask
import com.example.data.model.PomodoroMode
import com.example.data.model.UserProfile
import com.example.ui.components.FocusCard
import com.example.ui.components.TagPill
import com.example.ui.theme.FocusBlue
import com.example.ui.theme.FocusCoral
import com.example.ui.theme.FocusMint
import com.example.ui.theme.FocusPurple
import com.example.viewmodel.PomodoroTimerState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PomodoroTimerScreen(
    timerState: PomodoroTimerState,
    profile: UserProfile?,
    tasks: List<FocusTask>,
    sessions: List<FocusSessionRecord>,
    onBack: () -> Unit,
    onSelectMode: (PomodoroMode) -> Unit,
    onSelectTask: (FocusTask?) -> Unit,
    onStartOrPause: () -> Unit,
    onReset: () -> Unit,
    onUpdateSettings: (Int, Int, Int, Int, Boolean, Boolean) -> Unit
) {
    var showSettings by remember { mutableStateOf(false) }

    val progress = if (timerState.totalSeconds > 0) {
        timerState.remainingSeconds.toFloat() / timerState.totalSeconds.toFloat()
    } else 0f

    val pulseTransition = rememberInfiniteTransition(label = "timer_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (timerState.running) 1.04f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val mins = timerState.remainingSeconds / 60
    val secs = timerState.remainingSeconds % 60
    val timeText = "%02d:%02d".format(mins, secs)

    val totalFocusMinutes = remember(sessions) {
        sessions.filter { it.safeMode() == PomodoroMode.FOCUS }.sumOf { it.durationMinutes }
    }
    val completedFocusSessions = remember(sessions) {
        sessions.count { it.safeMode() == PomodoroMode.FOCUS }
    }
    val sessionsPerCycle = profile?.sessionsBeforeLongBreak ?: 4

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Focus Timer") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Timer settings")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Mode Switcher
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PomodoroMode.entries.forEach { mode ->
                        FilterChip(
                            selected = timerState.mode == mode,
                            onClick = { onSelectMode(mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Animated Visual Timer Ring
            item {
                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(250.dp)
                ) {
                    Canvas(modifier = Modifier.size((230 * pulseScale).dp)) {
                        val stroke = 16.dp.toPx()
                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                        val colors = when (timerState.mode) {
                            PomodoroMode.FOCUS -> listOf(FocusPurple, FocusBlue, FocusCoral)
                            PomodoroMode.SHORT_BREAK -> listOf(FocusMint, FocusBlue)
                            PomodoroMode.LONG_BREAK -> listOf(FocusBlue, FocusPurple, FocusMint)
                        }
                        if (progress > 0f) {
                            drawArc(
                                brush = Brush.sweepGradient(colors),
                                startAngle = -90f,
                                sweepAngle = progress * 360f,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = timerState.mode.label.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.displayLarge,
                            modifier = Modifier.testTag("timer_countdown_text")
                        )
                        Spacer(Modifier.height(10.dp))
                        // 4-session Long Break cycle indicator
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (i in 0 until sessionsPerCycle) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (i < timerState.completedFocusInCycle) FocusPurple
                                            else MaterialTheme.colorScheme.outline
                                        )
                                )
                            }
                        }
                    }
                }
            }

            // Play / Pause / Reset Controls
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = onReset,
                        modifier = Modifier.size(56.dp).testTag("timer_reset_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reset timer")
                    }
                    Button(
                        onClick = onStartOrPause,
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (timerState.running) FocusCoral else FocusPurple,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.height(58.dp).width(168.dp).testTag("timer_start_pause_button")
                    ) {
                        Icon(
                            if (timerState.running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (timerState.running) "Pause" else "Start Focus",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }

            // Task Focus Selector
            item {
                FocusCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Focusing On", style = MaterialTheme.typography.titleSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = timerState.linkedTaskId == null,
                                    onClick = { onSelectTask(null) },
                                    label = { Text("Free Focus") }
                                )
                            }
                            items(tasks.filter { !it.completed }) { t ->
                                FilterChip(
                                    selected = timerState.linkedTaskId == t.id,
                                    onClick = { onSelectTask(t) },
                                    label = { Text(t.title.take(24)) }
                                )
                            }
                        }
                    }
                }
            }

            // Stats Summary
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FocusCard(modifier = Modifier.weight(1f)) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Completed", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("$completedFocusSessions sessions", style = MaterialTheme.typography.titleLarge)
                        }
                    }
                    FocusCard(modifier = Modifier.weight(1f)) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Total Focus", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${totalFocusMinutes / 60}h ${totalFocusMinutes % 60}m", style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }

            // Session History
            item {
                Text(
                    text = "Recent Session History",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (sessions.isEmpty()) {
                item {
                    FocusCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Complete a focus or break session to record your history here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(sessions.sortedByDescending { it.completedAtEpochMillis }.take(15), key = { it.id }) { s ->
                    val timeLabel = Instant.ofEpochMilli(s.completedAtEpochMillis)
                        .atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("MMM d, h:mm a"))
                    FocusCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = s.linkedTaskTitle ?: s.safeMode().label,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(timeLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TagPill("${s.durationMinutes}m ${s.safeMode().label}")
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showSettings) {
        PomodoroSettingsSheet(
            profile = profile,
            onDismiss = { showSettings = false },
            onSave = { focusM, shortM, longM, cycle, sound, notif ->
                onUpdateSettings(focusM, shortM, longM, cycle, sound, notif)
                showSettings = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PomodoroSettingsSheet(
    profile: UserProfile?,
    onDismiss: () -> Unit,
    onSave: (Int, Int, Int, Int, Boolean, Boolean) -> Unit
) {
    var focusMin by remember { mutableIntStateOf(profile?.focusMinutes ?: 25) }
    var shortMin by remember { mutableIntStateOf(profile?.shortBreakMinutes ?: 5) }
    var longMin by remember { mutableIntStateOf(profile?.longBreakMinutes ?: 15) }
    var cycleCount by remember { mutableIntStateOf(profile?.sessionsBeforeLongBreak ?: 4) }
    var soundEnabled by remember { mutableStateOf(profile?.focusSoundEnabled ?: true) }
    var notifEnabled by remember { mutableStateOf(profile?.focusNotificationsEnabled ?: true) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Pomodoro Preferences", style = MaterialTheme.typography.headlineSmall)

            Text("Focus Duration (minutes)", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(15, 20, 25, 30, 45, 50, 60)) { m ->
                    FilterChip(selected = focusMin == m, onClick = { focusMin = m }, label = { Text("${m}m") })
                }
            }

            Text("Short Break (minutes)", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(3, 5, 10, 15).forEach { m ->
                    FilterChip(selected = shortMin == m, onClick = { shortMin = m }, label = { Text("${m}m") })
                }
            }

            Text("Long Break (minutes)", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 15, 20, 30).forEach { m ->
                    FilterChip(selected = longMin == m, onClick = { longMin = m }, label = { Text("${m}m") })
                }
            }

            Text("Focus Sessions Before Long Break", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2, 3, 4, 5).forEach { c ->
                    FilterChip(selected = cycleCount == c, onClick = { cycleCount = c }, label = { Text("$c") })
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Play chime on completion", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = soundEnabled, onCheckedChange = { soundEnabled = it })
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Show session notification", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = notifEnabled, onCheckedChange = { notifEnabled = it })
            }

            Button(
                onClick = { onSave(focusMin, shortMin, longMin, cycleCount, soundEnabled, notifEnabled) },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text("Save Timer Settings")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
