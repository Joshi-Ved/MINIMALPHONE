package com.example.minimalphone.domain.model

import java.time.DayOfWeek
import java.time.LocalDateTime

/** A weekly blocking window. When [endMinute] is before [startMinute] it runs past midnight. */
data class FocusSchedule(
    val id: String,
    val name: String,
    val startMinute: Int,
    val endMinute: Int,
    val days: Set<DayOfWeek>,
    val enabled: Boolean = true,
) {
    fun isActiveAt(now: LocalDateTime): Boolean {
        if (!enabled) return false
        val minute = now.hour * 60 + now.minute
        val today = now.dayOfWeek

        if (startMinute < endMinute) return today in days && minute in startMinute until endMinute

        // Overnight: the early-morning part belongs to the day the window started on.
        return (today in days && minute >= startMinute) ||
            (today.minus(1) in days && minute < endMinute)
    }

    fun encode(): String = listOf(
        id,
        startMinute,
        endMinute,
        days.sorted().joinToString(",") { it.value.toString() },
        enabled,
        name.replace('\n', ' '),
    ).joinToString("|")

    companion object {
        // The name goes last, and the split is limited, so a name may itself contain "|".
        fun decode(text: String): FocusSchedule? = runCatching {
            val (id, start, end, days, rest) = text.split("|", limit = 5)
            val (enabled, name) = rest.split("|", limit = 2)
            FocusSchedule(
                id = id,
                name = name,
                startMinute = start.toInt(),
                endMinute = end.toInt(),
                days = days.split(",").filter(String::isNotEmpty).map { DayOfWeek.of(it.toInt()) }.toSet(),
                enabled = enabled.toBoolean(),
            )
        }.getOrNull()
    }
}
