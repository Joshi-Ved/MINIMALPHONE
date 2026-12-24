package com.example.minimalphone.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun todayStamp(zoneId: ZoneId = ZoneId.systemDefault()): String =
    LocalDate.now(zoneId).toString()

fun startOfDayMillis(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Long =
    date.atStartOfDay(zoneId)
        .toInstant()
        .toEpochMilli()

fun nextMidnightMillis(zoneId: ZoneId = ZoneId.systemDefault()): Long =
    startOfDayMillis(LocalDate.now(zoneId).plusDays(1), zoneId)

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

fun formatMinuteOfDay(minuteOfDay: Int, use24Hour: Boolean): String =
    LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
        .format(DateTimeFormatter.ofPattern(if (use24Hour) "HH:mm" else "h:mm a"))
