package com.asiradnan.asirtasks.util

import com.asiradnan.asirtasks.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class AlarmSchedulerTest {

    private val utc = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 9).atStartOfDay(utc).toInstant().toEpochMilli()
    private val now = LocalDate.of(2026, 12, 9).atTime(12, 0).toInstant(utc).toEpochMilli()
    private val pastTime = (9 * 3600L) * 1000L
    private val futureTime = (15 * 3600L + 30 * 60L) * 1000L

    @Test
    fun computeTriggerTimeMillis_returnsExactFutureInstantForValidActiveTask() {
        val task = Task(uuid = "1", name = "Meeting", date = today, time = futureTime)
        val expected = LocalDate.of(2026, 12, 9).atTime(15, 30).toInstant(utc).toEpochMilli()
        assertEquals(expected, AlarmScheduler.computeTriggerTimeMillis(task, now, utc))
    }

    @Test
    fun computeTriggerTimeMillis_returnsNullForPastCompletedDeletedOrIncompleteSchedule() {
        val pastTask = Task(uuid = "1", name = "Past", date = today, time = pastTime)
        val completedTask =
            Task(uuid = "2", name = "Done", date = today, time = futureTime, isCompleted = true)
        val deletedTask =
            Task(uuid = "3", name = "Del", date = today, time = futureTime, isDeleted = true)
        val dateOnlyTask = Task(uuid = "4", name = "DateOnly", date = today, time = null)
        val timeOnlyTask = Task(uuid = "5", name = "TimeOnly", date = null, time = futureTime)

        assertNull(AlarmScheduler.computeTriggerTimeMillis(pastTask, now, utc))
        assertNull(AlarmScheduler.computeTriggerTimeMillis(completedTask, now, utc))
        assertNull(AlarmScheduler.computeTriggerTimeMillis(deletedTask, now, utc))
        assertNull(AlarmScheduler.computeTriggerTimeMillis(dateOnlyTask, now, utc))
        assertNull(AlarmScheduler.computeTriggerTimeMillis(timeOnlyTask, now, utc))
    }
}
