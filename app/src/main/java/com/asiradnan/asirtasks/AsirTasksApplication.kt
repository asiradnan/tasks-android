package com.asiradnan.asirtasks

import android.app.Activity
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Bundle
import com.asiradnan.asirtasks.data.AppContainer
import com.asiradnan.asirtasks.data.AppDataContainer
import com.asiradnan.asirtasks.worker.SyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch


class AsirTasksApplication : Application(), Application.ActivityLifecycleCallbacks {
    lateinit var container: AppContainer

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastForegroundSyncMs: Long = 0L

    companion object {
        private const val FOREGROUND_SYNC_COOLDOWN_MS = 30_000L

        var isAppInForeground = false
            private set
    }

    private var activityReferences = 0
    private var isActivityChangingConfigurations = false

    override fun onCreate() {
        super.onCreate()
        container = AppDataContainer(this)
        registerActivityLifecycleCallbacks(this)

        createNotificationChannel()
        SyncScheduler.schedulePeriodicSync(this)
    }

    private fun createNotificationChannel() {
        val name = "Task Reminders"
        val descriptionText = "Notifications for due tasks"
        val importance = NotificationManager.IMPORTANCE_HIGH
        val channel = NotificationChannel("TASK_REMINDERS", name, importance).apply {
            description = descriptionText
        }
        val notificationManager: NotificationManager =
            getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannel(channel)
    }

    override fun onActivityStarted(activity: Activity) {
        if (++activityReferences == 1 && !isActivityChangingConfigurations) {
            isAppInForeground = true
            val now = System.currentTimeMillis()
            if (now - lastForegroundSyncMs >= FOREGROUND_SYNC_COOLDOWN_MS) {
                lastForegroundSyncMs = now
                appScope.launch {
                    if (container.connectivityObserver.isCurrentlyConnected()) {
                        container.tasksRepository.refreshTasksFromServer(isUserInitiated = false)
                    }
                }
            }
        }
    }

    override fun onActivityStopped(activity: Activity) {
        isActivityChangingConfigurations = activity.isChangingConfigurations
        if (--activityReferences == 0 && !isActivityChangingConfigurations) {
            isAppInForeground = false
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityResumed(activity: Activity) {}
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}
}
