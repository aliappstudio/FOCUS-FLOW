package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.ColorTag
import com.example.data.model.FocusNote
import com.example.data.model.FocusReminder
import com.example.data.model.FocusSessionRecord
import com.example.data.model.FocusTask
import com.example.data.model.Goal
import com.example.data.model.GoalHorizon
import com.example.data.model.GoalMilestone
import com.example.data.model.Habit
import com.example.data.model.HabitCompletion
import com.example.data.model.HabitScheduleType
import com.example.data.model.PlannerEvent
import com.example.data.model.PomodoroMode
import com.example.data.model.RecurrenceType
import com.example.data.model.ReminderSourceType
import com.example.data.model.Subtask
import com.example.data.model.TaskPriority
import com.example.data.model.ThemeMode
import com.example.data.model.UserProfile
import com.example.data.model.WeekStartDay
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class FocusFlowRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing FocusFlow data.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun <T> observeSubcollection(
        uid: String,
        collectionName: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        val activeUid = requireUserId()
        check(activeUid == uid) { "Signed-in user mismatch for $collectionName" }
        val path = "users/$uid/$collectionName"
        emitAll(
            userDoc(uid).collection(collectionName)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        val activeUid = requireUserId()
        check(activeUid == uid) { "Signed-in user mismatch for profile" }
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeTasks(uid: String): Flow<List<FocusTask>> =
        observeSubcollection(uid, "tasks", FocusTask::class.java)

    fun observeSubtasks(uid: String): Flow<List<Subtask>> =
        observeSubcollection(uid, "subtasks", Subtask::class.java)

    fun observeEvents(uid: String): Flow<List<PlannerEvent>> =
        observeSubcollection(uid, "events", PlannerEvent::class.java)

    fun observeNotes(uid: String): Flow<List<FocusNote>> =
        observeSubcollection(uid, "notes", FocusNote::class.java)

    fun observeReminders(uid: String): Flow<List<FocusReminder>> =
        observeSubcollection(uid, "reminders", FocusReminder::class.java)

    fun observeFocusSessions(uid: String): Flow<List<FocusSessionRecord>> =
        observeSubcollection(uid, "focus_sessions", FocusSessionRecord::class.java)

    fun observeHabits(uid: String): Flow<List<Habit>> =
        observeSubcollection(uid, "habits", Habit::class.java)

    fun observeHabitCompletions(uid: String): Flow<List<HabitCompletion>> =
        observeSubcollection(uid, "habit_completions", HabitCompletion::class.java)

    fun observeGoals(uid: String): Flow<List<Goal>> =
        observeSubcollection(uid, "goals", Goal::class.java)

    fun observeMilestones(uid: String): Flow<List<GoalMilestone>> =
        observeSubcollection(uid, "milestones", GoalMilestone::class.java)

    suspend fun ensureUserProfile(
        displayName: String,
        email: String?,
        photoUrl: String?
    ): Result<UserProfile> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            docPath = ref.path
            val snap = ref.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: UserProfile(userId = uid, displayName = displayName)
                Result.success(existing)
            } else {
                val cleanName = displayName.trim().take(80).ifBlank { "FocusFlow User" }
                val tz = ZoneId.systemDefault().id.take(80).ifBlank { "UTC" }
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "email" to email?.trim()?.take(160),
                    "photoUrl" to photoUrl?.trim()?.take(500),
                    "tagline" to "Plan smarter. Focus deeper. Achieve more.",
                    "themeMode" to ThemeMode.SYSTEM.name,
                    "notificationsEnabled" to true,
                    "taskRemindersEnabled" to true,
                    "eventRemindersEnabled" to true,
                    "habitRemindersEnabled" to true,
                    "goalRemindersEnabled" to true,
                    "focusSoundEnabled" to true,
                    "focusNotificationsEnabled" to true,
                    "focusMinutes" to 25,
                    "shortBreakMinutes" to 5,
                    "longBreakMinutes" to 15,
                    "sessionsBeforeLongBreak" to 4,
                    "weekStartDay" to WeekStartDay.MONDAY.name,
                    "timeZoneId" to tz,
                    "onboardingCompleted" to false,
                    "demoDataSeeded" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.set(payload).await()
                val created = ref.get().await().toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(userId = uid, displayName = cleanName)
                Result.success(created)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(updates: Map<String, Any?>): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            docPath = ref.path
            val sanitized = updates.toMutableMap().apply {
                remove("userId")
                remove("createdAt")
                put("updatedAt", FieldValue.serverTimestamp())
            }.filterValues { it != null }
            ref.update(sanitized).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- TASKS ---
    suspend fun saveTask(task: FocusTask): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tasks"
        return try {
            val uid = requireUserId()
            val cleanTitle = task.title.trim().take(200)
            require(cleanTitle.isNotBlank()) { "Task title is required." }
            val collection = userDoc(uid).collection("tasks")
            val isNew = task.id.isBlank()
            val docRef = if (isNew) collection.document() else collection.document(task.id)
            docPath = docRef.path

            val baseFields = mutableMapOf<String, Any?>(
                "title" to cleanTitle,
                "description" to task.description.trim().take(2000),
                "dueDateEpochMillis" to task.dueDateEpochMillis,
                "scheduledDateKey" to task.scheduledDateKey?.trim()?.take(20)?.takeIf { it.isNotBlank() },
                "scheduledStartMinute" to task.scheduledStartMinute?.coerceIn(0, 1439),
                "durationMinutes" to task.durationMinutes.coerceIn(1, 1440),
                "priority" to task.safePriority().name,
                "category" to task.category.trim().take(50).ifBlank { "Work" },
                "labels" to task.labels.map { it.trim().take(30) }.filter { it.isNotBlank() }.take(10),
                "completed" to task.completed,
                "completedAtEpochMillis" to task.completedAtEpochMillis,
                "recurrence" to task.safeRecurrence().name,
                "goalId" to task.goalId?.takeIf { it.isNotBlank() },
                "linkedNoteId" to task.linkedNoteId?.takeIf { it.isNotBlank() },
                "demo" to task.demo,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                baseFields["userId"] = uid
                baseFields["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(baseFields.filterValues { it != null }).await()
            } else {
                // Use update for partial updates without overwriting createdAt; optional deleted fields are omitted via FieldValue.delete() only if needed,
                // here if null we leave or clear cleanly? Wait: rules forbid null values! If we want to clear optional field use FieldValue.delete()!
                val updateMap = baseFields.mapValues { (_, value) ->
                    value ?: FieldValue.delete()
                }
                docRef.update(updateMap).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (task.id.isBlank()) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleTaskCompleted(task: FocusTask): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tasks/${task.id}"
        return try {
            val uid = requireUserId()
            require(task.id.isNotBlank()) { "Task ID is required." }
            val docRef = userDoc(uid).collection("tasks").document(task.id)
            docPath = docRef.path
            val nextCompleted = !task.completed
            val payload = mutableMapOf<String, Any>(
                "completed" to nextCompleted,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (nextCompleted) {
                payload["completedAtEpochMillis"] = System.currentTimeMillis()
            } else {
                payload["completedAtEpochMillis"] = FieldValue.delete()
            }
            docRef.update(payload).await()

            // If recurring and just completed, create next occurrence automatically
            if (nextCompleted && task.safeRecurrence() != RecurrenceType.NONE) {
                val baseDate = task.scheduledDateKey?.let {
                    runCatching { LocalDate.parse(it) }.getOrNull()
                } ?: LocalDate.now()
                val nextDate = when (task.safeRecurrence()) {
                    RecurrenceType.DAILY -> baseDate.plusDays(1)
                    RecurrenceType.WEEKLY -> baseDate.plusWeeks(1)
                    RecurrenceType.MONTHLY -> baseDate.plusMonths(1)
                    RecurrenceType.NONE -> baseDate
                }
                val nextDueMillis = nextDate.atTime(18, 0)
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
                saveTask(
                    task.copy(
                        id = "",
                        completed = false,
                        completedAtEpochMillis = null,
                        scheduledDateKey = nextDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
                        dueDateEpochMillis = nextDueMillis
                    )
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun moveTaskToDate(taskId: String, dateKey: String, startMinute: Int? = null): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tasks/$taskId"
        return try {
            val uid = requireUserId()
            require(taskId.isNotBlank())
            val docRef = userDoc(uid).collection("tasks").document(taskId)
            docPath = docRef.path
            val map = mutableMapOf<String, Any>(
                "scheduledDateKey" to dateKey.take(20),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (startMinute != null) {
                map["scheduledStartMinute"] = startMinute.coerceIn(0, 1439)
            }
            docRef.update(map).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(taskId: String): Result<Unit> =
        deleteDocument("tasks", taskId)

    // --- SUBTASKS ---
    suspend fun addSubtask(taskId: String, title: String, sortOrder: Long): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/subtasks"
        return try {
            val uid = requireUserId()
            val clean = title.trim().take(200)
            require(taskId.isNotBlank() && clean.isNotBlank()) { "Subtask title is required." }
            val ref = userDoc(uid).collection("subtasks").document()
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "taskId" to taskId.take(128),
                "title" to clean,
                "completed" to false,
                "sortOrder" to sortOrder.coerceIn(0L, 10000L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleSubtask(subtask: Subtask): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/subtasks/${subtask.id}"
        return try {
            val uid = requireUserId()
            require(subtask.id.isNotBlank())
            val ref = userDoc(uid).collection("subtasks").document(subtask.id)
            docPath = ref.path
            ref.update(
                mapOf(
                    "completed" to !subtask.completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSubtask(subtaskId: String): Result<Unit> =
        deleteDocument("subtasks", subtaskId)

    // --- EVENTS ---
    suspend fun saveEvent(event: PlannerEvent): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/events"
        return try {
            val uid = requireUserId()
            val cleanTitle = event.title.trim().take(200)
            require(cleanTitle.isNotBlank()) { "Event title is required." }
            require(event.dateKey.length >= 8) { "Date is required." }
            val collection = userDoc(uid).collection("events")
            val isNew = event.id.isBlank()
            val ref = if (isNew) collection.document() else collection.document(event.id)
            docPath = ref.path

            val fields = mutableMapOf<String, Any?>(
                "title" to cleanTitle,
                "description" to event.description.trim().take(2000),
                "dateKey" to event.dateKey.trim().take(20),
                "startMinute" to event.startMinute.coerceIn(0, 1439),
                "durationMinutes" to event.durationMinutes.coerceIn(5, 1440),
                "category" to event.category.trim().take(50).ifBlank { "Work" },
                "colorTag" to event.safeColorTag().name,
                "routine" to event.routine,
                "reminderMinutesBefore" to event.reminderMinutesBefore?.coerceIn(0, 1440),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                fields["userId"] = uid
                fields["createdAt"] = FieldValue.serverTimestamp()
                ref.set(fields.filterValues { it != null }).await()
            } else {
                ref.update(fields.mapValues { (_, v) -> v ?: FieldValue.delete() }).await()
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (event.id.isBlank()) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteEvent(eventId: String): Result<Unit> =
        deleteDocument("events", eventId)

    // --- NOTES ---
    suspend fun saveNote(note: FocusNote): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notes"
        return try {
            val uid = requireUserId()
            val cleanTitle = note.title.trim().take(200)
            require(cleanTitle.isNotBlank()) { "Note title is required." }
            val collection = userDoc(uid).collection("notes")
            val isNew = note.id.isBlank()
            val ref = if (isNew) collection.document() else collection.document(note.id)
            docPath = ref.path

            val fields = mutableMapOf<String, Any?>(
                "title" to cleanTitle,
                "content" to note.content.take(20000),
                "category" to note.category.trim().take(50).ifBlank { "General" },
                "tags" to note.tags.map { it.trim().take(30) }.filter { it.isNotBlank() }.take(10),
                "pinned" to note.pinned,
                "archived" to note.archived,
                "linkedTaskId" to note.linkedTaskId?.takeIf { it.isNotBlank() },
                "colorTag" to note.safeColorTag().name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                fields["userId"] = uid
                fields["createdAt"] = FieldValue.serverTimestamp()
                ref.set(fields.filterValues { it != null }).await()
            } else {
                ref.update(fields.mapValues { (_, v) -> v ?: FieldValue.delete() }).await()
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (note.id.isBlank()) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteNote(noteId: String): Result<Unit> =
        deleteDocument("notes", noteId)

    // --- REMINDERS ---
    suspend fun saveReminder(reminder: FocusReminder): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/reminders"
        return try {
            val uid = requireUserId()
            val cleanTitle = reminder.title.trim().take(200)
            require(cleanTitle.isNotBlank()) { "Reminder title is required." }
            val collection = userDoc(uid).collection("reminders")
            val isNew = reminder.id.isBlank()
            val ref = if (isNew) collection.document() else collection.document(reminder.id)
            docPath = ref.path

            val fields = mutableMapOf<String, Any?>(
                "title" to cleanTitle,
                "note" to reminder.note.trim().take(500),
                "triggerAtEpochMillis" to reminder.triggerAtEpochMillis,
                "sourceType" to reminder.safeSourceType().name,
                "sourceId" to reminder.sourceId?.takeIf { it.isNotBlank() },
                "completed" to reminder.completed,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                fields["userId"] = uid
                fields["createdAt"] = FieldValue.serverTimestamp()
                ref.set(fields.filterValues { it != null }).await()
            } else {
                ref.update(fields.mapValues { (_, v) -> v ?: FieldValue.delete() }).await()
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (reminder.id.isBlank()) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleReminder(reminder: FocusReminder): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/reminders/${reminder.id}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("reminders").document(reminder.id)
            docPath = ref.path
            ref.update(
                mapOf(
                    "completed" to !reminder.completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteReminder(reminderId: String): Result<Unit> =
        deleteDocument("reminders", reminderId)

    // --- FOCUS SESSIONS ---
    suspend fun recordFocusSession(
        mode: PomodoroMode,
        durationMinutes: Int,
        linkedTaskId: String?,
        linkedTaskTitle: String?,
        dateKey: String
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/focus_sessions"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("focus_sessions").document()
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "mode" to mode.name,
                "durationMinutes" to durationMinutes.coerceIn(1, 180),
                "linkedTaskId" to linkedTaskId?.takeIf { it.isNotBlank() },
                "linkedTaskTitle" to linkedTaskTitle?.trim()?.take(200)?.takeIf { it.isNotBlank() },
                "dateKey" to dateKey.take(20),
                "completedAtEpochMillis" to System.currentTimeMillis(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    // --- HABITS ---
    suspend fun saveHabit(habit: Habit): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/habits"
        return try {
            val uid = requireUserId()
            val cleanTitle = habit.title.trim().take(120)
            require(cleanTitle.isNotBlank()) { "Habit title is required." }
            val collection = userDoc(uid).collection("habits")
            val isNew = habit.id.isBlank()
            val ref = if (isNew) collection.document() else collection.document(habit.id)
            docPath = ref.path

            val fields = mutableMapOf<String, Any?>(
                "title" to cleanTitle,
                "description" to habit.description.trim().take(500),
                "scheduleType" to habit.safeScheduleType().name,
                "customDays" to habit.customDays.distinct().filter { it in 1..7 }.take(7),
                "targetPerWeek" to habit.targetPerWeek.coerceIn(1, 7),
                "reminderTimeText" to habit.reminderTimeText?.trim()?.take(20)?.takeIf { it.isNotBlank() },
                "colorTag" to habit.safeColorTag().name,
                "archived" to habit.archived,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                fields["userId"] = uid
                fields["createdAt"] = FieldValue.serverTimestamp()
                ref.set(fields.filterValues { it != null }).await()
            } else {
                ref.update(fields.mapValues { (_, v) -> v ?: FieldValue.delete() }).await()
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (habit.id.isBlank()) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleHabitCompletion(habitId: String, dateKey: String, currentlyCompleted: Boolean): Result<Unit> {
        val docId = "${habitId}_${dateKey}"
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/habit_completions/$docId"
        return try {
            val uid = requireUserId()
            require(habitId.isNotBlank() && dateKey.length >= 8)
            val ref = userDoc(uid).collection("habit_completions").document(docId)
            docPath = ref.path
            if (currentlyCompleted) {
                ref.delete().await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "habitId" to habitId.take(128),
                        "dateKey" to dateKey.take(20),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteHabit(habitId: String): Result<Unit> =
        deleteDocument("habits", habitId)

    // --- GOALS & MILESTONES ---
    suspend fun saveGoal(goal: Goal): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/goals"
        return try {
            val uid = requireUserId()
            val cleanTitle = goal.title.trim().take(200)
            require(cleanTitle.isNotBlank()) { "Goal title is required." }
            val collection = userDoc(uid).collection("goals")
            val isNew = goal.id.isBlank()
            val ref = if (isNew) collection.document() else collection.document(goal.id)
            docPath = ref.path

            val fields = mutableMapOf<String, Any?>(
                "title" to cleanTitle,
                "description" to goal.description.trim().take(2000),
                "horizon" to goal.safeHorizon().name,
                "category" to goal.category.trim().take(50).ifBlank { "Personal" },
                "targetDateEpochMillis" to goal.targetDateEpochMillis,
                "targetMetricValue" to goal.targetMetricValue.coerceIn(0.0, 1000000.0),
                "currentMetricValue" to goal.currentMetricValue.coerceIn(0.0, 1000000.0),
                "metricUnit" to goal.metricUnit.trim().take(30),
                "completed" to goal.completed,
                "achievedAtEpochMillis" to goal.achievedAtEpochMillis,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                fields["userId"] = uid
                fields["createdAt"] = FieldValue.serverTimestamp()
                ref.set(fields.filterValues { it != null }).await()
            } else {
                ref.update(fields.mapValues { (_, v) -> v ?: FieldValue.delete() }).await()
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (goal.id.isBlank()) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteGoal(goalId: String): Result<Unit> =
        deleteDocument("goals", goalId)

    suspend fun addMilestone(goalId: String, title: String, sortOrder: Long): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/milestones"
        return try {
            val uid = requireUserId()
            val clean = title.trim().take(200)
            require(goalId.isNotBlank() && clean.isNotBlank()) { "Milestone title is required." }
            val ref = userDoc(uid).collection("milestones").document()
            docPath = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "goalId" to goalId.take(128),
                    "title" to clean,
                    "completed" to false,
                    "sortOrder" to sortOrder.coerceIn(0L, 10000L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleMilestone(milestone: GoalMilestone): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/milestones/${milestone.id}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("milestones").document(milestone.id)
            docPath = ref.path
            ref.update(
                mapOf(
                    "completed" to !milestone.completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMilestone(milestoneId: String): Result<Unit> =
        deleteDocument("milestones", milestoneId)

    // --- ONBOARDING SAMPLE DATA (Clearly labeled Demo Data) ---
    suspend fun seedDemoData(): Result<Unit> {
        val today = LocalDate.now()
        val todayKey = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val tomorrowKey = today.plusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val todayEndMs = today.atTime(18, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        return try {
            val goalRes = saveGoal(
                Goal(
                    title = "[Demo] Launch Personal Focus System",
                    description = "Sample goal showing milestones, targets, and linked tasks.",
                    horizon = GoalHorizon.SHORT_TERM.name,
                    category = "Work",
                    targetDateEpochMillis = today.plusDays(14).atTime(18, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                    targetMetricValue = 5.0,
                    currentMetricValue = 1.0,
                    metricUnit = "steps"
                )
            )
            val goalId = goalRes.getOrNull()
            if (goalId != null) {
                addMilestone(goalId, "Set up daily top-3 priorities", 0L)
                addMilestone(goalId, "Complete two 25-min deep focus blocks", 1L)
                addMilestone(goalId, "Review weekly analytics on Sunday", 2L)
            }

            val task1 = saveTask(
                FocusTask(
                    title = "[Demo] Map today's top 3 priorities",
                    description = "Sample task — edit, check off, or delete anytime.",
                    dueDateEpochMillis = todayEndMs,
                    scheduledDateKey = todayKey,
                    scheduledStartMinute = 9 * 60,
                    durationMinutes = 30,
                    priority = TaskPriority.HIGH.name,
                    category = "Work",
                    labels = listOf("demo", "planning"),
                    goalId = goalId,
                    demo = true
                )
            ).getOrNull()
            if (task1 != null) {
                addSubtask(task1, "Review calendar events", 0L)
                addSubtask(task1, "Pick one 25-min focus task", 1L)
            }

            saveTask(
                FocusTask(
                    title = "[Demo] 25-minute Deep Focus Sprint",
                    description = "Try starting this task from the Focus Timer.",
                    dueDateEpochMillis = todayEndMs,
                    scheduledDateKey = todayKey,
                    scheduledStartMinute = 11 * 60,
                    durationMinutes = 25,
                    priority = TaskPriority.MEDIUM.name,
                    category = "Learning",
                    labels = listOf("demo", "focus"),
                    demo = true
                )
            )
            saveTask(
                FocusTask(
                    title = "[Demo] Plan tomorrow's schedule",
                    description = "Drag or move tasks between dates in Planner.",
                    scheduledDateKey = tomorrowKey,
                    scheduledStartMinute = 10 * 60,
                    durationMinutes = 20,
                    priority = TaskPriority.LOW.name,
                    category = "Personal",
                    labels = listOf("demo"),
                    demo = true
                )
            )

            saveEvent(
                PlannerEvent(
                    title = "[Demo] Morning Alignment Routine",
                    description = "Sample routine block on your daily planner.",
                    dateKey = todayKey,
                    startMinute = 8 * 60 + 30,
                    durationMinutes = 30,
                    category = "Routine",
                    colorTag = ColorTag.MINT.name,
                    routine = true
                )
            )

            saveNote(
                FocusNote(
                    title = "[Demo] Welcome to FocusFlow Notes",
                    content = "# Quick Guide\n- Use **bold** or checklists in your notes\n- Pin important notes to keep them at the top\n- Link notes directly to tasks",
                    category = "Guide",
                    tags = listOf("demo", "tips"),
                    pinned = true,
                    linkedTaskId = task1,
                    colorTag = ColorTag.PURPLE.name
                )
            )

            saveHabit(
                Habit(
                    title = "[Demo] Mindful Hydrate & Stretch",
                    description = "Sample daily habit — tap to build a streak.",
                    scheduleType = HabitScheduleType.DAILY.name,
                    customDays = listOf(1, 2, 3, 4, 5, 6, 7),
                    targetPerWeek = 7,
                    reminderTimeText = "09:00",
                    colorTag = ColorTag.MINT.name
                )
            )

            updateUserProfile(mapOf("demoDataSeeded" to true, "onboardingCompleted" to true))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun deleteDocument(collectionName: String, docId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/$collectionName/$docId"
        return try {
            val uid = requireUserId()
            require(docId.isNotBlank()) { "Document ID is required for delete." }
            val ref = userDoc(uid).collection(collectionName).document(docId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
