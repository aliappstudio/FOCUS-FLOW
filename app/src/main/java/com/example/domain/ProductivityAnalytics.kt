package com.example.domain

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
import com.example.data.model.WeekStartDay
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

data class AnalyticsPoint(
    val label: String,
    val completedTasks: Int,
    val focusMinutes: Int,
    val habitChecks: Int
)

data class PlannerConflict(
    val firstTitle: String,
    val secondTitle: String,
    val overlapRangeLabel: String
)

enum class AnalyticsRange(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

object ProductivityAnalytics {

    fun todayDateKey(): String = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)

    fun dateKey(date: LocalDate): String = date.format(DateTimeFormatter.ISO_LOCAL_DATE)

    fun epochMillisToDateKey(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate()
            .format(DateTimeFormatter.ISO_LOCAL_DATE)

    fun greetingForHour(hour: Int = LocalTime.now().hour): String = when (hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Burning the midnight oil"
    }

    fun motivationalMessage(
        completedToday: Int,
        totalToday: Int,
        focusMinutesToday: Int,
        habitsDoneToday: Int
    ): String {
        if (totalToday == 0 && focusMinutesToday == 0 && habitsDoneToday == 0) {
            return "A fresh canvas awaits — add one small priority to start your momentum."
        }
        val ratio = if (totalToday > 0) completedToday.toFloat() / totalToday.toFloat() else 0f
        return when {
            totalToday > 0 && completedToday == totalToday ->
                "All today's tasks complete! Take a mindful pause and celebrate your focus."
            ratio >= 0.7f ->
                "Strong momentum today — just a few final steps to wrap up your plan."
            focusMinutesToday >= 50 ->
                "Deep focus streak active! You've logged $focusMinutesToday focus minutes today."
            completedToday > 0 || habitsDoneToday > 0 ->
                "Great start! Steady small wins compound into remarkable progress."
            else ->
                "Pick your highest-impact task first and start a 25-minute focus sprint."
        }
    }

    fun formatMinuteOfDay(minute: Int): String {
        val clamped = minute.coerceIn(0, 1439)
        val h24 = clamped / 60
        val m = clamped % 60
        val amPm = if (h24 < 12) "AM" else "PM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return "%d:%02d %s".format(h12, m, amPm)
    }

    fun isTaskOverdue(task: FocusTask, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (task.completed) return false
        val due = task.dueDateEpochMillis ?: return false
        return due < nowMillis
    }

    fun calculateHabitStreak(
        habit: Habit,
        completions: List<HabitCompletion>,
        today: LocalDate = LocalDate.now()
    ): Int {
        val doneDates = completions
            .filter { it.habitId == habit.id }
            .mapNotNull { runCatching { LocalDate.parse(it.dateKey) }.getOrNull() }
            .toSet()
        if (doneDates.isEmpty()) return 0

        var streak = 0
        var cursor = if (doneDates.contains(today)) today else today.minusDays(1)
        while (doneDates.contains(cursor)) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    fun habitWeeklyCompletionRate(
        habits: List<Habit>,
        completions: List<HabitCompletion>,
        today: LocalDate = LocalDate.now()
    ): Float {
        val activeHabits = habits.filter { !it.archived }
        if (activeHabits.isEmpty()) return 0f
        val start = today.minusDays(6)
        val validKeys = (0..6).map { dateKey(start.plusDays(it.toLong())) }.toSet()
        val expected = activeHabits.sumOf { it.targetPerWeek }.coerceAtLeast(1)
        val actual = completions.count { comp ->
            comp.dateKey in validKeys && activeHabits.any { it.id == comp.habitId }
        }
        return (actual.toFloat() / expected.toFloat()).coerceIn(0f, 1f)
    }

    fun detectScheduleConflicts(
        dateKey: String,
        events: List<PlannerEvent>,
        tasks: List<FocusTask>
    ): List<PlannerConflict> {
        data class Block(val title: String, val start: Int, val end: Int)

        val blocks = buildList {
            events.filter { it.dateKey == dateKey }.forEach {
                add(Block(it.title, it.startMinute, it.endMinute))
            }
            tasks.filter { !it.completed && it.scheduledDateKey == dateKey && it.scheduledStartMinute != null }
                .forEach {
                    val start = it.scheduledStartMinute!!
                    add(Block(it.title, start, start + it.durationMinutes))
                }
        }.sortedBy { it.start }

        val conflicts = mutableListOf<PlannerConflict>()
        for (i in 0 until blocks.size) {
            for (j in i + 1 until blocks.size) {
                val a = blocks[i]
                val b = blocks[j]
                if (b.start < a.end) {
                    val overlapStart = maxOf(a.start, b.start)
                    val overlapEnd = minOf(a.end, b.end)
                    conflicts.add(
                        PlannerConflict(
                            firstTitle = a.title,
                            secondTitle = b.title,
                            overlapRangeLabel = "${formatMinuteOfDay(overlapStart)} - ${formatMinuteOfDay(overlapEnd)}"
                        )
                    )
                }
            }
        }
        return conflicts
    }

    fun buildTrendPoints(
        range: AnalyticsRange,
        tasks: List<FocusTask>,
        sessions: List<FocusSessionRecord>,
        habitCompletions: List<HabitCompletion>,
        today: LocalDate = LocalDate.now()
    ): List<AnalyticsPoint> {
        val dayFmt = DateTimeFormatter.ofPattern("EEE")
        val shortDateFmt = DateTimeFormatter.ofPattern("MMM d")
        val focusSessions = sessions.filter { it.safeMode() == PomodoroMode.FOCUS }

        return when (range) {
            AnalyticsRange.DAILY -> {
                // Last 7 days day-by-day
                (6 downTo 0).map { offset ->
                    val d = today.minusDays(offset.toLong())
                    val key = dateKey(d)
                    val doneTasks = tasks.count { task ->
                        task.completed && (task.completedAtEpochMillis?.let { epochMillisToDateKey(it) } == key || task.scheduledDateKey == key)
                    }
                    val focusMin = focusSessions.filter { it.dateKey == key }.sumOf { it.durationMinutes }
                    val checks = habitCompletions.count { it.dateKey == key }
                    AnalyticsPoint(d.format(dayFmt), doneTasks, focusMin, checks)
                }
            }
            AnalyticsRange.WEEKLY -> {
                // Last 4 weeks
                (3 downTo 0).map { weekOffset ->
                    val weekEnd = today.minusWeeks(weekOffset.toLong())
                    val weekStart = weekEnd.minusDays(6)
                    val keys = (0..6).map { dateKey(weekStart.plusDays(it.toLong())) }.toSet()
                    val doneTasks = tasks.count { task ->
                        task.completed && (task.completedAtEpochMillis?.let { epochMillisToDateKey(it) in keys } == true || task.scheduledDateKey in keys)
                    }
                    val focusMin = focusSessions.filter { it.dateKey in keys }.sumOf { it.durationMinutes }
                    val checks = habitCompletions.count { it.dateKey in keys }
                    AnalyticsPoint("Wk ${weekStart.format(shortDateFmt)}", doneTasks, focusMin, checks)
                }
            }
            AnalyticsRange.MONTHLY -> {
                // Last 6 months
                (5 downTo 0).map { monthOffset ->
                    val monthDate = today.minusMonths(monthOffset.toLong())
                    val prefix = monthDate.format(DateTimeFormatter.ofPattern("yyyy-MM"))
                    val doneTasks = tasks.count { task ->
                        task.completed && (task.completedAtEpochMillis?.let { epochMillisToDateKey(it).startsWith(prefix) } == true || task.scheduledDateKey?.startsWith(prefix) == true)
                    }
                    val focusMin = focusSessions.filter { it.dateKey.startsWith(prefix) }.sumOf { it.durationMinutes }
                    val checks = habitCompletions.count { it.dateKey.startsWith(prefix) }
                    AnalyticsPoint(monthDate.format(DateTimeFormatter.ofPattern("MMM")), doneTasks, focusMin, checks)
                }
            }
        }
    }

    fun weekDaysFor(anchor: LocalDate, weekStart: WeekStartDay): List<LocalDate> {
        val firstDayOfWeek = if (weekStart == WeekStartDay.MONDAY) DayOfWeek.MONDAY else DayOfWeek.SUNDAY
        val start = anchor.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
        return (0..6).map { start.plusDays(it.toLong()) }
    }

    fun exportUserDataJson(
        profile: UserProfile?,
        tasks: List<FocusTask>,
        events: List<PlannerEvent>,
        notes: List<FocusNote>,
        reminders: List<FocusReminder>,
        sessions: List<FocusSessionRecord>,
        habits: List<Habit>,
        goals: List<Goal>,
        milestones: List<GoalMilestone>
    ): String {
        return JSONObject().apply {
            put("exportedAt", Instant.now().toString())
            put("app", "FocusFlow")
            put("user", JSONObject().apply {
                put("displayName", profile?.displayName ?: "")
                put("email", profile?.email ?: "")
                put("timeZone", profile?.timeZoneId ?: "")
            })
            put("tasks", JSONArray(tasks.map { t ->
                JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("priority", t.priority)
                    put("category", t.category)
                    put("completed", t.completed)
                    put("scheduledDateKey", t.scheduledDateKey ?: "")
                }
            }))
            put("events", JSONArray(events.map { e ->
                JSONObject().apply {
                    put("id", e.id)
                    put("title", e.title)
                    put("dateKey", e.dateKey)
                    put("startMinute", e.startMinute)
                    put("durationMinutes", e.durationMinutes)
                }
            }))
            put("notes", JSONArray(notes.map { n ->
                JSONObject().apply {
                    put("id", n.id)
                    put("title", n.title)
                    put("category", n.category)
                    put("pinned", n.pinned)
                    put("archived", n.archived)
                }
            }))
            put("remindersCount", reminders.size)
            put("focusSessionsCount", sessions.size)
            put("habitsCount", habits.size)
            put("goalsCount", goals.size)
            put("milestonesCount", milestones.size)
        }.toString(2)
    }
}
