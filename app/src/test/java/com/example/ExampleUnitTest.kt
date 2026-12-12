package com.example

import com.example.data.model.FocusNote
import com.example.data.model.FocusReminder
import com.example.data.model.FocusSessionRecord
import com.example.data.model.FocusTask
import com.example.data.model.Goal
import com.example.data.model.GoalHorizon
import com.example.data.model.GoalMilestone
import com.example.data.model.Habit
import com.example.data.model.HabitCompletion
import com.example.data.model.PlannerEvent
import com.example.data.model.PomodoroMode
import com.example.data.model.TaskPriority
import com.example.data.model.UserProfile
import com.example.data.model.WeekStartDay
import com.example.domain.AnalyticsRange
import com.example.domain.ProductivityAnalytics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class ExampleUnitTest {

    @Test
    fun greeting_matchesTimeOfDay() {
        assertEquals("Good morning", ProductivityAnalytics.greetingForHour(8))
        assertEquals("Good afternoon", ProductivityAnalytics.greetingForHour(14))
        assertEquals("Good evening", ProductivityAnalytics.greetingForHour(19))
        assertEquals("Burning the midnight oil", ProductivityAnalytics.greetingForHour(23))
    }

    @Test
    fun motivationalMessage_adaptsToProgress() {
        assertTrue(
            ProductivityAnalytics.motivationalMessage(0, 0, 0, 0)
                .contains("fresh canvas", ignoreCase = true)
        )
        assertTrue(
            ProductivityAnalytics.motivationalMessage(3, 3, 25, 1)
                .contains("All today's tasks complete", ignoreCase = true)
        )
        assertTrue(
            ProductivityAnalytics.motivationalMessage(0, 2, 55, 0)
                .contains("55 focus minutes", ignoreCase = true)
        )
    }

    @Test
    fun habitStreak_countsConsecutiveDaysIncludingYesterdayFallback() {
        val today = LocalDate.of(2026, 6, 15)
        val habit = Habit(id = "h1", title = "Read 20m")
        val completions = listOf(
            HabitCompletion(id = "c1", habitId = "h1", dateKey = "2026-06-14"),
            HabitCompletion(id = "c2", habitId = "h1", dateKey = "2026-06-13"),
            HabitCompletion(id = "c3", habitId = "h1", dateKey = "2026-06-12"),
            // Gap on 2026-06-11
            HabitCompletion(id = "c4", habitId = "h1", dateKey = "2026-06-10")
        )
        assertEquals(3, ProductivityAnalytics.calculateHabitStreak(habit, completions, today))
    }

    @Test
    fun detectScheduleConflicts_findsOverlappingEventAndTask() {
        val dateKey = "2026-06-15"
        val events = listOf(
            PlannerEvent(id = "e1", title = "Team Standup", dateKey = dateKey, startMinute = 9 * 60, durationMinutes = 60),
            PlannerEvent(id = "e2", title = "Lunch", dateKey = dateKey, startMinute = 12 * 60, durationMinutes = 45)
        )
        val tasks = listOf(
            FocusTask(
                id = "t1",
                title = "Draft Spec",
                scheduledDateKey = dateKey,
                scheduledStartMinute = 9 * 60 + 30,
                durationMinutes = 45,
                completed = false
            )
        )
        val conflicts = ProductivityAnalytics.detectScheduleConflicts(dateKey, events, tasks)
        assertEquals(1, conflicts.size)
        assertEquals("Team Standup", conflicts.first().firstTitle)
        assertEquals("Draft Spec", conflicts.first().secondTitle)
        assertEquals("9:30 AM - 10:00 AM", conflicts.first().overlapRangeLabel)
    }

    @Test
    fun buildTrendPoints_returnsExpectedBucketsAndAggregates() {
        val today = LocalDate.of(2026, 6, 15)
        val todayKey = ProductivityAnalytics.dateKey(today)
        val tasks = listOf(
            FocusTask(id = "t1", title = "Done", scheduledDateKey = todayKey, completed = true),
            FocusTask(id = "t2", title = "Open", scheduledDateKey = todayKey, completed = false)
        )
        val sessions = listOf(
            FocusSessionRecord(id = "s1", mode = PomodoroMode.FOCUS.name, durationMinutes = 25, dateKey = todayKey),
            FocusSessionRecord(id = "s2", mode = PomodoroMode.SHORT_BREAK.name, durationMinutes = 5, dateKey = todayKey)
        )
        val completions = listOf(
            HabitCompletion(id = "hc1", habitId = "h1", dateKey = todayKey)
        )

        val daily = ProductivityAnalytics.buildTrendPoints(AnalyticsRange.DAILY, tasks, sessions, completions, today)
        assertEquals(7, daily.size)
        assertEquals(1, daily.last().completedTasks)
        assertEquals(25, daily.last().focusMinutes)
        assertEquals(1, daily.last().habitChecks)

        val weekly = ProductivityAnalytics.buildTrendPoints(AnalyticsRange.WEEKLY, tasks, sessions, completions, today)
        assertEquals(4, weekly.size)

        val monthly = ProductivityAnalytics.buildTrendPoints(AnalyticsRange.MONTHLY, tasks, sessions, completions, today)
        assertEquals(6, monthly.size)
    }

    @Test
    fun weekDaysFor_respectsWeekStartSetting() {
        val wednesday = LocalDate.of(2026, 6, 17)
        val monWeek = ProductivityAnalytics.weekDaysFor(wednesday, WeekStartDay.MONDAY)
        val sunWeek = ProductivityAnalytics.weekDaysFor(wednesday, WeekStartDay.SUNDAY)
        assertEquals(DayOfWeek.MONDAY, monWeek.first().dayOfWeek)
        assertEquals(DayOfWeek.SUNDAY, sunWeek.first().dayOfWeek)
        assertEquals(7, monWeek.size)
    }

    @Test
    fun goalProgressAndSafeEnums_handleEdgeCases() {
        val goalWithMilestones = Goal(id = "g1", title = "Ship App", targetMetricValue = 10.0, currentMetricValue = 2.0)
        val milestones = listOf(
            GoalMilestone(id = "m1", goalId = "g1", title = "Design", completed = true),
            GoalMilestone(id = "m2", goalId = "g1", title = "Build", completed = false)
        )
        assertEquals(0.5f, goalWithMilestones.progressFraction(milestones), 0.001f)

        val metricGoal = Goal(id = "g2", title = "Read Books", targetMetricValue = 10.0, currentMetricValue = 4.0)
        assertEquals(0.4f, metricGoal.progressFraction(emptyList()), 0.001f)

        val corruptTask = FocusTask(priority = "UNKNOWN_PRIORITY", recurrence = "INVALID")
        assertEquals(TaskPriority.MEDIUM, corruptTask.safePriority())
        assertEquals(GoalHorizon.SHORT_TERM, Goal(horizon = "BAD").safeHorizon())
    }
}
