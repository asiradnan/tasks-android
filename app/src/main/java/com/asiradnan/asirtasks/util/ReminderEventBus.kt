package com.asiradnan.asirtasks.util

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class ForegroundReminderEvent(
    val taskUuid: String,
    val taskName: String,
    val taskTimeMillis: Long?
)

/**
 * In-process event bus so due task reminders arriving while the app is open
 * surface immediately as an in-app banner instead of being silently dropped.
 */
object ReminderEventBus {
    private val _events = MutableSharedFlow<ForegroundReminderEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<ForegroundReminderEvent> = _events.asSharedFlow()

    fun emit(event: ForegroundReminderEvent) {
        _events.tryEmit(event)
    }
}
