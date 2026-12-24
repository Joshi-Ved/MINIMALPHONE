package com.example.minimalphone.domain.model

data class UsageSnapshot(
    val totalForegroundMillis: Long = 0L,
    val usageByPackage: Map<String, Long> = emptyMap(),
    val unlockCount: Int = 0,
) {
    val totalForegroundMinutes: Int
        get() = (totalForegroundMillis / 60_000L).toInt()

    fun minutesFor(packageName: String): Int =
        ((usageByPackage[packageName] ?: 0L) / 60_000L).toInt()
}
