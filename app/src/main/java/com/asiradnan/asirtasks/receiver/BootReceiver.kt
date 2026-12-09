package com.asiradnan.asirtasks.receiver

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.asiradnan.asirtasks.AsirTasksApplication
import com.asiradnan.asirtasks.util.AlarmScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val isExactAlarmPermissionChange = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED

        val shouldReschedule = action == Intent.ACTION_BOOT_COMPLETED ||
                action == Intent.ACTION_MY_PACKAGE_REPLACED ||
                action == Intent.ACTION_TIME_CHANGED ||
                action == Intent.ACTION_TIMEZONE_CHANGED ||
                isExactAlarmPermissionChange

        if (!shouldReschedule) return

        val pendingResult = goAsync()
        val app = context.applicationContext as AsirTasksApplication
        val taskDao = app.container.taskDao
        val alarmScheduler = AlarmScheduler(context)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val tasks = taskDao.getAllTasksSync()
                tasks.forEach { task ->
                    if (!task.isCompleted && !task.isDeleted && task.date != null && task.time != null) {
                        alarmScheduler.scheduleTaskNotification(task)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
