package com.example.minimalphone.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Today's date as text, such as "2026-01-31". Locks are stored under this. */
fun todayStamp(zoneId: ZoneId = ZoneId.systemDefault()): String =
    LocalDate.now(zoneId).toString()

/** When [date] begins, in milliseconds. Correct on days when the clocks change. */
fun startOfDayMillis(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Long =
    date.atStartOfDay(zoneId)
        .toInstant()
        .toEpochMilli()

/** When tomorrow begins, in milliseconds. */
fun nextMidnightMillis(zoneId: ZoneId = ZoneId.systemDefault()): Long =
    startOfDayMillis(LocalDate.now(zoneId).plusDays(1), zoneId)

/** "45m", "2h" or "2h 5m". */
fun formatMinutes(totalMinutes: Int): String {
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
        hours > 0 -> "${hours}h"
        else -> "${minutes}m"
    }
}

/** "24:59", rounded up so a fresh timer shows its full length and never sits on 00:00. */
fun formatCountdown(millis: Long): String {
    val seconds = (millis.coerceAtLeast(0L) + 999L) / 1000L
    return "%02d:%02d".format(Locale.ROOT, seconds / 60, seconds % 60)
}

/** "today at 21:05", "tomorrow at 09:40" or, further away, "Friday at 09:40". */
fun formatDayAndTime(millis: Long, use24Hour: Boolean, zoneId: ZoneId = ZoneId.systemDefault()): String {
    val time = Instant.ofEpochMilli(millis).atZone(zoneId)
    val day = when (time.toLocalDate()) {
        LocalDate.now(zoneId) -> "today"
        LocalDate.now(zoneId).plusDays(1) -> "tomorrow"
        else -> time.format(DateTimeFormatter.ofPattern("EEEE"))
    }
    return "$day at ${formatMinuteOfDay(time.hour * 60 + time.minute, use24Hour)}"
}

/** A time of day such as "09:30" or "9:30 AM". [minuteOfDay] must be from 0 to 1439. */
fun formatMinuteOfDay(minuteOfDay: Int, use24Hour: Boolean): String =
    LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
        .format(DateTimeFormatter.ofPattern(if (use24Hour) "HH:mm" else "h:mm a"))
