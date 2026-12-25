package com.akhadir.walkrest.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.akhadir.walkrest.core.TimerLogic
import com.akhadir.walkrest.data.Prefs
import com.akhadir.walkrest.notify.Notifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlin.math.max

class HourlyReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val prefs = Prefs(context.applicationContext)
                val tp = prefs.timerPrefs.first()
                if (tp.hourlyReminderEnabled) {
                    Notifier.ensureChannels(context.applicationContext)
                    Notifier.showReminderNotification(
                        context.applicationContext,
                        "Time to walk",
                        "It's been 1 hour since your last reminder. Take a short walk."
                    )
                    val now = System.currentTimeMillis()
                    val base = if (tp.hourlyReminderEnabledAt > 0L) tp.hourlyReminderEnabledAt else now
                    val next = TimerLogic.nextHourlyDue(base, now)
                    ReminderScheduler.scheduleNext(context.applicationContext, max(next, now + 5_000L))
                }
            } finally {
                pending.finish()
            }
        }
    }
}
