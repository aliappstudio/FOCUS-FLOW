package com.example.viewmodel

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ads.SupportAdState
import com.example.ads.SupportRewardedAdManager
import com.example.data.ai.AiChatMessage
import com.example.data.ai.FocusAiRepository
import com.example.data.ai.ProposedActionType
import com.example.data.ai.ProposedAiAction
import com.example.data.local.LocalPreferences
import com.example.data.local.PersistedTimerSnapshot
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
import com.example.data.model.Subtask
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.FocusFlowRepository
import com.example.domain.ProductivityAnalytics
import com.example.notifications.FocusNotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class PomodoroTimerState(
    val mode: PomodoroMode = PomodoroMode.FOCUS,
    val running: Boolean = false,
    val remainingSeconds: Int = 25 * 60,
    val totalSeconds: Int = 25 * 60,
    val completedFocusInCycle: Int = 0,
    val linkedTaskId: String? = null,
    val linkedTaskTitle: String? = null
)

class FocusFlowViewModel(
    private val repository: FocusFlowRepository,
    private val aiRepository: FocusAiRepository,
    private val localPreferences: LocalPreferences,
    private val appContext: Context,
    private val currentUserId: String,
    private val supportAdManager: SupportRewardedAdManager = SupportRewardedAdManager(appContext.applicationContext)
) : ViewModel() {

    private companion object {
        const val TAG = "FocusFlowVM"
        const val STOP_TIMEOUT_MS = 5000L
    }

    private fun <T> Flow<T>.toUiStateFlow(label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).toUiStateFlow("profile")

    val tasksState: StateFlow<UiState<List<FocusTask>>> =
        repository.observeTasks(currentUserId).toUiStateFlow("tasks")

    val subtasksState: StateFlow<UiState<List<Subtask>>> =
        repository.observeSubtasks(currentUserId).toUiStateFlow("subtasks")

    val eventsState: StateFlow<UiState<List<PlannerEvent>>> =
        repository.observeEvents(currentUserId).toUiStateFlow("events")

    val notesState: StateFlow<UiState<List<FocusNote>>> =
        repository.observeNotes(currentUserId).toUiStateFlow("notes")

    val remindersState: StateFlow<UiState<List<FocusReminder>>> =
        repository.observeReminders(currentUserId).toUiStateFlow("reminders")

    val focusSessionsState: StateFlow<UiState<List<FocusSessionRecord>>> =
        repository.observeFocusSessions(currentUserId).toUiStateFlow("focus sessions")

    val habitsState: StateFlow<UiState<List<Habit>>> =
        repository.observeHabits(currentUserId).toUiStateFlow("habits")

    val habitCompletionsState: StateFlow<UiState<List<HabitCompletion>>> =
        repository.observeHabitCompletions(currentUserId).toUiStateFlow("habit completions")

    val goalsState: StateFlow<UiState<List<Goal>>> =
        repository.observeGoals(currentUserId).toUiStateFlow("goals")

    val milestonesState: StateFlow<UiState<List<GoalMilestone>>> =
        repository.observeMilestones(currentUserId).toUiStateFlow("milestones")

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    fun clearFeedbackMessage() {
        _feedbackMessage.value = null
    }

    fun showFeedback(message: String) {
        _feedbackMessage.value = message
    }

    // --- OPTIONAL SUPPORT REWARDED AD ---
    val supportAdState: StateFlow<SupportAdState> = supportAdManager.state

    fun prepareSupportAd() {
        supportAdManager.prepareRewardedAd()
    }

    fun watchSupportAd(activity: Activity?) {
        supportAdManager.watchRewardedAd(activity)
    }

    fun dismissSupportAdFeedback() {
        supportAdManager.dismissFeedback()
    }

    // --- POMODORO TIMER ---
    private val _timerState = MutableStateFlow(PomodoroTimerState())
    val timerState: StateFlow<PomodoroTimerState> = _timerState.asStateFlow()
    private var tickerJob: Job? = null
    private var timerTargetEndMs: Long = 0L

    // --- FOCUSFLOW AI STATE ---
    private val _aiMessages = MutableStateFlow(
        listOf(
            AiChatMessage(
                id = "welcome_ai",
                isUser = false,
                text = "Hi! I'm FocusFlow AI. I can help you plan your day, prioritize tasks, break big goals into steps, or review your real productivity trends."
            )
        )
    )
    val aiMessages: StateFlow<List<AiChatMessage>> = _aiMessages.asStateFlow()

    private val _aiLoading = MutableStateFlow(false)
    val aiLoading: StateFlow<Boolean> = _aiLoading.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val chatHistory = mutableListOf<Content>()

    init {
        ensureProfileInitialized()
        restorePersistedTimer()
    }

    private fun ensureProfileInitialized() {
        viewModelScope.launch {
            val user = Firebase.auth.currentUser ?: return@launch
            repository.ensureUserProfile(
                displayName = user.displayName ?: "FocusFlow User",
                email = user.email,
                photoUrl = user.photoUrl?.toString()
            ).onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Unable to initialize profile."
            }
        }
    }

    private fun currentProfile(): UserProfile? =
        (profileState.value as? UiState.Success)?.data

    private fun durationSecondsFor(mode: PomodoroMode, profile: UserProfile? = currentProfile()): Int {
        val mins = when (mode) {
            PomodoroMode.FOCUS -> profile?.focusMinutes ?: 25
            PomodoroMode.SHORT_BREAK -> profile?.shortBreakMinutes ?: 5
            PomodoroMode.LONG_BREAK -> profile?.longBreakMinutes ?: 15
        }
        return mins.coerceAtLeast(1) * 60
    }

    private fun restorePersistedTimer() {
        viewModelScope.launch {
            val saved = localPreferences.timerSnapshot.first()
            val total = durationSecondsFor(saved.mode)
            if (saved.running && saved.targetEndEpochMillis > 0L) {
                val diffSec = ((saved.targetEndEpochMillis - System.currentTimeMillis()) / 1000L).toInt()
                if (diffSec > 0) {
                    timerTargetEndMs = saved.targetEndEpochMillis
                    _timerState.value = PomodoroTimerState(
                        mode = saved.mode,
                        running = true,
                        remainingSeconds = diffSec,
                        totalSeconds = maxOf(total, diffSec),
                        completedFocusInCycle = saved.completedFocusInCycle,
                        linkedTaskId = saved.linkedTaskId,
                        linkedTaskTitle = saved.linkedTaskTitle
                    )
                    startTickerLoop()
                } else {
                    // Finished while closed — record completion cleanly
                    _timerState.value = PomodoroTimerState(
                        mode = saved.mode,
                        running = false,
                        remainingSeconds = 0,
                        totalSeconds = total,
                        completedFocusInCycle = saved.completedFocusInCycle,
                        linkedTaskId = saved.linkedTaskId,
                        linkedTaskTitle = saved.linkedTaskTitle
                    )
                    onTimerFinished()
                }
            } else {
                _timerState.value = PomodoroTimerState(
                    mode = saved.mode,
                    running = false,
                    remainingSeconds = saved.remainingSeconds.coerceIn(1, total.coerceAtLeast(saved.remainingSeconds)),
                    totalSeconds = total,
                    completedFocusInCycle = saved.completedFocusInCycle,
                    linkedTaskId = saved.linkedTaskId,
                    linkedTaskTitle = saved.linkedTaskTitle
                )
            }
        }
    }

    private fun persistTimerSnapshot() {
        val state = _timerState.value
        viewModelScope.launch {
            localPreferences.saveTimerSnapshot(
                PersistedTimerSnapshot(
                    mode = state.mode,
                    running = state.running,
                    remainingSeconds = state.remainingSeconds,
                    targetEndEpochMillis = timerTargetEndMs,
                    completedFocusInCycle = state.completedFocusInCycle,
                    linkedTaskId = state.linkedTaskId,
                    linkedTaskTitle = state.linkedTaskTitle
                )
            )
        }
    }

    fun selectPomodoroMode(mode: PomodoroMode) {
        tickerJob?.cancel()
        timerTargetEndMs = 0L
        val total = durationSecondsFor(mode)
        _timerState.value = _timerState.value.copy(
            mode = mode,
            running = false,
            remainingSeconds = total,
            totalSeconds = total
        )
        persistTimerSnapshot()
    }

    fun selectPomodoroTask(task: FocusTask?) {
        _timerState.value = _timerState.value.copy(
            linkedTaskId = task?.id,
            linkedTaskTitle = task?.title
        )
        persistTimerSnapshot()
    }

    fun startOrPauseTimer() {
        val current = _timerState.value
        if (current.running) {
            tickerJob?.cancel()
            timerTargetEndMs = 0L
            _timerState.value = current.copy(running = false)
            persistTimerSnapshot()
        } else {
            val seconds = if (current.remainingSeconds <= 0) current.totalSeconds else current.remainingSeconds
            timerTargetEndMs = System.currentTimeMillis() + (seconds * 1000L)
            _timerState.value = current.copy(running = true, remainingSeconds = seconds)
            persistTimerSnapshot()
            startTickerLoop()
        }
    }

    fun resetTimer() {
        tickerJob?.cancel()
        timerTargetEndMs = 0L
        val total = durationSecondsFor(_timerState.value.mode)
        _timerState.value = _timerState.value.copy(
            running = false,
            remainingSeconds = total,
            totalSeconds = total
        )
        persistTimerSnapshot()
    }

    private fun startTickerLoop() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (true) {
                val remaining = ((timerTargetEndMs - System.currentTimeMillis() + 999L) / 1000L).toInt()
                if (remaining <= 0) {
                    _timerState.value = _timerState.value.copy(running = false, remainingSeconds = 0)
                    onTimerFinished()
                    break
                } else {
                    _timerState.value = _timerState.value.copy(remainingSeconds = remaining)
                }
                delay(500L)
            }
        }
    }

    private fun onTimerFinished() {
        val finished = _timerState.value
        val profile = currentProfile()
        val durationMin = (finished.totalSeconds / 60).coerceAtLeast(1)
        val todayKey = ProductivityAnalytics.todayDateKey()

        viewModelScope.launch {
            repository.recordFocusSession(
                mode = finished.mode,
                durationMinutes = durationMin,
                linkedTaskId = finished.linkedTaskId,
                linkedTaskTitle = finished.linkedTaskTitle,
                dateKey = todayKey
            )
        }

        if (profile?.focusSoundEnabled != false) {
            FocusNotificationHelper.playCompletionChime(appContext)
        }
        if (profile?.focusNotificationsEnabled != false && profile?.notificationsEnabled != false) {
            val title = when (finished.mode) {
                PomodoroMode.FOCUS -> "Focus session complete!"
                PomodoroMode.SHORT_BREAK -> "Short break over!"
                PomodoroMode.LONG_BREAK -> "Long break complete!"
            }
            val body = when (finished.mode) {
                PomodoroMode.FOCUS -> "Great job! Time for a well-earned break."
                else -> "Ready for your next deep focus block?"
            }
            FocusNotificationHelper.showImmediateNotification(
                appContext,
                FocusNotificationHelper.CHANNEL_FOCUS,
                finished.mode.ordinal + 2000,
                title,
                body
            )
        }

        val sessionsBeforeLong = profile?.sessionsBeforeLongBreak ?: 4
        val nextCycleCount: Int
        val nextMode: PomodoroMode
        if (finished.mode == PomodoroMode.FOCUS) {
            val updatedCount = finished.completedFocusInCycle + 1
            if (updatedCount >= sessionsBeforeLong) {
                nextMode = PomodoroMode.LONG_BREAK
                nextCycleCount = 0
            } else {
                nextMode = PomodoroMode.SHORT_BREAK
                nextCycleCount = updatedCount
            }
        } else {
            nextMode = PomodoroMode.FOCUS
            nextCycleCount = finished.completedFocusInCycle
        }

        timerTargetEndMs = 0L
        val nextTotal = durationSecondsFor(nextMode, profile)
        _timerState.value = finished.copy(
            mode = nextMode,
            running = false,
            remainingSeconds = nextTotal,
            totalSeconds = nextTotal,
            completedFocusInCycle = nextCycleCount
        )
        persistTimerSnapshot()
        _feedbackMessage.value = "${finished.mode.label} complete! Switched to ${nextMode.label}."
    }

    // --- MUTATION ACTIONS ---
    fun completeOnboarding(
        displayName: String,
        tagline: String,
        focusMinutes: Int,
        weekStartDay: String,
        includeDemoData: Boolean
    ) {
        viewModelScope.launch {
            val updates = mapOf(
                "displayName" to displayName.trim().take(80).ifBlank { "FocusFlow User" },
                "tagline" to tagline.trim().take(160),
                "focusMinutes" to focusMinutes.coerceIn(5, 120),
                "weekStartDay" to weekStartDay,
                "onboardingCompleted" to true
            )
            repository.updateUserProfile(updates).onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Failed to save onboarding settings"
                return@launch
            }
            if (includeDemoData) {
                repository.seedDemoData()
            }
            if (!_timerState.value.running && _timerState.value.mode == PomodoroMode.FOCUS) {
                val secs = focusMinutes.coerceIn(5, 120) * 60
                _timerState.value = _timerState.value.copy(remainingSeconds = secs, totalSeconds = secs)
                persistTimerSnapshot()
            }
        }
    }

    fun updatePreferences(updates: Map<String, Any?>, feedback: String = "Preferences updated") {
        viewModelScope.launch {
            repository.updateUserProfile(updates).fold(
                onSuccess = {
                    _feedbackMessage.value = feedback
                    if (!_timerState.value.running) {
                        val nextTotal = durationSecondsFor(_timerState.value.mode, currentProfile())
                        if (updates.containsKey("focusMinutes") && _timerState.value.mode == PomodoroMode.FOCUS) {
                            val mins = (updates["focusMinutes"] as? Int) ?: 25
                            _timerState.value = _timerState.value.copy(remainingSeconds = mins * 60, totalSeconds = mins * 60)
                        } else if (updates.containsKey("shortBreakMinutes") && _timerState.value.mode == PomodoroMode.SHORT_BREAK) {
                            val mins = (updates["shortBreakMinutes"] as? Int) ?: 5
                            _timerState.value = _timerState.value.copy(remainingSeconds = mins * 60, totalSeconds = mins * 60)
                        } else if (updates.containsKey("longBreakMinutes") && _timerState.value.mode == PomodoroMode.LONG_BREAK) {
                            val mins = (updates["longBreakMinutes"] as? Int) ?: 15
                            _timerState.value = _timerState.value.copy(remainingSeconds = mins * 60, totalSeconds = mins * 60)
                        } else {
                            _timerState.value = _timerState.value.copy(totalSeconds = nextTotal)
                        }
                        persistTimerSnapshot()
                    }
                },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Update failed" }
            )
        }
    }

    fun saveTask(task: FocusTask, newSubtaskTitles: List<String> = emptyList()) {
        viewModelScope.launch {
            repository.saveTask(task).fold(
                onSuccess = { savedId ->
                    newSubtaskTitles.forEachIndexed { idx, subTitle ->
                        if (subTitle.isNotBlank()) {
                            repository.addSubtask(savedId, subTitle, idx.toLong())
                        }
                    }
                    val dueMs = task.dueDateEpochMillis
                    if (dueMs != null && dueMs > System.currentTimeMillis() && currentProfile()?.taskRemindersEnabled != false) {
                        FocusNotificationHelper.scheduleReminderAlarm(
                            appContext,
                            "task_$savedId",
                            "Task Due: ${task.title}",
                            "Priority: ${task.safePriority().label} • ${task.category}",
                            dueMs
                        )
                    }
                    _feedbackMessage.value = if (task.id.isBlank()) "Task added" else "Task updated"
                },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Unable to save task" }
            )
        }
    }

    fun toggleTaskCompleted(task: FocusTask) {
        viewModelScope.launch {
            repository.toggleTaskCompleted(task).onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Unable to update task"
            }
        }
    }

    fun moveTaskToDate(taskId: String, dateKey: String, startMinute: Int? = null) {
        viewModelScope.launch {
            repository.moveTaskToDate(taskId, dateKey, startMinute).fold(
                onSuccess = { _feedbackMessage.value = "Moved task to $dateKey" },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Unable to move task" }
            )
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            repository.deleteTask(taskId).fold(
                onSuccess = { _feedbackMessage.value = "Task deleted" },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Unable to delete task" }
            )
        }
    }

    fun addSubtask(taskId: String, title: String, sortOrder: Long) {
        viewModelScope.launch {
            repository.addSubtask(taskId, title, sortOrder).onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Unable to add subtask"
            }
        }
    }

    fun toggleSubtask(subtask: Subtask) {
        viewModelScope.launch {
            repository.toggleSubtask(subtask).onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Unable to update subtask"
            }
        }
    }

    fun deleteSubtask(subtaskId: String) {
        viewModelScope.launch {
            repository.deleteSubtask(subtaskId).onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Unable to delete subtask"
            }
        }
    }

    fun saveEvent(event: PlannerEvent) {
        viewModelScope.launch {
            repository.saveEvent(event).fold(
                onSuccess = { eventId ->
                    val reminderMins = event.reminderMinutesBefore
                    if (reminderMins != null && currentProfile()?.eventRemindersEnabled != false) {
                        val date = runCatching { LocalDate.parse(event.dateKey) }.getOrNull()
                        if (date != null) {
                            val startEpoch = date.atTime(event.startMinute / 60, event.startMinute % 60)
                                .atZone(java.time.ZoneId.systemDefault())
                                .toInstant()
                                .toEpochMilli()
                            val triggerAt = startEpoch - (reminderMins * 60_000L)
                            FocusNotificationHelper.scheduleReminderAlarm(
                                appContext,
                                "event_$eventId",
                                "Upcoming: ${event.title}",
                                "Starts at ${ProductivityAnalytics.formatMinuteOfDay(event.startMinute)}",
                                triggerAt
                            )
                        }
                    }
                    _feedbackMessage.value = if (event.id.isBlank()) "Event scheduled" else "Event updated"
                },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Unable to save event" }
            )
        }
    }

    fun deleteEvent(eventId: String) {
        viewModelScope.launch {
            repository.deleteEvent(eventId).fold(
                onSuccess = { _feedbackMessage.value = "Event deleted" },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Unable to delete event" }
            )
        }
    }

    fun saveNote(note: FocusNote) {
        viewModelScope.launch {
            repository.saveNote(note).fold(
                onSuccess = { _feedbackMessage.value = if (note.id.isBlank()) "Note saved" else "Note updated" },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Unable to save note" }
            )
        }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch {
            repository.deleteNote(noteId).fold(
                onSuccess = { _feedbackMessage.value = "Note deleted" },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Unable to delete note" }
            )
        }
    }

    fun saveReminder(reminder: FocusReminder) {
        viewModelScope.launch {
            repository.saveReminder(reminder).fold(
                onSuccess = { id ->
                    if (!reminder.completed && currentProfile()?.notificationsEnabled != false) {
                        FocusNotificationHelper.scheduleReminderAlarm(
                            appContext,
                            id,
                            reminder.title,
                            reminder.note.ifBlank { "FocusFlow Reminder" },
                            reminder.triggerAtEpochMillis
                        )
                    }
                    _feedbackMessage.value = "Reminder saved"
                },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Unable to save reminder" }
            )
        }
    }

    fun toggleReminder(reminder: FocusReminder) {
        viewModelScope.launch {
            repository.toggleReminder(reminder).onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Unable to update reminder"
            }
        }
    }

    fun deleteReminder(reminderId: String) {
        viewModelScope.launch {
            FocusNotificationHelper.cancelReminderAlarm(appContext, reminderId)
            repository.deleteReminder(reminderId).fold(
                onSuccess = { _feedbackMessage.value = "Reminder deleted" },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Unable to delete reminder" }
            )
        }
    }

    fun saveHabit(habit: Habit) {
        viewModelScope.launch {
            repository.saveHabit(habit).fold(
                onSuccess = { _feedbackMessage.value = if (habit.id.isBlank()) "Habit created" else "Habit updated" },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Unable to save habit" }
            )
        }
    }

    fun toggleHabitCompletion(habitId: String, dateKey: String, currentlyCompleted: Boolean) {
        viewModelScope.launch {
            repository.toggleHabitCompletion(habitId, dateKey, currentlyCompleted).onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Unable to update habit"
            }
        }
    }

    fun deleteHabit(habitId: String) {
        viewModelScope.launch {
            repository.deleteHabit(habitId).fold(
                onSuccess = { _feedbackMessage.value = "Habit deleted" },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Unable to delete habit" }
            )
        }
    }

    fun saveGoal(goal: Goal, newMilestones: List<String> = emptyList()) {
        viewModelScope.launch {
            repository.saveGoal(goal).fold(
                onSuccess = { goalId ->
                    newMilestones.forEachIndexed { index, title ->
                        if (title.isNotBlank()) {
                            repository.addMilestone(goalId, title, index.toLong())
                        }
                    }
                    _feedbackMessage.value = if (goal.id.isBlank()) "Goal created" else "Goal updated"
                },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Unable to save goal" }
            )
        }
    }

    fun deleteGoal(goalId: String) {
        viewModelScope.launch {
            repository.deleteGoal(goalId).fold(
                onSuccess = { _feedbackMessage.value = "Goal deleted" },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Unable to delete goal" }
            )
        }
    }

    fun addMilestone(goalId: String, title: String, sortOrder: Long) {
        viewModelScope.launch {
            repository.addMilestone(goalId, title, sortOrder).onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Unable to add milestone"
            }
        }
    }

    fun toggleMilestone(milestone: GoalMilestone) {
        viewModelScope.launch {
            repository.toggleMilestone(milestone).onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Unable to update milestone"
            }
        }
    }

    fun deleteMilestone(milestoneId: String) {
        viewModelScope.launch {
            repository.deleteMilestone(milestoneId).onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Unable to delete milestone"
            }
        }
    }

    // --- FOCUSFLOW AI ACTIONS ---
    private fun currentContextSnapshot(): String {
        val tasks = (tasksState.value as? UiState.Success)?.data ?: emptyList()
        val events = (eventsState.value as? UiState.Success)?.data ?: emptyList()
        val habits = (habitsState.value as? UiState.Success)?.data ?: emptyList()
        val completions = (habitCompletionsState.value as? UiState.Success)?.data ?: emptyList()
        val goals = (goalsState.value as? UiState.Success)?.data ?: emptyList()
        val sessions = (focusSessionsState.value as? UiState.Success)?.data ?: emptyList()
        return aiRepository.buildContextSnapshot(tasks, events, habits, completions, goals, sessions)
    }

    fun sendAiMessage(userText: String) {
        val clean = userText.trim()
        if (clean.isEmpty() || _aiLoading.value) return
        _aiError.value = null

        val userMsgId = "u_${System.currentTimeMillis()}"
        val modelMsgId = "m_${System.currentTimeMillis() + 1}"
        _aiMessages.value = _aiMessages.value +
            AiChatMessage(id = userMsgId, isUser = true, text = clean) +
            AiChatMessage(id = modelMsgId, isUser = false, text = "", isStreaming = true)

        _aiLoading.value = true
        viewModelScope.launch {
            try {
                val contextSnap = currentContextSnapshot()
                val reply = aiRepository.streamChatReply(
                    history = chatHistory.toList(),
                    userMessage = clean,
                    contextSnapshot = contextSnap,
                    onPartial = { partial ->
                        _aiMessages.value = _aiMessages.value.map { msg ->
                            if (msg.id == modelMsgId) msg.copy(text = partial) else msg
                        }
                    }
                )
                if (reply.isBlank()) {
                    _aiMessages.value = _aiMessages.value.filterNot { it.id == modelMsgId }
                    _aiError.value = "FocusFlow AI returned an empty response."
                } else {
                    chatHistory.add(content("user") { text(clean) })
                    chatHistory.add(content("model") { text(reply) })
                    _aiMessages.value = _aiMessages.value.map { msg ->
                        if (msg.id == modelMsgId) msg.copy(text = reply, isStreaming = false) else msg
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI request timed out", e)
                _aiMessages.value = _aiMessages.value.filterNot { it.id == modelMsgId }
                _aiError.value = "FocusFlow AI timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI chat failed", e)
                _aiMessages.value = _aiMessages.value.filterNot { it.id == modelMsgId }
                _aiError.value = e.localizedMessage ?: "Unable to reach FocusFlow AI."
            } finally {
                _aiLoading.value = false
            }
        }
    }

    fun requestAiStructuredPlan(promptText: String, targetTaskId: String? = null) {
        if (_aiLoading.value) return
        _aiError.value = null
        val userMsgId = "u_${System.currentTimeMillis()}"
        _aiMessages.value = _aiMessages.value + AiChatMessage(id = userMsgId, isUser = true, text = promptText)
        _aiLoading.value = true

        viewModelScope.launch {
            try {
                val (summary, proposals) = aiRepository.generateStructuredPlan(
                    promptText = promptText,
                    contextSnapshot = currentContextSnapshot(),
                    targetTaskId = targetTaskId
                )
                _aiMessages.value = _aiMessages.value + AiChatMessage(
                    id = "m_${System.currentTimeMillis()}",
                    isUser = false,
                    text = "$summary\n\nReview and tap Confirm on any item below to save it to your workspace.",
                    proposals = proposals
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI structured plan timed out", e)
                _aiError.value = "FocusFlow AI timed out while building your plan. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI structured plan failed", e)
                _aiError.value = e.localizedMessage ?: "Failed to generate plan."
            } finally {
                _aiLoading.value = false
            }
        }
    }

    fun confirmAiProposal(messageId: String, proposal: ProposedAiAction) {
        if (proposal.applied) return
        viewModelScope.launch {
            val todayKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            val result: Result<*> = when (proposal.type) {
                ProposedActionType.CREATE_TASK -> repository.saveTask(
                    FocusTask(
                        title = proposal.title,
                        description = proposal.subtitle,
                        scheduledDateKey = proposal.dateKey ?: todayKey,
                        scheduledStartMinute = proposal.startMinute,
                        durationMinutes = proposal.durationMinutes,
                        priority = proposal.priority,
                        category = proposal.category
                    )
                ).also { res ->
                    val taskId = res.getOrNull()
                    if (taskId != null) {
                        proposal.subtasks.forEachIndexed { idx, sub ->
                            repository.addSubtask(taskId, sub, idx.toLong())
                        }
                    }
                }
                ProposedActionType.CREATE_EVENT -> repository.saveEvent(
                    PlannerEvent(
                        title = proposal.title,
                        description = proposal.subtitle,
                        dateKey = proposal.dateKey ?: todayKey,
                        startMinute = proposal.startMinute ?: 9 * 60,
                        durationMinutes = proposal.durationMinutes.coerceAtLeast(15),
                        category = proposal.category
                    )
                )
                ProposedActionType.CREATE_HABIT -> repository.saveHabit(
                    Habit(
                        title = proposal.title,
                        description = proposal.subtitle
                    )
                )
                ProposedActionType.BREAK_DOWN_TASK -> {
                    val targetId = proposal.targetTaskId
                    if (!targetId.isNullOrBlank() && proposal.subtasks.isNotEmpty()) {
                        var lastResult: Result<String> = Result.success("")
                        proposal.subtasks.forEachIndexed { idx, sub ->
                            lastResult = repository.addSubtask(targetId, sub, idx.toLong())
                        }
                        lastResult
                    } else {
                        repository.saveTask(
                            FocusTask(
                                title = proposal.title,
                                description = proposal.subtitle,
                                scheduledDateKey = proposal.dateKey ?: todayKey,
                                durationMinutes = proposal.durationMinutes,
                                priority = proposal.priority,
                                category = proposal.category
                            )
                        ).also { res ->
                            val newId = res.getOrNull()
                            if (newId != null) {
                                proposal.subtasks.forEachIndexed { idx, sub ->
                                    repository.addSubtask(newId, sub, idx.toLong())
                                }
                            }
                        }
                    }
                }
            }

            result.fold(
                onSuccess = {
                    _aiMessages.value = _aiMessages.value.map { msg ->
                        if (msg.id == messageId) {
                            msg.copy(proposals = msg.proposals.map { p ->
                                if (p.id == proposal.id) p.copy(applied = true) else p
                            })
                        } else msg
                    }
                    _feedbackMessage.value = "Added \"${proposal.title}\""
                },
                onFailure = {
                    _feedbackMessage.value = it.localizedMessage ?: "Failed to save AI suggestion"
                }
            )
        }
    }

    fun exportAllDataJson(): String {
        return ProductivityAnalytics.exportUserDataJson(
            profile = currentProfile(),
            tasks = (tasksState.value as? UiState.Success)?.data ?: emptyList(),
            events = (eventsState.value as? UiState.Success)?.data ?: emptyList(),
            notes = (notesState.value as? UiState.Success)?.data ?: emptyList(),
            reminders = (remindersState.value as? UiState.Success)?.data ?: emptyList(),
            sessions = (focusSessionsState.value as? UiState.Success)?.data ?: emptyList(),
            habits = (habitsState.value as? UiState.Success)?.data ?: emptyList(),
            goals = (goalsState.value as? UiState.Success)?.data ?: emptyList(),
            milestones = (milestonesState.value as? UiState.Success)?.data ?: emptyList()
        )
    }

    override fun onCleared() {
        super.onCleared()
        tickerJob?.cancel()
        supportAdManager.clear()
    }
}
