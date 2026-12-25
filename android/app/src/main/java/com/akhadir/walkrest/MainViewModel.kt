package com.akhadir.walkrest

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.akhadir.walkrest.data.ActiveTimer
import com.akhadir.walkrest.data.AppDatabase
import com.akhadir.walkrest.data.Prefs
import com.akhadir.walkrest.data.RunDao
import com.akhadir.walkrest.data.TimerPrefs
import com.akhadir.walkrest.notify.TimerService
import com.akhadir.walkrest.reminder.ReminderScheduler
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    private val db = AppDatabase.get(app)
    private val dao: RunDao = db.runDao()

    val timerPrefs: StateFlow<TimerPrefs> = prefs.timerPrefs.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        TimerPrefs()
    )

    val activeTimer: StateFlow<ActiveTimer> = prefs.activeTimer.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ActiveTimer()
    )

    val runs: StateFlow<List<RunUi>> = dao.observeAll().map { list ->
        list.map { RunUi(it.id, it.startedAt, it.durationMs, it.phase, it.dateKey) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setDurationMinutes(minutes: Int) {
        viewModelScope.launch { prefs.setDuration(minutes) }
    }

    fun toggleHourlyReminder(enabled: Boolean) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            prefs.setHourlyReminder(enabled, if (enabled) now else 0L)
            val ctx = getApplication<Application>()
            if (enabled) ReminderScheduler.enable(ctx, now) else ReminderScheduler.cancel(ctx)
        }
    }

    fun startWalk(durationMinutes: Int) {
        viewModelScope.launch { prefs.setDuration(durationMinutes) }
        val ctx = getApplication<Application>()
        TimerService.sendAction(ctx, TimerService.ACTION_START_WALK, durationMinutes)
    }

    fun startRest(durationMinutes: Int) {
        viewModelScope.launch { prefs.setDuration(durationMinutes) }
        val ctx = getApplication<Application>()
        TimerService.sendAction(ctx, TimerService.ACTION_START_REST, durationMinutes)
    }

    fun endCycle() {
        val ctx = getApplication<Application>()
        TimerService.sendAction(ctx, TimerService.ACTION_END_CYCLE)
    }

    fun skipRest() {
        val ctx = getApplication<Application>()
        TimerService.sendAction(ctx, TimerService.ACTION_SKIP_REST)
    }

    fun resetWalk() {
        val ctx = getApplication<Application>()
        TimerService.sendAction(ctx, TimerService.ACTION_RESET_WALK)
    }

    fun stopAlarm() {
        val ctx = getApplication<Application>()
        TimerService.sendAction(ctx, TimerService.ACTION_STOP_ALARM)
    }

    fun deleteRun(id: Long) {
        viewModelScope.launch { dao.deleteById(id) }
    }

    fun clearAllRuns() {
        viewModelScope.launch { dao.clearAll() }
    }

    fun refreshTickService() {
        val ctx = getApplication<Application>()
        if (activeTimer.value.isActive()) {
            TimerService.start(ctx)
        }
    }
}
