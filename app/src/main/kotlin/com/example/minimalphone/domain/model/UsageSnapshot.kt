package com.example.minimalphone.domain.model

import java.time.LocalDate

/** Screen time on [day]. Whatever is decided from it, such as a lock, belongs to that day too. */
data class UsageSnapshot(
    val totalForegroundMillis: Long = 0L,
    val usageByPackage: Map<String, Long> = emptyMap(),
    val unlockCount: Int = 0,
    /** Repositories always set this. The default only suits an empty snapshot. */
    val day: LocalDate = LocalDate.now(),
) {
    val totalForegroundMinutes: Int
        get() = (totalForegroundMillis / 60_000L).toInt()

    /** Whole minutes spent in [packageName], rounded down. Zero for an app that was not used. */
    fun minutesFor(packageName: String): Int =
        ((usageByPackage[packageName] ?: 0L) / 60_000L).toInt()
}
