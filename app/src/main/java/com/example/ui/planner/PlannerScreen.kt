package com.example.ui.planner

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.ColorTag
import com.example.data.model.FocusReminder
import com.example.data.model.FocusTask
import com.example.data.model.PlannerEvent
import com.example.data.model.WeekStartDay
import com.example.domain.ProductivityAnalytics
import com.example.ui.components.FocusCard
import com.example.ui.components.FriendlyEmptyState
import com.example.ui.components.PriorityPill
import com.example.ui.components.TagPill
import com.example.ui.components.accentColor
import com.example.ui.theme.FocusCoral
import com.example.ui.theme.FocusCoralSoft
import com.example.ui.theme.FocusMintDark
import com.example.ui.theme.FocusMintSoft
import com.example.ui.theme.FocusPurple
import com.example.ui.theme.FocusPurpleSoft
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private enum class CalendarViewMode(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

@Composable
fun PlannerScreen(
    events: List<PlannerEvent>,
    tasks: List<FocusTask>,
    reminders: List<FocusReminder>,
    weekStartDay: WeekStartDay,
    onSaveEvent: (PlannerEvent) -> Unit,
    onDeleteEvent: (String) -> Unit,
    onToggleTask: (FocusTask) -> Unit,
    onMoveTaskToDate: (String, String, Int?) -> Unit
) {
    var viewMode by remember { mutableStateOf(CalendarViewMode.DAILY) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var editingEvent by remember { mutableStateOf<PlannerEvent?>(null) }
    var showEventSheet by remember { mutableStateOf(false) }
    var showScheduleTaskSheet by remember { mutableStateOf(false) }

    val selectedKey = remember(selectedDate) { ProductivityAnalytics.dateKey(selectedDate) }
    val dayEvents = remember(events, selectedKey) {
        events.filter { it.dateKey == selectedKey }.sortedBy { it.startMinute }
    }
    val dayTasks = remember(tasks, selectedKey) {
        tasks.filter { it.scheduledDateKey == selectedKey }.sortedBy { it.scheduledStartMinute ?: 9999 }
    }
    val dayReminders = remember(reminders, selectedKey) {
        reminders.filter {
            !it.completed && ProductivityAnalytics.epochMillisToDateKey(it.triggerAtEpochMillis) == selectedKey
        }
    }
    val conflicts = remember(selectedKey, events, tasks) {
        ProductivityAnalytics.detectScheduleConflicts(selectedKey, events, tasks)
    }

    val weekDays = remember(selectedDate, weekStartDay) {
        ProductivityAnalytics.weekDaysFor(selectedDate, weekStartDay)
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingEvent = null
                    showEventSheet = true
                },
                containerColor = FocusPurple,
                contentColor = Color.White,
                modifier = Modifier.testTag("add_event_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add Event")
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
                    Text("Planner", style = MaterialTheme.typography.headlineLarge)
                    OutlinedButton(onClick = { showScheduleTaskSheet = true }) {
                        Text("Schedule Task")
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalendarViewMode.entries.forEach { mode ->
                        FilterChip(
                            selected = viewMode == mode,
                            onClick = { viewMode = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }
            }

            // Date Navigator + Calendar Grid
            item {
                FocusCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    selectedDate = when (viewMode) {
                                        CalendarViewMode.DAILY -> selectedDate.minusDays(1)
                                        CalendarViewMode.WEEKLY -> selectedDate.minusWeeks(1)
                                        CalendarViewMode.MONTHLY -> selectedDate.minusMonths(1)
                                    }
                                }
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous")
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = when (viewMode) {
                                        CalendarViewMode.MONTHLY -> selectedDate.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
                                        else -> selectedDate.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy"))
                                    },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                TextButton(onClick = { selectedDate = LocalDate.now() }) {
                                    Text("Jump to Today")
                                }
                            }
                            IconButton(
                                onClick = {
                                    selectedDate = when (viewMode) {
                                        CalendarViewMode.DAILY -> selectedDate.plusDays(1)
                                        CalendarViewMode.WEEKLY -> selectedDate.plusWeeks(1)
                                        CalendarViewMode.MONTHLY -> selectedDate.plusMonths(1)
                                    }
                                }
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next")
                            }
                        }

                        if (viewMode == CalendarViewMode.WEEKLY || viewMode == CalendarViewMode.DAILY) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                weekDays.forEach { date ->
                                    val key = ProductivityAnalytics.dateKey(date)
                                    val isSelected = date == selectedDate
                                    val hasItems = events.any { it.dateKey == key } || tasks.any { it.scheduledDateKey == key }
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (isSelected) FocusPurple else Color.Transparent)
                                            .clickable { selectedDate = date }
                                            .padding(vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = date.format(DateTimeFormatter.ofPattern("EEE")).take(2),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = date.dayOfMonth.toString(),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        hasItems && isSelected -> Color.White
                                                        hasItems -> FocusPurple
                                                        else -> Color.Transparent
                                                    }
                                                )
                                        )
                                    }
                                }
                            }
                        } else {
                            MonthlyCalendarGrid(
                                selectedDate = selectedDate,
                                events = events,
                                tasks = tasks,
                                onSelectDate = { selectedDate = it }
                            )
                        }
                    }
                }
            }

            // Conflict Detection Alert
            if (conflicts.isNotEmpty()) {
                item {
                    FocusCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = FocusCoralSoft,
                        borderColor = FocusCoral
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = "Schedule conflict", tint = Color(0xFFB91C1C))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${conflicts.size} Scheduling Conflict(s) Detected",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color(0xFFB91C1C)
                                )
                            }
                            conflicts.forEach { c ->
                                Text(
                                    text = "• \"${c.firstTitle}\" overlaps \"${c.secondTitle}\" (${c.overlapRangeLabel})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF7F1D1D)
                                )
                            }
                        }
                    }
                }
            }

            // Weekly summary cards when in Weekly mode
            if (viewMode == CalendarViewMode.WEEKLY) {
                items(weekDays) { day ->
                    val key = ProductivityAnalytics.dateKey(day)
                    val countEvents = events.count { it.dateKey == key }
                    val countTasks = tasks.count { it.scheduledDateKey == key }
                    FocusCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = if (day == selectedDate) FocusPurpleSoft.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface,
                        onClick = {
                            selectedDate = day
                            viewMode = CalendarViewMode.DAILY
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(day.format(DateTimeFormatter.ofPattern("EEEE, MMM d")), style = MaterialTheme.typography.titleSmall)
                                Text("$countEvents events • $countTasks tasks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("View", style = MaterialTheme.typography.labelLarge, color = FocusPurple)
                        }
                    }
                }
            } else {
                // Daily Activities & Reminders
                if (dayEvents.isEmpty() && dayTasks.isEmpty() && dayReminders.isEmpty()) {
                    item {
                        FriendlyEmptyState(
                            icon = Icons.Rounded.CalendarToday,
                            title = "Open day on ${selectedDate.format(DateTimeFormatter.ofPattern("MMM d"))}",
                            subtitle = "Add an event, daily routine, or schedule a task for this day."
                        )
                    }
                } else {
                    items(dayEvents, key = { "ev_${it.id}" }) { event ->
                        FocusCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                editingEvent = event
                                showEventSheet = true
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(6.dp)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(event.safeColorTag().accentColor())
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(event.title, style = MaterialTheme.typography.titleMedium)
                                        if (event.routine) {
                                            TagPill("Routine", FocusMintSoft, FocusMintDark)
                                        }
                                    }
                                    Text(
                                        "${ProductivityAnalytics.formatMinuteOfDay(event.startMinute)} – ${ProductivityAnalytics.formatMinuteOfDay(event.endMinute)} (${event.durationMinutes}m)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (event.description.isNotBlank()) {
                                        Text(event.description, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                    }
                                }
                                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = event.safeColorTag().accentColor())
                            }
                        }
                    }

                    items(dayTasks, key = { "tk_${it.id}" }) { task ->
                        var moveMenuExpanded by remember { mutableStateOf(false) }
                        FocusCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = task.completed, onCheckedChange = { onToggleTask(task) })
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(task.title, style = MaterialTheme.typography.titleSmall)
                                    val timeLabel = task.scheduledStartMinute?.let {
                                        "${ProductivityAnalytics.formatMinuteOfDay(it)} • ${task.durationMinutes}m"
                                    } ?: "${task.durationMinutes}m • Anytime"
                                    Text(timeLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                PriorityPill(task.safePriority())
                                Box {
                                    IconButton(onClick = { moveMenuExpanded = true }) {
                                        Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = "Move task date")
                                    }
                                    DropdownMenu(
                                        expanded = moveMenuExpanded,
                                        onDismissRequest = { moveMenuExpanded = false }
                                    ) {
                                        val tomorrow = selectedDate.plusDays(1)
                                        val nextWeek = selectedDate.plusWeeks(1)
                                        DropdownMenuItem(
                                            text = { Text("Move to Today") },
                                            onClick = {
                                                onMoveTaskToDate(task.id, ProductivityAnalytics.todayDateKey(), task.scheduledStartMinute)
                                                moveMenuExpanded = false
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Move to Next Day (${tomorrow.format(DateTimeFormatter.ofPattern("MMM d"))})") },
                                            onClick = {
                                                onMoveTaskToDate(task.id, ProductivityAnalytics.dateKey(tomorrow), task.scheduledStartMinute)
                                                moveMenuExpanded = false
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Move +7 Days (${nextWeek.format(DateTimeFormatter.ofPattern("MMM d"))})") },
                                            onClick = {
                                                onMoveTaskToDate(task.id, ProductivityAnalytics.dateKey(nextWeek), task.scheduledStartMinute)
                                                moveMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(dayReminders, key = { "rm_${it.id}" }) { rem ->
                        FocusCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Notifications, contentDescription = null, tint = FocusPurple)
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text("Reminder: ${rem.title}", style = MaterialTheme.typography.titleSmall)
                                    if (rem.note.isNotBlank()) {
                                        Text(rem.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

    if (showEventSheet) {
        EventEditorSheet(
            initialEvent = editingEvent,
            defaultDateKey = selectedKey,
            onDismiss = { showEventSheet = false },
            onSave = { ev ->
                onSaveEvent(ev)
                showEventSheet = false
            },
            onDelete = if (editingEvent != null) {
                {
                    onDeleteEvent(editingEvent!!.id)
                    showEventSheet = false
                }
            } else null
        )
    }

    if (showScheduleTaskSheet) {
        ScheduleTaskPickerSheet(
            tasks = tasks.filter { !it.completed },
            targetDateKey = selectedKey,
            onDismiss = { showScheduleTaskSheet = false },
            onAssign = { taskId, minute ->
                onMoveTaskToDate(taskId, selectedKey, minute)
                showScheduleTaskSheet = false
            }
        )
    }
}

@Composable
private fun MonthlyCalendarGrid(
    selectedDate: LocalDate,
    events: List<PlannerEvent>,
    tasks: List<FocusTask>,
    onSelectDate: (LocalDate) -> Unit
) {
    val ym = remember(selectedDate) { YearMonth.from(selectedDate) }
    val daysInMonth = ym.lengthOfMonth()
    val firstDayOffset = (ym.atDay(1).dayOfWeek.value - 1) // Monday = 0
    val cells = buildList<LocalDate?> {
        repeat(firstDayOffset) { add(null) }
        for (d in 1..daysInMonth) add(ym.atDay(d))
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        cells.chunked(7).forEach { week ->
            Row(modifier = Modifier.fillMaxWidth()) {
                for (i in 0 until 7) {
                    val date = week.getOrNull(i)
                    if (date == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        val key = ProductivityAnalytics.dateKey(date)
                        val selected = date == selectedDate
                        val hasActivity = events.any { it.dateKey == key } || tasks.any { it.scheduledDateKey == key }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .padding(2.dp)
                                .clip(CircleShape)
                                .background(if (selected) FocusPurple else Color.Transparent)
                                .clickable { onSelectDate(date) }
                        ) {
                            Text(
                                text = date.dayOfMonth.toString(),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                            if (hasActivity) {
                                Box(
                                    modifier = Modifier
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) Color.White else FocusPurple)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventEditorSheet(
    initialEvent: PlannerEvent?,
    defaultDateKey: String,
    onDismiss: () -> Unit,
    onSave: (PlannerEvent) -> Unit,
    onDelete: (() -> Unit)?
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf(initialEvent?.title ?: "") }
    var description by remember { mutableStateOf(initialEvent?.description ?: "") }
    var dateKey by remember { mutableStateOf(initialEvent?.dateKey ?: defaultDateKey) }
    var startHour by remember { mutableIntStateOf((initialEvent?.startMinute ?: 540) / 60) }
    var startMin by remember { mutableIntStateOf((initialEvent?.startMinute ?: 540) % 60) }
    var durationMinutes by remember { mutableIntStateOf(initialEvent?.durationMinutes ?: 60) }
    var category by remember { mutableStateOf(initialEvent?.category ?: "Work") }
    var colorTag by remember { mutableStateOf(initialEvent?.safeColorTag() ?: ColorTag.BLUE) }
    var routine by remember { mutableStateOf(initialEvent?.routine ?: false) }
    var reminderBefore by remember { mutableStateOf(initialEvent?.reminderMinutesBefore) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (initialEvent == null) "Schedule Event" else "Edit Event", style = MaterialTheme.typography.headlineSmall)
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete event", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Event title *") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("event_title_input")
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Notes / Agenda") },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Text("Start Time: ${ProductivityAnalytics.formatMinuteOfDay(startHour * 60 + startMin)}", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(8, 9, 10, 11, 13, 14, 15, 16, 17, 19)) { hr ->
                    FilterChip(
                        selected = startHour == hr && startMin == 0,
                        onClick = {
                            startHour = hr
                            startMin = 0
                        },
                        label = { Text(ProductivityAnalytics.formatMinuteOfDay(hr * 60)) }
                    )
                }
            }

            Text("Duration", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(15, 30, 45, 60, 90, 120)) { mins ->
                    FilterChip(
                        selected = durationMinutes == mins,
                        onClick = { durationMinutes = mins },
                        label = { Text("${mins}m") }
                    )
                }
            }

            Text("Color & Routine", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ColorTag.entries) { tag ->
                    FilterChip(
                        selected = colorTag == tag,
                        onClick = { colorTag = tag },
                        label = { Text(tag.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mark as Daily Routine", style = MaterialTheme.typography.titleSmall)
                Switch(checked = routine, onCheckedChange = { routine = it })
            }

            Text("Reminder", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(null to "None", 5 to "5m", 15 to "15m", 30 to "30m").forEach { (mins, lbl) ->
                    FilterChip(
                        selected = reminderBefore == mins,
                        onClick = { reminderBefore = mins },
                        label = { Text(lbl) }
                    )
                }
            }

            Button(
                onClick = {
                    onSave(
                        (initialEvent ?: PlannerEvent()).copy(
                            title = title.trim(),
                            description = description.trim(),
                            dateKey = dateKey,
                            startMinute = startHour * 60 + startMin,
                            durationMinutes = durationMinutes,
                            category = if (routine) "Routine" else category,
                            colorTag = colorTag.name,
                            routine = routine,
                            reminderMinutesBefore = reminderBefore
                        )
                    )
                },
                enabled = title.trim().isNotEmpty(),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_event_button")
            ) {
                Text(if (initialEvent == null) "Add to Planner" else "Save Event")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleTaskPickerSheet(
    tasks: List<FocusTask>,
    targetDateKey: String,
    onDismiss: () -> Unit,
    onAssign: (String, Int) -> Unit
) {
    var selectedHour by remember { mutableIntStateOf(10) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Schedule Task for $targetDateKey", style = MaterialTheme.typography.titleLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(8, 9, 10, 11, 13, 15, 17, 19)) { hr ->
                    FilterChip(
                        selected = selectedHour == hr,
                        onClick = { selectedHour = hr },
                        label = { Text(ProductivityAnalytics.formatMinuteOfDay(hr * 60)) }
                    )
                }
            }
            if (tasks.isEmpty()) {
                Text("All tasks are complete!", style = MaterialTheme.typography.bodyMedium)
            } else {
                tasks.take(10).forEach { task ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onAssign(task.id, selectedHour * 60) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(task.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Text("Schedule", style = MaterialTheme.typography.labelLarge, color = FocusPurple)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
