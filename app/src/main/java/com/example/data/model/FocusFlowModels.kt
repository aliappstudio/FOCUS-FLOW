package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class WeekStartDay(val label: String) {
    MONDAY("Monday"),
    SUNDAY("Sunday")
}

enum class TaskPriority(val label: String, val weight: Int) {
    HIGH("High", 3),
    MEDIUM("Medium", 2),
    LOW("Low", 1)
}

enum class RecurrenceType(val label: String) {
    NONE("One-time"),
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

enum class ColorTag(val label: String) {
    PURPLE("Purple"),
    BLUE("Blue"),
    CORAL("Coral"),
    YELLOW("Yellow"),
    MINT("Mint")
}

enum class ReminderSourceType(val label: String) {
    CUSTOM("Custom"),
    TASK("Task"),
    EVENT("Event"),
    HABIT("Habit"),
    GOAL("Goal")
}

enum class PomodoroMode(val label: String) {
    FOCUS("Focus"),
    SHORT_BREAK("Short Break"),
    LONG_BREAK("Long Break")
}

enum class HabitScheduleType(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    CUSTOM("Custom Days")
}

enum class GoalHorizon(val label: String) {
    SHORT_TERM("Short-term"),
    LONG_TERM("Long-term")
}

inline fun <reified T : Enum<T>> safeEnum(raw: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == raw } ?: default

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "FocusFlow User",
    val email: String? = null,
    val photoUrl: String? = null,
    val tagline: String? = null,
    val themeMode: String = ThemeMode.SYSTEM.name,
    val notificationsEnabled: Boolean = true,
    val taskRemindersEnabled: Boolean = true,
    val eventRemindersEnabled: Boolean = true,
    val habitRemindersEnabled: Boolean = true,
    val goalRemindersEnabled: Boolean = true,
    val focusSoundEnabled: Boolean = true,
    val focusNotificationsEnabled: Boolean = true,
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val sessionsBeforeLongBreak: Int = 4,
    val weekStartDay: String = WeekStartDay.MONDAY.name,
    val timeZoneId: String = "UTC",
    val onboardingCompleted: Boolean = false,
    val demoDataSeeded: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun safeThemeMode(): ThemeMode = safeEnum(themeMode, ThemeMode.SYSTEM)
    fun safeWeekStartDay(): WeekStartDay = safeEnum(weekStartDay, WeekStartDay.MONDAY)
}

@Keep
@IgnoreExtraProperties
data class FocusTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val dueDateEpochMillis: Long? = null,
    val scheduledDateKey: String? = null,
    val scheduledStartMinute: Int? = null,
    val durationMinutes: Int = 30,
    val priority: String = TaskPriority.MEDIUM.name,
    val category: String = "Work",
    val labels: List<String> = emptyList(),
    val completed: Boolean = false,
    val completedAtEpochMillis: Long? = null,
    val recurrence: String = RecurrenceType.NONE.name,
    val goalId: String? = null,
    val linkedNoteId: String? = null,
    val demo: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun safePriority(): TaskPriority = safeEnum(priority, TaskPriority.MEDIUM)
    fun safeRecurrence(): RecurrenceType = safeEnum(recurrence, RecurrenceType.NONE)
}

@Keep
@IgnoreExtraProperties
data class Subtask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val taskId: String = "",
    val title: String = "",
    val completed: Boolean = false,
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PlannerEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val dateKey: String = "",
    val startMinute: Int = 540,
    val durationMinutes: Int = 60,
    val category: String = "Work",
    val colorTag: String = ColorTag.BLUE.name,
    val routine: Boolean = false,
    val reminderMinutesBefore: Int? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun safeColorTag(): ColorTag = safeEnum(colorTag, ColorTag.BLUE)
    val endMinute: Int get() = startMinute + durationMinutes
}

@Keep
@IgnoreExtraProperties
data class FocusNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val content: String = "",
    val category: String = "Ideas",
    val tags: List<String> = emptyList(),
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val linkedTaskId: String? = null,
    val colorTag: String = ColorTag.PURPLE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun safeColorTag(): ColorTag = safeEnum(colorTag, ColorTag.PURPLE)
}

@Keep
@IgnoreExtraProperties
data class FocusReminder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val note: String = "",
    val triggerAtEpochMillis: Long = 0L,
    val sourceType: String = ReminderSourceType.CUSTOM.name,
    val sourceId: String? = null,
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun safeSourceType(): ReminderSourceType = safeEnum(sourceType, ReminderSourceType.CUSTOM)
}

@Keep
@IgnoreExtraProperties
data class FocusSessionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val mode: String = PomodoroMode.FOCUS.name,
    val durationMinutes: Int = 25,
    val linkedTaskId: String? = null,
    val linkedTaskTitle: String? = null,
    val dateKey: String = "",
    val completedAtEpochMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun safeMode(): PomodoroMode = safeEnum(mode, PomodoroMode.FOCUS)
}

@Keep
@IgnoreExtraProperties
data class Habit(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val scheduleType: String = HabitScheduleType.DAILY.name,
    val customDays: List<Int> = listOf(1, 2, 3, 4, 5, 6, 7),
    val targetPerWeek: Int = 7,
    val reminderTimeText: String? = null,
    val colorTag: String = ColorTag.MINT.name,
    val archived: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun safeScheduleType(): HabitScheduleType = safeEnum(scheduleType, HabitScheduleType.DAILY)
    fun safeColorTag(): ColorTag = safeEnum(colorTag, ColorTag.MINT)
}

@Keep
@IgnoreExtraProperties
data class HabitCompletion(
    @DocumentId val id: String = "",
    val userId: String = "",
    val habitId: String = "",
    val dateKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Goal(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val horizon: String = GoalHorizon.SHORT_TERM.name,
    val category: String = "Personal",
    val targetDateEpochMillis: Long? = null,
    val targetMetricValue: Double = 100.0,
    val currentMetricValue: Double = 0.0,
    val metricUnit: String = "%",
    val completed: Boolean = false,
    val achievedAtEpochMillis: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun safeHorizon(): GoalHorizon = safeEnum(horizon, GoalHorizon.SHORT_TERM)
    fun progressFraction(milestones: List<GoalMilestone>): Float {
        if (completed) return 1f
        if (milestones.isNotEmpty()) {
            return (milestones.count { it.completed }.toFloat() / milestones.size.toFloat()).coerceIn(0f, 1f)
        }
        return if (targetMetricValue > 0.0) {
            (currentMetricValue / targetMetricValue).toFloat().coerceIn(0f, 1f)
        } else 0f
    }
}

@Keep
@IgnoreExtraProperties
data class GoalMilestone(
    @DocumentId val id: String = "",
    val userId: String = "",
    val goalId: String = "",
    val title: String = "",
    val completed: Boolean = false,
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
