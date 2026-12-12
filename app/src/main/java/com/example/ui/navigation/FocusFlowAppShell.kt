package com.example.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.signOutUser
import com.example.data.model.ThemeMode
import com.example.data.model.UiState
import com.example.data.model.WeekStartDay
import com.example.ui.ai.AiAssistantScreen
import com.example.ui.analytics.AnalyticsScreen
import com.example.ui.auth.OnboardingScreen
import com.example.ui.components.FriendlyErrorCard
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.goals.GoalsScreen
import com.example.ui.habits.HabitsScreen
import com.example.ui.notes.NotesAndRemindersScreen
import com.example.ui.planner.PlannerScreen
import com.example.ui.profile.ProfileAndSettingsScreen
import com.example.ui.tasks.TasksScreen
import com.example.ui.theme.FocusFlowTheme
import com.example.ui.timer.PomodoroTimerScreen
import com.example.viewmodel.FocusFlowViewModel
import kotlinx.coroutines.launch

enum class PrimaryTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME("Home", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    TASKS("Tasks", Icons.Rounded.CheckBox, Icons.Outlined.CheckBox, "nav_tasks"),
    PLANNER("Planner", Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth, "nav_planner"),
    GOALS("Goals", Icons.Rounded.Flag, Icons.Outlined.Flag, "nav_goals"),
    PROFILE("Profile", Icons.Rounded.Person, Icons.Outlined.Person, "nav_profile")
}

enum class SecondaryDestination {
    NOTES,
    TIMER,
    HABITS,
    ANALYTICS,
    AI_ASSISTANT
}

