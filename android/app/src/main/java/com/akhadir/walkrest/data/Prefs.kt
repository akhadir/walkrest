package com.akhadir.walkrest.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.akhadir.walkrest.notify.TimerService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "walkrest_prefs")

data class TimerPrefs(
    val durationMinutes: Int = 5,
    val hourlyReminderEnabled: Boolean = false,
    val hourlyReminderEnabledAt: Long = 0L
)

data class ActiveTimer(
    val phase: String? = null,
    val phaseState: String = "IDLE",
    val startedAt: Long = 0L,
    val targetEnd: Long = 0L,
    val durationMinutes: Int = 5,
    val currentRunLogId: Long = -1L,
    val overtimeAlerted: Boolean = false
) {
    fun isActive(): Boolean = phaseState == "WALK_RUNNING" || phaseState == "REST_RUNNING" || phaseState == "WALK_DONE" || phaseState == "REST_DONE"
    fun isRunning(): Boolean = phaseState == "WALK_RUNNING" || phaseState == "REST_RUNNING"
    fun isDone(): Boolean = phaseState == "WALK_DONE" || phaseState == "REST_DONE"
}

class Prefs(private val context: Context) {
    private object Keys {
        val DURATION = intPreferencesKey(TimerService.EXTRA_DURATION_MIN)
        val REMINDER_ENABLED = booleanPreferencesKey("hourly_reminder_enabled")
        val REMINDER_ENABLED_AT = longPreferencesKey("hourly_reminder_enabled_at")
        val ACTIVE_PHASE = stringPreferencesKey("active_phase")
        val ACTIVE_PHASE_STATE = stringPreferencesKey("active_phase_state")
        val ACTIVE_STARTED_AT = longPreferencesKey("active_started_at")
        val ACTIVE_TARGET_END = longPreferencesKey("active_target_end")
        val ACTIVE_DURATION = intPreferencesKey("active_duration_minutes")
        val ACTIVE_RUN_ID = longPreferencesKey("active_run_log_id")
        val ACTIVE_OVERTIME_ALERTED = booleanPreferencesKey("active_overtime_alerted")
    }

    val timerPrefs: Flow<TimerPrefs> = context.dataStore.data.map { p ->
        TimerPrefs(
            durationMinutes = p[Keys.DURATION] ?: 5,
            hourlyReminderEnabled = p[Keys.REMINDER_ENABLED] ?: false,
            hourlyReminderEnabledAt = p[Keys.REMINDER_ENABLED_AT] ?: 0L
        )
    }

    val activeTimer: Flow<ActiveTimer> = context.dataStore.data.map { p ->
        ActiveTimer(
            phase = p[Keys.ACTIVE_PHASE],
            phaseState = p[Keys.ACTIVE_PHASE_STATE] ?: "IDLE",
            startedAt = p[Keys.ACTIVE_STARTED_AT] ?: 0L,
            targetEnd = p[Keys.ACTIVE_TARGET_END] ?: 0L,
            durationMinutes = p[Keys.ACTIVE_DURATION] ?: (p[Keys.DURATION] ?: 5),
            currentRunLogId = p[Keys.ACTIVE_RUN_ID] ?: -1L,
            overtimeAlerted = p[Keys.ACTIVE_OVERTIME_ALERTED] ?: false
        )
    }

    suspend fun setDuration(minutes: Int) {
        context.dataStore.edit { it[Keys.DURATION] = minutes }
    }

    suspend fun setHourlyReminder(enabled: Boolean, enabledAt: Long) {
        context.dataStore.edit {
            it[Keys.REMINDER_ENABLED] = enabled
            it[Keys.REMINDER_ENABLED_AT] = enabledAt
        }
    }

    suspend fun setActiveTimer(active: ActiveTimer) {
        context.dataStore.edit {
            val phase = active.phase
            if (phase == null) it.remove(Keys.ACTIVE_PHASE) else it[Keys.ACTIVE_PHASE] = phase
            it[Keys.ACTIVE_PHASE_STATE] = active.phaseState
            it[Keys.ACTIVE_STARTED_AT] = active.startedAt
            it[Keys.ACTIVE_TARGET_END] = active.targetEnd
            it[Keys.ACTIVE_DURATION] = active.durationMinutes
            it[Keys.ACTIVE_RUN_ID] = active.currentRunLogId
            it[Keys.ACTIVE_OVERTIME_ALERTED] = active.overtimeAlerted
        }
    }

    suspend fun clearActiveTimer(defaultDuration: Int) {
        context.dataStore.edit {
            it.remove(Keys.ACTIVE_PHASE)
            it[Keys.ACTIVE_PHASE_STATE] = "IDLE"
            it[Keys.ACTIVE_STARTED_AT] = 0L
            it[Keys.ACTIVE_TARGET_END] = 0L
            it[Keys.ACTIVE_DURATION] = defaultDuration
            it[Keys.ACTIVE_RUN_ID] = -1L
            it[Keys.ACTIVE_OVERTIME_ALERTED] = false
        }
    }

    suspend fun setOvertimeAlerted(alerted: Boolean) {
        context.dataStore.edit { it[Keys.ACTIVE_OVERTIME_ALERTED] = alerted }
    }
}
