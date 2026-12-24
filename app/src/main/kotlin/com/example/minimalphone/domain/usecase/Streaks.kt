package com.example.minimalphone.domain.usecase

import com.example.minimalphone.domain.model.DailyRecord
import java.time.LocalDate

/** Finished days in a row under the limit. Going over today ends the streak immediately. */
fun currentStreak(history: List<DailyRecord>, today: LocalDate): Int {
    val byDate = history.associateBy { it.date }
    byDate[today]?.let { if (it.limitMinutes != null && !it.withinLimit) return 0 }

    var streak = 0
    var day = today.minusDays(1)
    while (byDate[day]?.withinLimit == true) {
        streak++
        day = day.minusDays(1)
    }
    return streak
}

/** The longest run of finished days under the limit, on any dates before [today]. */
fun bestStreak(history: List<DailyRecord>, today: LocalDate): Int {
    var best = 0
    var run = 0
    var previous: LocalDate? = null
    history.filter { it.date < today }.sortedBy { it.date }.forEach { record ->
        run = when {
            !record.withinLimit -> 0
            previous == record.date.minusDays(1) -> run + 1
            else -> 1
        }
        best = maxOf(best, run)
        previous = record.date
    }
    return best
}