@Composable
fun FocusFlowAuthenticatedApp(
    viewModel: FocusFlowViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val profileUi by viewModel.profileState.collectAsStateWithLifecycle()
    val tasksUi by viewModel.tasksState.collectAsStateWithLifecycle()
    val subtasksUi by viewModel.subtasksState.collectAsStateWithLifecycle()
    val eventsUi by viewModel.eventsState.collectAsStateWithLifecycle()
    val notesUi by viewModel.notesState.collectAsStateWithLifecycle()
    val remindersUi by viewModel.remindersState.collectAsStateWithLifecycle()
    val sessionsUi by viewModel.focusSessionsState.collectAsStateWithLifecycle()
    val habitsUi by viewModel.habitsState.collectAsStateWithLifecycle()
    val completionsUi by viewModel.habitCompletionsState.collectAsStateWithLifecycle()
    val goalsUi by viewModel.goalsState.collectAsStateWithLifecycle()
    val milestonesUi by viewModel.milestonesState.collectAsStateWithLifecycle()
    val timerState by viewModel.timerState.collectAsStateWithLifecycle()
    val aiMessages by viewModel.aiMessages.collectAsStateWithLifecycle()
    val aiLoading by viewModel.aiLoading.collectAsStateWithLifecycle()
    val aiError by viewModel.aiError.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val supportAdState by viewModel.supportAdState.collectAsStateWithLifecycle()

    val profile = (profileUi as? UiState.Success)?.data
    val themeMode = profile?.safeThemeMode() ?: ThemeMode.SYSTEM

    FocusFlowTheme(themeMode = themeMode) {
        val snackbarHostState = remember { SnackbarHostState() }
        LaunchedEffect(feedback) {
            if (feedback != null) {
                snackbarHostState.showSnackbar(feedback!!)
                viewModel.clearFeedbackMessage()
            }
        }

        if (profileUi is UiState.Loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@FocusFlowTheme
        }

        if (profileUi is UiState.Error) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                FriendlyErrorCard(message = (profileUi as UiState.Error).message)
            }
            return@FocusFlowTheme
        }

        if (profile != null && !profile.onboardingCompleted) {
            OnboardingScreen(
                profile = profile,
                onComplete = { name, tagline, focusMins, weekStart, includeDemo ->
                    viewModel.completeOnboarding(name, tagline, focusMins, weekStart, includeDemo)
                }
            )
            return@FocusFlowTheme
        }

        var currentTab by remember { mutableStateOf(PrimaryTab.HOME) }
        var secondaryScreen by remember { mutableStateOf<SecondaryDestination?>(null) }
        var newTaskSignal by remember { mutableIntStateOf(0) }
        var aiPrefillPrompt by remember { mutableStateOf<String?>(null) }

        if (secondaryScreen != null) {
            BackHandler { secondaryScreen = null }
        } else if (currentTab != PrimaryTab.HOME) {
            BackHandler { currentTab = PrimaryTab.HOME }
        }

        val tasks = (tasksUi as? UiState.Success)?.data ?: emptyList()
        val subtasks = (subtasksUi as? UiState.Success)?.data ?: emptyList()
        val events = (eventsUi as? UiState.Success)?.data ?: emptyList()
        val notes = (notesUi as? UiState.Success)?.data ?: emptyList()
        val reminders = (remindersUi as? UiState.Success)?.data ?: emptyList()
        val sessions = (sessionsUi as? UiState.Success)?.data ?: emptyList()
        val habits = (habitsUi as? UiState.Success)?.data ?: emptyList()
        val completions = (completionsUi as? UiState.Success)?.data ?: emptyList()
        val goals = (goalsUi as? UiState.Success)?.data ?: emptyList()
        val milestones = (milestonesUi as? UiState.Success)?.data ?: emptyList()

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (!useNavRail && secondaryScreen == null) {
                        NavigationBar {
                            PrimaryTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavRail && secondaryScreen == null) {
                        NavigationRail {
                            PrimaryTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.weight(1f).fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box(modifier = Modifier.widthIn(max = 960.dp).fillMaxSize()) {
                            when (secondaryScreen) {
                                SecondaryDestination.NOTES -> NotesAndRemindersScreen(
                                    notes = notes,
                                    reminders = reminders,
                                    tasks = tasks,
                                    onBack = { secondaryScreen = null },
                                    onSaveNote = viewModel::saveNote,
                                    onDeleteNote = viewModel::deleteNote,
                                    onSaveReminder = viewModel::saveReminder,
                                    onToggleReminder = viewModel::toggleReminder,
                                    onDeleteReminder = viewModel::deleteReminder
                                )
                                SecondaryDestination.TIMER -> PomodoroTimerScreen(
                                    timerState = timerState,
                                    profile = profile,
                                    tasks = tasks,
                                    sessions = sessions,
                                    onBack = { secondaryScreen = null },
                                    onSelectMode = viewModel::selectPomodoroMode,
                                    onSelectTask = viewModel::selectPomodoroTask,
                                    onStartOrPause = viewModel::startOrPauseTimer,
                                    onReset = viewModel::resetTimer,
                                    onUpdateSettings = { focusM, shortM, longM, cycle, sound, notif ->
                                        viewModel.updatePreferences(
                                            mapOf(
                                                "focusMinutes" to focusM,
                                                "shortBreakMinutes" to shortM,
                                                "longBreakMinutes" to longM,
                                                "sessionsBeforeLongBreak" to cycle,
                                                "focusSoundEnabled" to sound,
                                                "focusNotificationsEnabled" to notif
                                            ),
                                            "Timer preferences saved"
                                        )
                                    }
                                )
                                SecondaryDestination.HABITS -> HabitsScreen(
                                    habits = habits,
                                    completions = completions,
                                    onBack = { secondaryScreen = null },
                                    onToggleHabitDate = viewModel::toggleHabitCompletion,
                                    onSaveHabit = viewModel::saveHabit,
                                    onDeleteHabit = viewModel::deleteHabit
                                )
                                SecondaryDestination.ANALYTICS -> AnalyticsScreen(
                                    tasks = tasks,
                                    sessions = sessions,
                                    habits = habits,
                                    habitCompletions = completions,
                                    goals = goals,
                                    milestones = milestones,
                                    onBack = { secondaryScreen = null }
                                )
                                SecondaryDestination.AI_ASSISTANT -> AiAssistantScreen(
                                    messages = aiMessages,
                                    isLoading = aiLoading,
                                    errorMessage = aiError,
                                    prefilledPrompt = aiPrefillPrompt,
                                    onClearPrefill = { aiPrefillPrompt = null },
                                    onBack = { secondaryScreen = null },
                                    onSendMessage = viewModel::sendAiMessage,
                                    onRequestStructuredPlan = { prompt -> viewModel.requestAiStructuredPlan(prompt) },
                                    onConfirmProposal = viewModel::confirmAiProposal
                                )
                                null -> when (currentTab) {
                                    PrimaryTab.HOME -> DashboardScreen(
                                        profile = profile,
                                        tasks = tasks,
                                        events = events,
                                        notes = notes,
                                        reminders = reminders,
                                        sessions = sessions,
                                        habits = habits,
                                        habitCompletions = completions,
                                        goals = goals,
                                        milestones = milestones,
                                        timerState = timerState,
                                        onQuickAddTask = {
                                            currentTab = PrimaryTab.TASKS
                                            newTaskSignal++
                                        },
                                        onToggleTask = viewModel::toggleTaskCompleted,
                                        onToggleHabit = { habit, done ->
                                            viewModel.toggleHabitCompletion(
                                                habit.id,
                                                com.example.domain.ProductivityAnalytics.todayDateKey(),
                                                done
                                            )
                                        },
                                        onToggleReminder = viewModel::toggleReminder,
                                        onOpenTasks = { currentTab = PrimaryTab.TASKS },
                                        onOpenPlanner = { currentTab = PrimaryTab.PLANNER },
                                        onOpenNotes = { secondaryScreen = SecondaryDestination.NOTES },
                                        onOpenTimer = { secondaryScreen = SecondaryDestination.TIMER },
                                        onOpenHabits = { secondaryScreen = SecondaryDestination.HABITS },
                                        onOpenGoals = { currentTab = PrimaryTab.GOALS },
                                        onOpenAnalytics = { secondaryScreen = SecondaryDestination.ANALYTICS },
                                        onOpenAiAssistant = { secondaryScreen = SecondaryDestination.AI_ASSISTANT },
                                        onOpenProfile = { currentTab = PrimaryTab.PROFILE }
                                    )
                                    PrimaryTab.TASKS -> TasksScreen(
                                        tasks = tasks,
                                        subtasks = subtasks,
                                        goals = goals,
                                        openNewTaskSheetSignal = newTaskSignal,
                                        onToggleTask = viewModel::toggleTaskCompleted,
                                        onSaveTask = viewModel::saveTask,
                                        onDeleteTask = viewModel::deleteTask,
                                        onAddSubtask = viewModel::addSubtask,
                                        onToggleSubtask = viewModel::toggleSubtask,
                                        onDeleteSubtask = viewModel::deleteSubtask,
                                        onAskAiBreakdown = { task ->
                                            aiPrefillPrompt = "Break down the task \"${task.title}\" into 4 clear actionable subtasks."
                                            secondaryScreen = SecondaryDestination.AI_ASSISTANT
                                        }
                                    )
                                    PrimaryTab.PLANNER -> PlannerScreen(
                                        events = events,
                                        tasks = tasks,
                                        reminders = reminders,
                                        weekStartDay = profile?.safeWeekStartDay() ?: WeekStartDay.MONDAY,
                                        onSaveEvent = viewModel::saveEvent,
                                        onDeleteEvent = viewModel::deleteEvent,
                                        onToggleTask = viewModel::toggleTaskCompleted,
                                        onMoveTaskToDate = viewModel::moveTaskToDate
                                    )
                                    PrimaryTab.GOALS -> GoalsScreen(
                                        goals = goals,
                                        milestones = milestones,
                                        tasks = tasks,
                                        onSaveGoal = viewModel::saveGoal,
                                        onDeleteGoal = viewModel::deleteGoal,
                                        onAddMilestone = viewModel::addMilestone,
                                        onToggleMilestone = viewModel::toggleMilestone,
                                        onDeleteMilestone = viewModel::deleteMilestone,
                                        onOpenAnalytics = { secondaryScreen = SecondaryDestination.ANALYTICS }
                                    )
                                    PrimaryTab.PROFILE -> ProfileAndSettingsScreen(
                                        profile = profile,
                                        supportAdState = supportAdState,
                                        onPrepareSupportAd = viewModel::prepareSupportAd,
                                        onWatchSupportAd = viewModel::watchSupportAd,
                                        onDismissSupportAdFeedback = viewModel::dismissSupportAdFeedback,
                                        onUpdatePreferences = viewModel::updatePreferences,
                                        onExportDataJson = viewModel::exportAllDataJson,
                                        onSignOut = {
                                            scope.launch {
                                                signOutUser(credentialManager, scope)
                                            }
                                        }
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
