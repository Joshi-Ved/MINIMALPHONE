package com.example.minimalphone.domain.model

/** Screen time over one period, usually a day. It does not say which day it belongs to. */
data class UsageSnapshot(
    val totalForegroundMillis: Long = 0L,
    val usageByPackage: Map<String, Long> = emptyMap(),
    val unlockCount: Int = 0,
) {
    val totalForegroundMinutes: Int
        get() = (totalForegroundMillis / 60_000L).toInt()

    /** Whole minutes spent in [packageName], rounded down. Zero for an app that was not used. */
    fun minutesFor(packageName: String): Int =
        ((usageByPackage[packageName] ?: 0L) / 60_000L).toInt()
}
