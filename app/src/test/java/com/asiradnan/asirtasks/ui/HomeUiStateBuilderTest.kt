package com.asiradnan.asirtasks.ui

import com.asiradnan.asirtasks.data.Task
import com.asiradnan.asirtasks.util.TaskSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class HomeUiStateBuilderTest {

    private val utc = ZoneOffset.UTC
    private val now = LocalDate.of(2026, 12, 9).atTime(12, 0).toInstant(utc).toEpochMilli()
    private val yesterday = LocalDate.of(2026, 12, 8).atStartOfDay(utc).toInstant().toEpochMilli()
    private val today = LocalDate.of(2026, 12, 9).atStartOfDay(utc).toInstant().toEpochMilli()
    private val tomorrow = LocalDate.of(2026, 12, 10).atStartOfDay(utc).toInstant().toEpochMilli()
    private val upcoming = LocalDate.of(2026, 12, 20).atStartOfDay(utc).toInstant().toEpochMilli()

    @Test
    fun buildHomeUiState_groupsSectionsInOrderAndSortsCompletedByMostRecent() {
        val tasks = listOf(
            Task(uuid = "1", name = "Overdue bill", date = yesterday, time = null),
            Task(uuid = "2", name = "Call mom", date = today, time = 16 * 3600_000L),
            Task(uuid = "3", name = "Workout", date = tomorrow, time = null),
            Task(uuid = "4", name = "Flight", date = upcoming, time = null),
            Task(uuid = "5", name = "Someday", date = null, time = null),
            Task(
                uuid = "6",
                name = "Older done",
                date = today,
                time = null,
                isCompleted = true,
                modificationTime = 100L
            ),
            Task(
                uuid = "7",
                name = "Newer done",
                date = yesterday,
                time = null,
                isCompleted = true,
                modificationTime = 500L
            )
        )

        val state =
            buildHomeUiState(allTasks = tasks, searchQuery = "", nowMillis = now, zoneId = utc)

        assertFalse(state.isLoading)
        assertEquals(7, state.totalTaskCount)
        assertEquals(5, state.activeTaskCount)
        assertEquals(
            listOf(
                TaskSection.OVERDUE,
                TaskSection.TODAY,
                TaskSection.TOMORROW,
                TaskSection.UPCOMING,
                TaskSection.NO_DATE
            ),
            state.sections.map { it.section }
        )
        assertEquals(listOf("7", "6"), state.completedTasks.map { it.uuid })
    }

    @Test
    fun buildHomeUiState_filtersCaseInsensitivelyBySearchQuery() {
        val tasks = listOf(
            Task(uuid = "1", name = "Buy Groceries", date = today, time = null),
            Task(uuid = "2", name = "Call Mom", date = today, time = null),
            Task(
                uuid = "3",
                name = "Grocery list check",
                date = null,
                time = null,
                isCompleted = true
            )
        )

        val state = buildHomeUiState(
            allTasks = tasks,
            searchQuery = "  grocer ",
            nowMillis = now,
            zoneId = utc
        )

        assertEquals(3, state.totalTaskCount)
        assertEquals(1, state.activeTaskCount)
        assertEquals("1", state.sections.single().tasks.single().uuid)
        assertEquals("3", state.completedTasks.single().uuid)
    }
}
