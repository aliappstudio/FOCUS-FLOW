package com.example.data.ai

import android.util.Log
import com.example.data.model.FocusTask
import com.example.data.model.Goal
import com.example.data.model.Habit
import com.example.data.model.HabitCompletion
import com.example.data.model.PlannerEvent
import com.example.data.model.FocusSessionRecord
import com.example.domain.ProductivityAnalytics
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private const val TAG = "FocusAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

enum class ProposedActionType {
    CREATE_TASK,
    CREATE_EVENT,
    CREATE_HABIT,
    BREAK_DOWN_TASK
}

data class ProposedAiAction(
    val id: String,
    val type: ProposedActionType,
    val title: String,
    val subtitle: String,
    val priority: String = "MEDIUM",
    val category: String = "Work",
    val durationMinutes: Int = 30,
    val dateKey: String? = null,
    val startMinute: Int? = null,
    val subtasks: List<String> = emptyList(),
    val targetTaskId: String? = null,
    val applied: Boolean = false
)

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val proposals: List<ProposedAiAction> = emptyList(),
    val isStreaming: Boolean = false
)

class FocusAiRepository {

    private val systemPrompt = content {
        text(
            """
            You are FocusFlow AI, a calm, practical, encouraging productivity assistant inside the FocusFlow app.
            Rules:
            1. Use ONLY the user's real FocusFlow context provided in the prompt. Never invent tasks, focus minutes, streaks, or statistics that are not in the context.
            2. If the user has no activity yet in a category, acknowledge it honestly and offer helpful next steps.
            3. Keep responses concise, structured with clear bullet points, realistic time estimates, and actionable prioritization.
            4. Never claim to have modified or deleted user data automatically — when proposing new tasks, events, habits, or task breakdowns, state clearly that the user can confirm them.
            """.trimIndent()
        )
    }

    private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryChatModel by lazy {
        createChatModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackChatModel by lazy {
        createChatModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val proposalSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Brief helpful explanation of the proposed plan"),
            "actions" to Schema.array(
                description = "Concrete tasks, schedule events, habits, or subtask breakdowns for user confirmation",
                items = Schema.obj(
                    properties = mapOf(
                        "actionType" to Schema.enumeration(
                            listOf("CREATE_TASK", "CREATE_EVENT", "CREATE_HABIT", "BREAK_DOWN_TASK"),
                            description = "Type of action to propose"
                        ),
                        "title" to Schema.string(description = "Short title of the task, event, or habit"),
                        "subtitle" to Schema.string(description = "Why or when this fits the user's schedule"),
                        "priority" to Schema.enumeration(listOf("HIGH", "MEDIUM", "LOW")),
                        "category" to Schema.string(description = "Work, Personal, Health, Learning, or Finance"),
                        "durationMinutes" to Schema.integer(description = "Realistic duration in minutes (5-180)"),
                        "dateKey" to Schema.string(description = "YYYY-MM-DD date", nullable = true),
                        "startMinute" to Schema.integer(description = "Minutes from midnight 0-1439", nullable = true),
                        "subtasks" to Schema.array(items = Schema.string(), description = "Optional steps for task breakdown")
                    ),
                    optionalProperties = listOf("dateKey", "startMinute", "subtasks")
                )
            )
        )
    )

