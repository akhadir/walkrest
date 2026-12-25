package com.akhadir.walkrest.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.akhadir.walkrest.core.TimerLogic

object ReminderScheduler {
    const val ACTION_HOURLY = "com.akhadir.walkrest.action.HOURLY_REMINDER"
    private const val REQ_CODE = 3001

    fun scheduleNext(context: Context, triggerAtMillis: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(context)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (canExact) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    fun cancel(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pendingIntent(context))
    }

    fun enable(context: Context, enabledAtMillis: Long) {
        scheduleNext(context, enabledAtMillis + TimerLogic.HOUR_MS)
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, HourlyReminderReceiver::class.java).apply {
            action = ACTION_HOURLY
        }
        return PendingIntent.getBroadcast(
            context,
            REQ_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
