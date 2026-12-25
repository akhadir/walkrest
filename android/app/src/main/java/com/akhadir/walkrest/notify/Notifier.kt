package com.akhadir.walkrest.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.akhadir.walkrest.MainActivity
import com.akhadir.walkrest.R

object Notifier {
    const val TIMER_CHANNEL_ID = "walkrest_timer"
    const val ALARM_CHANNEL_ID = "walkrest_alarm"
    const val REMINDER_CHANNEL_ID = "walkrest_hourly_reminder"

    const val TIMER_NOTIFICATION_ID = 1001
    const val ALARM_NOTIFICATION_ID = 1002
    const val REMINDER_NOTIFICATION_ID = 2001

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val timer = NotificationChannel(
            TIMER_CHANNEL_ID,
            "Walk & Rest timer",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Ongoing ticking timer notification"
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val alarmAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val alarm = NotificationChannel(
            ALARM_CHANNEL_ID,
            "Timer alarm",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alarm when walk/rest time is up"
            enableVibration(true)
            setSound(alarmSound, alarmAttrs)
        }

        val reminder = NotificationChannel(
            REMINDER_CHANNEL_ID,
            "Hourly walk reminder",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Hourly reminder to walk"
            enableVibration(true)
            setSound(alarmSound, alarmAttrs)
        }

        nm.createNotificationChannels(listOf(timer, alarm, reminder))
    }

    private fun openAppPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun serviceAction(context: Context, action: String): PendingIntent {
        val intent = Intent(context, TimerService::class.java).apply { this.action = action }
        return PendingIntent.getService(
            context, action.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun buildTimerNotification(
        context: Context,
        title: String,
        text: String,
        ongoing: Boolean,
        actions: List<NotificationCompat.Action> = emptyList()
    ): Notification {
        val builder = NotificationCompat.Builder(context, TIMER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppPendingIntent(context))
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        for (a in actions) builder.addAction(a)
        return builder.build()
    }

    fun showAlarmNotification(context: Context, title: String, text: String) {
        val stopAction = NotificationCompat.Action(
            0, "Stop alarm", serviceAction(context, TimerService.ACTION_STOP_ALARM)
        )
        val notif = NotificationCompat.Builder(context, ALARM_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppPendingIntent(context))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .addAction(stopAction)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(ALARM_NOTIFICATION_ID, notif)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted
        }
    }

    fun cancelAlarmNotification(context: Context) {
        NotificationManagerCompat.from(context).cancel(ALARM_NOTIFICATION_ID)
    }

    fun showReminderNotification(context: Context, title: String, text: String) {
        val notif = NotificationCompat.Builder(context, REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppPendingIntent(context))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(REMINDER_NOTIFICATION_ID, notif)
        } catch (_: SecurityException) {
        }
    }
}
