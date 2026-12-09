package com.asiradnan.asirtasks.receiver

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import com.asiradnan.asirtasks.AsirTasksApplication
import com.asiradnan.asirtasks.MainActivity
import com.asiradnan.asirtasks.R
import com.asiradnan.asirtasks.util.ForegroundReminderEvent
import com.asiradnan.asirtasks.util.ReminderEventBus
import com.asiradnan.asirtasks.util.toFormattedTime

class TaskAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskName = intent.getStringExtra(EXTRA_TASK_NAME) ?: "Task Reminder"
        val taskId = intent.getStringExtra(EXTRA_TASK_UUID) ?: return
        val taskTime =
            if (intent.hasExtra(EXTRA_TASK_TIME)) intent.getLongExtra(
                EXTRA_TASK_TIME,
                -1L
            ) else null
        val validTaskTime = taskTime?.takeIf { it >= 0L }

        if (AsirTasksApplication.isAppInForeground) {
            ReminderEventBus.emit(
                ForegroundReminderEvent(
                    taskUuid = taskId,
                    taskName = taskName,
                    taskTimeMillis = validTaskTime
                )
            )
            return
        }

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val mainActivityIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_TASK_UUID, taskId)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            taskId.hashCode(),
            mainActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val markDoneIntent = Intent(context, TaskNotificationActionReceiver::class.java).apply {
            action = TaskNotificationActionReceiver.ACTION_MARK_DONE
            putExtra(EXTRA_TASK_UUID, taskId)
            putExtra(EXTRA_TASK_NAME, taskName)
        }
        val markDonePendingIntent = PendingIntent.getBroadcast(
            context,
            (taskId.hashCode() * 31) + 1,
            markDoneIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, TaskNotificationActionReceiver::class.java).apply {
            action = TaskNotificationActionReceiver.ACTION_SNOOZE_15M
            putExtra(EXTRA_TASK_UUID, taskId)
            putExtra(EXTRA_TASK_NAME, taskName)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            (taskId.hashCode() * 31) + 2,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val is24Hour = DateFormat.is24HourFormat(context)
        val contentText = if (validTaskTime != null) {
            "Due at ${validTaskTime.toFormattedTime(is24Hour = is24Hour)}"
        } else {
            "Task is due now."
        }

        val notification = NotificationCompat.Builder(context, "TASK_REMINDERS")
            .setSmallIcon(R.drawable.checklist)
            .setContentTitle(taskName)
            .setContentText(contentText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "Mark done", markDonePendingIntent)
            .addAction(0, "Snooze 15m", snoozePendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(taskId.hashCode(), notification)
    }

    companion object {
        const val EXTRA_TASK_UUID = "TASK_UUID"
        const val EXTRA_TASK_NAME = "TASK_NAME"
        const val EXTRA_TASK_TIME = "TASK_TIME"
    }
}
