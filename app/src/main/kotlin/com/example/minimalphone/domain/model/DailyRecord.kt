package com.example.minimalphone.domain.model

import java.time.LocalDate

/** One day of history. [limitMinutes] is null for days before FocusLite was tracking. */
data class DailyRecord(
    val date: LocalDate,
    val minutes: Int,
    val unlocks: Int,
    val limitMinutes: Int?,
) {
    val withinLimit: Boolean get() = limitMinutes != null && minutes < limitMinutes

    fun encode(): String = "$date,$minutes,$unlocks,${limitMinutes ?: ""}"

    companion object {
        fun decode(text: String): DailyRecord? = runCatching {
            val (date, minutes, unlocks, limit) = text.split(",")
            DailyRecord(LocalDate.parse(date), minutes.toInt(), unlocks.toInt(), limit.toIntOrNull())
        }.getOrNull()
    }
}
