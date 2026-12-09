package com.asiradnan.asirtasks.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class TaskSection {
    OVERDUE,
    TODAY,
    TOMORROW,
    UPCOMING,
    NO_DATE
}

private val DATE_FORMATTER_WITH_YEAR: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.getDefault())
private val DATE_FORMATTER_SAME_YEAR: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
private val TIME_FORMATTER_12H: DateTimeFormatter =
    DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
private val TIME_FORMATTER_24H: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())

/**
 * Returns "Today", "Tomorrow", "Yesterday", or a clean formatted date using java.time.
 */
fun Long.toFormattedDate(
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
    alwaysIncludeYear: Boolean = false
): String {
    val taskDate = Instant.ofEpochMilli(this).atZone(zoneId).toLocalDate()
    val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()

    return when {
        taskDate == today -> "Today"
        taskDate == today.plusDays(1) -> "Tomorrow"
        taskDate == today.minusDays(1) -> "Yesterday"
        !alwaysIncludeYear && taskDate.year == today.year -> taskDate.format(
            DATE_FORMATTER_SAME_YEAR
        )

        else -> taskDate.format(DATE_FORMATTER_WITH_YEAR)
    }
}

fun Long.toFullDateString(zoneId: ZoneId = ZoneId.systemDefault()): String {
    val date = Instant.ofEpochMilli(this).atZone(zoneId).toLocalDate()
    return date.format(DATE_FORMATTER_WITH_YEAR)
}

/**
 * Formats time-since-midnight (ms) to a localized 12h or 24h string, DST-safe.
 */
fun Long.toFormattedTime(is24Hour: Boolean = false): String {
    val localTime = LocalTime.of(this.getHourFromMillis(), this.getMinuteFromMillis())
    return localTime.format(if (is24Hour) TIME_FORMATTER_24H else TIME_FORMATTER_12H)
}

/**
 * Extract hour of day (0..23) from milliseconds since midnight without DST distortion.
 */
fun Long.getHourFromMillis(): Int {
    val safeMillis = this.coerceAtLeast(0L)
    return ((safeMillis / 3_600_000L) % 24L).toInt()
}

/**
 * Extract minute (0..59) from milliseconds since midnight without DST distortion.
 */
fun Long.getMinuteFromMillis(): Int {
    val safeMillis = this.coerceAtLeast(0L)
    return ((safeMillis % 3_600_000L) / 60_000L).toInt()
}

fun Long.toTimeStr(
    is24Hour: Boolean = false,
    zoneId: ZoneId = ZoneId.systemDefault()
): String {
    val localTime = Instant.ofEpochMilli(this).atZone(zoneId).toLocalTime()
    return localTime.format(if (is24Hour) TIME_FORMATTER_24H else TIME_FORMATTER_12H)
}

fun Long.normalizeToMidnight(zoneId: ZoneId = ZoneId.systemDefault()): Long {
    val localDate = Instant.ofEpochMilli(this).atZone(zoneId).toLocalDate()
    return localDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
}

fun todayMidnightMillis(
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault()
): Long {
    val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
    return today.atStartOfDay(zoneId).toInstant().toEpochMilli()
}

fun tomorrowMidnightMillis(
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault()
): Long {
    val tomorrow = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate().plusDays(1)
    return tomorrow.atStartOfDay(zoneId).toInstant().toEpochMilli()
}

/**
 * Returns the next rounded hour as milliseconds since midnight (e.g. 11:20 -> 12:00).
 */
fun defaultNextHourMillis(
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault()
): Long {
    val nowTime = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalTime()
    val nextHour = (nowTime.hour + 1) % 24
    return nextHour * 3_600_000L
}

/**
 * Combines a local-midnight date millis and time-of-day offset millis into an exact epoch timestamp.
 */
fun combineDateAndTimeMillis(
    dateMillis: Long,
    timeOffsetMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault()
): Long {
    val localDate = Instant.ofEpochMilli(dateMillis).atZone(zoneId).toLocalDate()
    val localTime =
        LocalTime.of(timeOffsetMillis.getHourFromMillis(), timeOffsetMillis.getMinuteFromMillis())
    return localDate.atTime(localTime).atZone(zoneId).toInstant().toEpochMilli()
}

/**
 * Returns true if an active (incomplete) task's due date/time is in the past.
 * Date-only tasks are overdue once the calendar day has passed (strictly before today).
 * Date+time tasks are overdue once the exact scheduled minute has passed.
 */
fun isTaskOverdue(
    dateMillis: Long?,
    timeOffsetMillis: Long?,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault()
): Boolean {
    if (dateMillis == null) return false
    val taskDate = Instant.ofEpochMilli(dateMillis).atZone(zoneId).toLocalDate()
    val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
    if (taskDate.isBefore(today)) return true
    if (taskDate.isAfter(today)) return false
    if (timeOffsetMillis == null) return false
    val dueInstant = combineDateAndTimeMillis(dateMillis, timeOffsetMillis, zoneId)
    return dueInstant < nowMillis
}

fun classifyTaskSection(
    dateMillis: Long?,
    timeOffsetMillis: Long?,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault()
): TaskSection {
    if (dateMillis == null) return TaskSection.NO_DATE
    if (isTaskOverdue(dateMillis, timeOffsetMillis, nowMillis, zoneId)) return TaskSection.OVERDUE
    val taskDate: LocalDate = Instant.ofEpochMilli(dateMillis).atZone(zoneId).toLocalDate()
    val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
    return when {
        taskDate == today -> TaskSection.TODAY
        taskDate == today.plusDays(1) -> TaskSection.TOMORROW
        else -> TaskSection.UPCOMING
    }
}
