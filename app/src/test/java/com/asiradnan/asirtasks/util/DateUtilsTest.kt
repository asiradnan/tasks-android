package com.asiradnan.asirtasks.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class DateUtilsTest {

    private val utc = ZoneOffset.UTC

    // 2026-12-09 14:00:00 UTC
    private val fixedNow = LocalDate.of(2026, 12, 9)
        .atTime(14, 0)
        .toInstant(utc)
        .toEpochMilli()

    @Test
    fun getHourAndMinuteFromMillis_extractsExactValuesWithoutDstDrift() {
        assertEquals(0, 0L.getHourFromMillis())
        assertEquals(0, 0L.getMinuteFromMillis())

        val twoThirtyAm = (2 * 3600L + 30 * 60L) * 1000L
        assertEquals(2, twoThirtyAm.getHourFromMillis())
        assertEquals(30, twoThirtyAm.getMinuteFromMillis())

        val elevenFiftyNinePm = (23 * 3600L + 59 * 60L) * 1000L
        assertEquals(23, elevenFiftyNinePm.getHourFromMillis())
        assertEquals(59, elevenFiftyNinePm.getMinuteFromMillis())
    }

    @Test
    fun getHourAndMinuteFromMillis_clampsNegativeSafely() {
        assertEquals(0, (-5000L).getHourFromMillis())
        assertEquals(0, (-5000L).getMinuteFromMillis())
    }

    @Test
    fun toFormattedTime_respects24HourAnd12HourPreference() {
        val fourOhFivePm = (16 * 3600L + 5 * 60L) * 1000L
        assertEquals("16:05", fourOhFivePm.toFormattedTime(is24Hour = true))
        assertTrue(fourOhFivePm.toFormattedTime(is24Hour = false).contains("4:05"))
    }

    @Test
    fun isTaskOverdue_andClassifyTaskSection_handlesAllCasesAccurately() {
        val yesterday = LocalDate.of(2026, 12, 8).atStartOfDay(utc).toInstant().toEpochMilli()
        val today = LocalDate.of(2026, 12, 9).atStartOfDay(utc).toInstant().toEpochMilli()
        val tomorrow = LocalDate.of(2026, 12, 10).atStartOfDay(utc).toInstant().toEpochMilli()
        val nextWeek = LocalDate.of(2026, 12, 16).atStartOfDay(utc).toInstant().toEpochMilli()

        val pastTimeToday = (10 * 3600L) * 1000L // 10:00 < 14:00
        val futureTimeToday = (18 * 3600L) * 1000L // 18:00 > 14:00

        // Yesterday -> Overdue
        assertTrue(isTaskOverdue(yesterday, null, fixedNow, utc))
        assertEquals(TaskSection.OVERDUE, classifyTaskSection(yesterday, null, fixedNow, utc))

        // Today with earlier start time -> stays in TODAY (not prematurely Overdue)
        assertFalse(isTaskOverdue(today, pastTimeToday, fixedNow, utc))
        assertEquals(TaskSection.TODAY, classifyTaskSection(today, pastTimeToday, fixedNow, utc))

        // Today date-only -> NOT overdue, stays in TODAY
        assertFalse(isTaskOverdue(today, null, fixedNow, utc))
        assertEquals(TaskSection.TODAY, classifyTaskSection(today, null, fixedNow, utc))

        // Today future time -> TODAY
        assertFalse(isTaskOverdue(today, futureTimeToday, fixedNow, utc))
        assertEquals(TaskSection.TODAY, classifyTaskSection(today, futureTimeToday, fixedNow, utc))

        // Tomorrow & Upcoming & No Date
        assertEquals(TaskSection.TOMORROW, classifyTaskSection(tomorrow, null, fixedNow, utc))
        assertEquals(TaskSection.UPCOMING, classifyTaskSection(nextWeek, null, fixedNow, utc))
        assertEquals(TaskSection.NO_DATE, classifyTaskSection(null, null, fixedNow, utc))
    }
}
