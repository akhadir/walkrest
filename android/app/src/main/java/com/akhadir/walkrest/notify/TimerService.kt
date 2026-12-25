package com.akhadir.walkrest.notify

import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.akhadir.walkrest.core.TimerLogic
import com.akhadir.walkrest.data.ActiveTimer
import com.akhadir.walkrest.data.AppDatabase
import com.akhadir.walkrest.data.Prefs
import com.akhadir.walkrest.data.RunEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.max

class TimerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private var ringtone: Ringtone? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var ticking = false
    private var alarmLooping = false

    private val tickRunnable = object : Runnable {
        override fun run() {
            scope.launch { tick() }
        }
    }

    private val alarmLoopRunnable = object : Runnable {
        override fun run() {
            val rr = ringtone ?: return
            if (!alarmLooping) return
            if (!rr.isPlaying()) {
                try { rr.play() } catch (_: Exception) {}
            }
            handler.postDelayed(this, 3000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        Notifier.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val durationExtra = intent?.getIntExtra(EXTRA_DURATION_MIN, -1) ?: -1
        ensureForegroundPlaceholder()
        scope.launch {
            when (action) {
                ACTION_START, ACTION_REFRESH -> handleStart()
                ACTION_START_WALK -> handleStartPhase("walk", durationExtra.takeIf { it > 0 })
                ACTION_START_REST -> handleStartPhase("rest", durationExtra.takeIf { it > 0 })
                ACTION_END_CYCLE -> handleEndCycle()
                ACTION_SKIP_REST -> handleStartPhase("walk", durationExtra.takeIf { it > 0 })
                ACTION_RESET_WALK -> handleResetWalk()
                ACTION_STOP_ALARM -> handleStopAlarm()
                else -> handleStart()
            }
        }
        return START_STICKY
    }

    private fun ensureForegroundPlaceholder() {
        val notif = Notifier.buildTimerNotification(
            this, "Walk & Rest", "Updating timer…", ongoing = true
        )
        startForeground(Notifier.TIMER_NOTIFICATION_ID, notif)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private suspend fun handleStart() {
        refreshNotification()
    }

    private suspend fun handleStartPhase(phase: String, durationMinOverride: Int?) {
        val prefs = Prefs(applicationContext)
        val dao = AppDatabase.get(applicationContext).runDao()
        val tp = prefs.timerPrefs.first()
        val active = prefs.activeTimer.first()

        val duration = durationMinOverride ?: active.durationMinutes.takeIf { it > 0 } ?: tp.durationMinutes
        if (durationMinOverride != null) {
            prefs.setDuration(durationMinOverride)
        }

        val now = System.currentTimeMillis()
        stopAlarmInternal()

        // if there is a running/active previous run, finalize it
        if (active.isActive() && active.startedAt > 0L) {
            // keep log record as-is (it was inserted at start); no extra insert
        }

        // For start walk/rest we create a run log and set active timer
        val targetEnd = now + duration * 60_000L
        val runId = if (phase == "walk") {
            dao.insert(
                RunEntity(
                    startedAt = now,
                    durationMs = duration * 60_000L,
                    phase = "walk",
                    dateKey = TimerLogic.dateKey(now)
                )
            )
        } else {
            // rest runs not logged as counted walk; store with phase rest (no count impact)
            dao.insert(
                RunEntity(
                    startedAt = now,
                    durationMs = duration * 60_000L,
                    phase = "rest",
                    dateKey = TimerLogic.dateKey(now)
                )
            )
        }

        val phaseState = if (phase == "walk") "WALK_RUNNING" else "REST_RUNNING"
        prefs.setActiveTimer(
            ActiveTimer(
                phase = phase,
                phaseState = phaseState,
                startedAt = now,
                targetEnd = targetEnd,
                durationMinutes = duration,
                currentRunLogId = runId,
                overtimeAlerted = false
            )
        )
        refreshNotification()
    }

    private suspend fun handleEndCycle() {
        val prefs = Prefs(applicationContext)
        val tp = prefs.timerPrefs.first()
        stopAlarmInternal()
        stopTicking()
        prefs.clearActiveTimer(tp.durationMinutes)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private suspend fun handleResetWalk() {
        val prefs = Prefs(applicationContext)
        val active = prefs.activeTimer.first()
        stopAlarmInternal()
        val now = System.currentTimeMillis()
        if (active.phase == "walk" && active.isActive()) {
            val targetEnd = now + active.durationMinutes * 60_000L
            prefs.setActiveTimer(
                active.copy(
                    phase = "walk",
                    phaseState = "WALK_RUNNING",
                    startedAt = now,
                    targetEnd = targetEnd,
                    overtimeAlerted = false
                )
            )
            refreshNotification()
        } else {
            // just clear alarm state and refresh
            refreshNotification()
        }
    }

    private suspend fun handleStopAlarm() {
        val prefs = Prefs(applicationContext)
        val active = prefs.activeTimer.first()
        stopAlarmInternal()
        if (!active.isActive()) {
            val tp = prefs.timerPrefs.first()
            prefs.clearActiveTimer(tp.durationMinutes)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        // keep phase in done state but mark alerted and stop sound; user can still end/next
        prefs.setOvertimeAlerted(true)
        refreshNotification()
    }

    private suspend fun refreshNotification() {
        val prefs = Prefs(applicationContext)
        val active = prefs.activeTimer.first()
        if (!active.isActive()) {
            stopTicking()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        ensureForeground(active)
        if (active.isRunning()) startTicking() else stopTicking()
    }

    private fun ensureForeground(active: ActiveTimer) {
        val now = System.currentTimeMillis()
        val remaining = active.targetEnd - now
        val overtime = remaining <= 0L
        val abs = kotlin.math.abs(remaining)
        val mm = (abs / 60_000L).toInt()
        val ss = ((abs % 60_000L) / 1000L).toInt()
        val time = "%02d:%02d".format(mm, ss)

        val phaseLabel = if (active.phase == "rest") "Rest" else "Walk"
        val title: String
        val text: String
        val actions = mutableListOf<NotificationCompat.Action>()

        when (active.phaseState) {
            "WALK_RUNNING", "REST_RUNNING" -> {
                title = "$phaseLabel timer"
                text = if (overtime) {
                    "Time is up · +$time overtime"
                } else {
                    "$time remaining"
                }
                actions.add(
                    NotificationCompat.Action(
                        0, "End cycle", Notifier.serviceAction(this, ACTION_END_CYCLE)
                    )
                )
                if (active.phase == "walk") {
                    actions.add(
                        NotificationCompat.Action(
                            0, "Reset walk", Notifier.serviceAction(this, ACTION_RESET_WALK)
                        )
                    )
                }
            }
            "WALK_DONE" -> {
                title = "Walk complete"
                text = "Walk finished $time ago. Start rest or end cycle."
                actions.add(NotificationCompat.Action(0, "Start rest", Notifier.serviceAction(this, ACTION_START_REST)))
                actions.add(NotificationCompat.Action(0, "End cycle", Notifier.serviceAction(this, ACTION_END_CYCLE)))
                actions.add(NotificationCompat.Action(0, "Stop alarm", Notifier.serviceAction(this, ACTION_STOP_ALARM)))
            }
            "REST_DONE" -> {
                title = "Rest complete"
                text = "Rest finished $time ago. Start walk or end cycle."
                actions.add(NotificationCompat.Action(0, "Start walk", Notifier.serviceAction(this, ACTION_START_WALK)))
                actions.add(NotificationCompat.Action(0, "End cycle", Notifier.serviceAction(this, ACTION_END_CYCLE)))
                actions.add(NotificationCompat.Action(0, "Stop alarm", Notifier.serviceAction(this, ACTION_STOP_ALARM)))
            }
            else -> {
                title = "Walk & Rest"
                text = "Timer ready"
            }
        }

        val notif = Notifier.buildTimerNotification(this, title, text, ongoing = true, actions = actions)
        startForeground(Notifier.TIMER_NOTIFICATION_ID, notif)
    }

    private fun startTicking() {
        if (ticking) return
        ticking = true
        handler.removeCallbacks(tickRunnable)
        handler.post(tickRunnable)
    }

    private fun stopTicking() {
        ticking = false
        handler.removeCallbacks(tickRunnable)
    }

    private suspend fun tick() {
        val prefs = Prefs(applicationContext)
        val active = prefs.activeTimer.first()
        if (!active.isActive()) {
            stopTicking()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        val now = System.currentTimeMillis()
        if (active.isRunning()) {
            val remaining = active.targetEnd - now
            if (remaining <= 0L && !active.overtimeAlerted) {
                // transition to done state + alarm
                val doneState = if (active.phase == "walk") "WALK_DONE" else "REST_DONE"
                val updated = active.copy(phaseState = doneState, overtimeAlerted = true)
                prefs.setActiveTimer(updated)
                startAlarmSound()
                val phaseLabel = if (active.phase == "walk") "Walk" else "Rest"
                Notifier.showAlarmNotification(
                    this,
                    "$phaseLabel time is up",
                    "Your $phaseLabel timer finished. Open Walk & Rest to continue."
                )
                ensureForeground(updated)
                stopTicking()
                return
            }
            // update ticking notification
            ensureForeground(active)
            if (ticking) {
                handler.removeCallbacks(tickRunnable)
                handler.postDelayed(tickRunnable, 1000L)
            }
        } else {
            // done state: keep notification but no ticking
            ensureForeground(active)
            stopTicking()
        }
    }

    private fun startAlarmSound() {
        try {
            stopAlarmInternal()
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val r = RingtoneManager.getRingtone(applicationContext, uri) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                r.isLooping = true
            }
            r.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            ringtone = r
            r.play()
            acquireWakeLock()
            alarmLooping = true
            handler.removeCallbacks(alarmLoopRunnable)
            handler.postDelayed(alarmLoopRunnable, 3000L)
        } catch (_: Exception) {
        }
    }

    private fun stopAlarmInternal() {
        alarmLooping = false
        handler.removeCallbacks(alarmLoopRunnable)
        try { ringtone?.stop() } catch (_: Exception) {}
        ringtone = null
        releaseWakeLock()
        Notifier.cancelAlarmNotification(this)
    }

    private fun acquireWakeLock() {
        val held = wakeLock?.isHeld == true
        if (held) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "walkrest:alarm")
        wl.acquire(10 * 60 * 1000L)
        wakeLock = wl
    }

    private fun releaseWakeLock() {
        try {
            val wl = wakeLock
            if (wl?.isHeld == true) wl.release()
        } catch (_: Exception) {
        }
        wakeLock = null
    }

    override fun onDestroy() {
        stopTicking()
        stopAlarmInternal()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.akhadir.walkrest.action.START"
        const val ACTION_REFRESH = "com.akhadir.walkrest.action.REFRESH"
        const val ACTION_START_WALK = "com.akhadir.walkrest.action.START_WALK"
        const val ACTION_START_REST = "com.akhadir.walkrest.action.START_REST"
        const val ACTION_END_CYCLE = "com.akhadir.walkrest.action.END_CYCLE"
        const val ACTION_SKIP_REST = "com.akhadir.walkrest.action.SKIP_REST"
        const val ACTION_RESET_WALK = "com.akhadir.walkrest.action.RESET_WALK"
        const val ACTION_STOP_ALARM = "com.akhadir.walkrest.action.STOP_ALARM"
        const val EXTRA_DURATION_MIN = "duration_minutes"

        fun start(context: Context) {
            val intent = Intent(context, TimerService::class.java).apply {
                action = ACTION_START
            }
            context.startForegroundService(intent)
        }

        fun sendAction(context: Context, action: String, durationMinutes: Int? = null) {
            val intent = Intent(context, TimerService::class.java).apply {
                this.action = action
                if (durationMinutes != null) putExtra(EXTRA_DURATION_MIN, durationMinutes)
            }
            context.startForegroundService(intent)
        }
    }
}
