package com.asiradnan.asirtasks.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.asiradnan.asirtasks.data.Task
import com.asiradnan.asirtasks.receiver.TaskAlarmReceiver
import java.time.ZoneId

class AlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun scheduleTaskNotification(task: Task) {
        val triggerAtMillis = computeTriggerTimeMillis(task)
        if (triggerAtMillis == null) {
            // Always cancel any previously scheduled alarm (including when moved to the past).
            cancelTaskNotification(task)
            return
        }

        val intent = Intent(context, TaskAlarmReceiver::class.java).apply {
            putExtra(TaskAlarmReceiver.EXTRA_TASK_UUID, task.uuid)
            putExtra(TaskAlarmReceiver.EXTRA_TASK_NAME, task.name)
            task.time?.let { putExtra(TaskAlarmReceiver.EXTRA_TASK_TIME, it) }
        }

        scheduleBroadcast(task.uuid, intent, triggerAtMillis)
    }

    fun scheduleSnoozeNotification(
        taskUuid: String,
        taskName: String,
        delayMinutes: Long = 15L
    ) {
        val triggerAtMillis = System.currentTimeMillis() + delayMinutes * 60_000L
        val intent = Intent(context, TaskAlarmReceiver::class.java).apply {
            putExtra(TaskAlarmReceiver.EXTRA_TASK_UUID, taskUuid)
            putExtra(TaskAlarmReceiver.EXTRA_TASK_NAME, taskName)
        }
        scheduleBroadcast(taskUuid, intent, triggerAtMillis)
    }

    private fun scheduleBroadcast(taskUuid: String, intent: Intent, triggerAtMillis: Long) {
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            taskUuid.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
            Log.d("AlarmScheduler", "Scheduled alarm for $taskUuid at $triggerAtMillis")
        } catch (e: SecurityException) {
            Log.e("AlarmScheduler", "Exact alarm permission denied", e)
        }
    }

    fun cancelTaskNotification(task: Task) {
        cancelTaskNotificationById(task.uuid)
    }

    fun cancelTaskNotificationById(taskUuid: String) {
        val intent = Intent(context, TaskAlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            taskUuid.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
        Log.d("AlarmScheduler", "Cancelled alarm for $taskUuid")
    }

    companion object {
        /**
         * Pure helper returning the future epoch millis at which an alarm should fire,
         * or null if no alarm should be armed (missing date/time, completed, deleted, or past).
         */
        fun computeTriggerTimeMillis(
            task: Task,
            nowMillis: Long = System.currentTimeMillis(),
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Long? {
            if (task.date == null || task.time == null || task.isCompleted || task.isDeleted) {
                return null
            }
            val triggerAt = combineDateAndTimeMillis(task.date, task.time, zoneId)
            return if (triggerAt > nowMillis) triggerAt else null
        }
    }
}
