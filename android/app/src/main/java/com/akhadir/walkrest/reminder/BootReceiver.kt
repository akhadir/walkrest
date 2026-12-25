package com.akhadir.walkrest.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.akhadir.walkrest.core.TimerLogic
import com.akhadir.walkrest.data.Prefs
import com.akhadir.walkrest.notify.Notifier
import com.akhadir.walkrest.notify.TimerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.max

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val app = context.applicationContext
                val prefs = Prefs(app)
                val tp = prefs.timerPrefs.first()
                if (tp.hourlyReminderEnabled && tp.hourlyReminderEnabledAt > 0L) {
                    Notifier.ensureChannels(app)
                    val next = TimerLogic.nextHourlyDue(tp.hourlyReminderEnabledAt, System.currentTimeMillis())
                    ReminderScheduler.scheduleNext(app, max(next, System.currentTimeMillis() + 5_000L))
                }
                val active = prefs.activeTimer.first()
                if (active.isActive()) {
                    Notifier.ensureChannels(app)
                    TimerService.start(app)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