    private fun proposalConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = proposalSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryProposalModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            systemInstruction = systemPrompt,
            generationConfig = proposalConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackProposalModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            systemInstruction = systemPrompt,
            generationConfig = proposalConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun buildContextSnapshot(
        tasks: List<FocusTask>,
        events: List<PlannerEvent>,
        habits: List<Habit>,
        habitCompletions: List<HabitCompletion>,
        goals: List<Goal>,
        sessions: List<FocusSessionRecord>
    ): String {
        val today = LocalDate.now()
        val todayKey = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val pendingTasks = tasks.filter { !it.completed }.take(20)
        val completedCount = tasks.count { it.completed }
        val todayEvents = events.filter { it.dateKey == todayKey }.sortedBy { it.startMinute }.take(15)
        val totalFocusMin = sessions.filter { it.mode == "FOCUS" }.sumOf { it.durationMinutes }
        val habitSummaries = habits.filter { !it.archived }.take(10).map { h ->
            val streak = ProductivityAnalytics.calculateHabitStreak(h, habitCompletions, today)
            "- ${h.title} (${h.scheduleType}, streak=$streak days)"
        }
        val goalSummaries = goals.take(10).map { g ->
            "- ${g.title} [${g.horizon}] ${g.currentMetricValue.toInt()}/${g.targetMetricValue.toInt()} ${g.metricUnit} (completed=${g.completed})"
        }
        return buildString {
            appendLine("Current Date: $todayKey")
            appendLine("Tasks Summary: ${pendingTasks.size} pending, $completedCount completed.")
            if (pendingTasks.isNotEmpty()) {
                appendLine("Pending Tasks:")
                pendingTasks.forEach { t ->
                    appendLine("- [id=${t.id}] ${t.title} | priority=${t.priority} | category=${t.category} | date=${t.scheduledDateKey ?: "unscheduled"} | ${t.durationMinutes}m")
                }
            }
            if (todayEvents.isNotEmpty()) {
                appendLine("Today's Events:")
                todayEvents.forEach { e ->
                    appendLine("- ${e.title} at ${ProductivityAnalytics.formatMinuteOfDay(e.startMinute)} (${e.durationMinutes}m)")
                }
            }
            if (habitSummaries.isNotEmpty()) {
                appendLine("Active Habits:")
                habitSummaries.forEach { appendLine(it) }
            }
            if (goalSummaries.isNotEmpty()) {
                appendLine("Goals:")
                goalSummaries.forEach { appendLine(it) }
            }
            appendLine("Recorded Focus Sessions: ${sessions.count { it.mode == "FOCUS" }} sessions, $totalFocusMin total focus minutes.")
        }
    }

    suspend fun streamChatReply(
        history: List<Content>,
        userMessage: String,
        contextSnapshot: String,
        onPartial: (String) -> Unit
    ): String {
        val augmentedMessage = """
            [User's Live FocusFlow Data]
            $contextSnapshot

            [User Request]
            $userMessage
        """.trimIndent()

        return runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val chat = model.startChat(history = history)
            val buffer = StringBuilder()
            chat.sendMessageStream(augmentedMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartial(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    suspend fun generateStructuredPlan(
        promptText: String,
        contextSnapshot: String,
        targetTaskId: String? = null
    ): Pair<String, List<ProposedAiAction>> {
        val fullPrompt = """
            [User's Live FocusFlow Data]
            $contextSnapshot

            [Instruction]
            $promptText
            Provide a realistic, concise summary and up to 5 actionable items for the user to confirm before saving.
        """.trimIndent()

        val jsonStr = runWithFallback(primaryProposalModel, fallbackProposalModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(fullPrompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonStr.isBlank()) {
            throw IllegalStateException("FocusFlow AI returned an empty response.")
        }

        val root = JSONObject(jsonStr)
        val summary = root.optString("summary", "Here is a suggested plan for your confirmation:")
        val actionsArr = root.optJSONArray("actions")
        val actions = mutableListOf<ProposedAiAction>()
        if (actionsArr != null) {
            for (i in 0 until actionsArr.length()) {
                val obj = actionsArr.getJSONObject(i)
                val rawType = obj.optString("actionType", "CREATE_TASK")
                val type = ProposedActionType.entries.firstOrNull { it.name == rawType }
                    ?: ProposedActionType.CREATE_TASK
                val subsArr = obj.optJSONArray("subtasks")
                val subs = if (subsArr != null) {
                    (0 until subsArr.length()).mapNotNull { idx -> subsArr.optString(idx).takeIf { it.isNotBlank() } }
                } else emptyList()

                actions.add(
                    ProposedAiAction(
                        id = "${System.currentTimeMillis()}_$i",
                        type = type,
                        title = obj.optString("title", "Focus Action").take(200),
                        subtitle = obj.optString("subtitle", "").take(300),
                        priority = obj.optString("priority", "MEDIUM"),
                        category = obj.optString("category", "Work").take(50),
                        durationMinutes = obj.optInt("durationMinutes", 30).coerceIn(5, 180),
                        dateKey = if (obj.has("dateKey") && !obj.isNull("dateKey")) obj.optString("dateKey") else null,
                        startMinute = if (obj.has("startMinute") && !obj.isNull("startMinute")) obj.optInt("startMinute").coerceIn(0, 1439) else null,
                        subtasks = subs,
                        targetTaskId = targetTaskId
                    )
                )
            }
        }
        return summary to actions
    }
}
