package com.asiradnan.asirtasks.receiver

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.asiradnan.asirtasks.AsirTasksApplication
import com.asiradnan.asirtasks.util.AlarmScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Handles inline notification actions ("Mark done" and "Snooze 15m") directly from the notification shade.
 */
class TaskNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(TaskAlarmReceiver.EXTRA_TASK_UUID) ?: return
        val taskName = intent.getStringExtra(TaskAlarmReceiver.EXTRA_TASK_NAME) ?: "Task Reminder"
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        when (intent.action) {
            ACTION_MARK_DONE -> {
                notificationManager.cancel(taskId.hashCode())
                val pendingResult = goAsync()
                val app = context.applicationContext as AsirTasksApplication
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        app.container.tasksRepository.markTaskCompletedById(taskId)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            ACTION_SNOOZE_15M -> {
                notificationManager.cancel(taskId.hashCode())
                AlarmScheduler(context).scheduleSnoozeNotification(
                    taskUuid = taskId,
                    taskName = taskName,
                    delayMinutes = 15L
                )
            }
        }
    }

    companion object {
        const val ACTION_MARK_DONE = "com.asiradnan.asirtasks.ACTION_MARK_DONE"
        const val ACTION_SNOOZE_15M = "com.asiradnan.asirtasks.ACTION_SNOOZE_15M"
    }
}
