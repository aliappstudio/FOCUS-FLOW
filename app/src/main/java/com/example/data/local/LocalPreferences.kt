package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.PomodoroMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.focusFlowDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "focusflow_local_prefs"
)

data class PersistedTimerSnapshot(
    val mode: PomodoroMode = PomodoroMode.FOCUS,
    val running: Boolean = false,
    val remainingSeconds: Int = 25 * 60,
    val targetEndEpochMillis: Long = 0L,
    val completedFocusInCycle: Int = 0,
    val linkedTaskId: String? = null,
    val linkedTaskTitle: String? = null
)

class LocalPreferences(private val context: Context) {
    private object Keys {
        val TIMER_MODE = stringPreferencesKey("timer_mode")
        val TIMER_RUNNING = booleanPreferencesKey("timer_running")
        val TIMER_REMAINING_SECONDS = intPreferencesKey("timer_remaining_seconds")
        val TIMER_TARGET_END_MS = longPreferencesKey("timer_target_end_ms")
        val TIMER_CYCLE_COUNT = intPreferencesKey("timer_cycle_count")
        val TIMER_TASK_ID = stringPreferencesKey("timer_task_id")
        val TIMER_TASK_TITLE = stringPreferencesKey("timer_task_title")
    }

    val timerSnapshot: Flow<PersistedTimerSnapshot> = context.focusFlowDataStore.data.map { prefs ->
        val rawMode = prefs[Keys.TIMER_MODE]
        val mode = PomodoroMode.entries.firstOrNull { it.name == rawMode } ?: PomodoroMode.FOCUS
        PersistedTimerSnapshot(
            mode = mode,
            running = prefs[Keys.TIMER_RUNNING] ?: false,
            remainingSeconds = prefs[Keys.TIMER_REMAINING_SECONDS] ?: (25 * 60),
            targetEndEpochMillis = prefs[Keys.TIMER_TARGET_END_MS] ?: 0L,
            completedFocusInCycle = prefs[Keys.TIMER_CYCLE_COUNT] ?: 0,
            linkedTaskId = prefs[Keys.TIMER_TASK_ID]?.takeIf { it.isNotBlank() },
            linkedTaskTitle = prefs[Keys.TIMER_TASK_TITLE]?.takeIf { it.isNotBlank() }
        )
    }

    suspend fun saveTimerSnapshot(snapshot: PersistedTimerSnapshot) {
        context.focusFlowDataStore.edit { prefs ->
            prefs[Keys.TIMER_MODE] = snapshot.mode.name
            prefs[Keys.TIMER_RUNNING] = snapshot.running
            prefs[Keys.TIMER_REMAINING_SECONDS] = snapshot.remainingSeconds
            prefs[Keys.TIMER_TARGET_END_MS] = snapshot.targetEndEpochMillis
            prefs[Keys.TIMER_CYCLE_COUNT] = snapshot.completedFocusInCycle
            if (snapshot.linkedTaskId != null) {
                prefs[Keys.TIMER_TASK_ID] = snapshot.linkedTaskId
            } else {
                prefs.remove(Keys.TIMER_TASK_ID)
            }
            if (snapshot.linkedTaskTitle != null) {
                prefs[Keys.TIMER_TASK_TITLE] = snapshot.linkedTaskTitle
            } else {
                prefs.remove(Keys.TIMER_TASK_TITLE)
            }
        }
    }
}
