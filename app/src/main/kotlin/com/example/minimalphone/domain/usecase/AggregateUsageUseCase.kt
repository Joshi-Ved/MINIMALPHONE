package com.example.minimalphone.domain.usecase

import com.example.minimalphone.domain.model.UsageSnapshot

enum class UsageEventKind { FOREGROUND, BACKGROUND, UNLOCK, SHUTDOWN }

data class UsageEventRecord(val kind: UsageEventKind, val packageName: String, val timeMillis: Long)

/** Turns the raw system event stream for a time window into per-app totals. */
class AggregateUsageUseCase {
    operator fun invoke(
        events: Sequence<UsageEventRecord>,
        startMillis: Long,
        endMillis: Long,
        trackedPackages: Set<String>,
    ): UsageSnapshot {
        val openSince = mutableMapOf<String, Long>()
        val seen = mutableSetOf<String>()
        val totals = mutableMapOf<String, Long>()
        var unlocks = 0

        fun close(packageName: String, startedAt: Long, endedAt: Long) {
            totals[packageName] = (totals[packageName] ?: 0L) + (endedAt - startedAt).coerceAtLeast(0L)
        }

        for (event in events) {
            when (event.kind) {
                UsageEventKind.UNLOCK -> unlocks++

                UsageEventKind.SHUTDOWN -> {
                    openSince.forEach { (name, startedAt) -> close(name, startedAt, event.timeMillis) }
                    openSince.clear()
                }

                UsageEventKind.FOREGROUND -> if (event.packageName in trackedPackages) {
                    seen += event.packageName
                    // Moving between two screens of one app must not restart its session.
                    openSince.putIfAbsent(event.packageName, event.timeMillis)
                }

                UsageEventKind.BACKGROUND -> if (event.packageName in trackedPackages) {
                    // An app whose first event is "background" was already open when the window
                    // started, for example a video playing across midnight.
                    val startedAt = openSince.remove(event.packageName)
                        ?: startMillis.takeIf { event.packageName !in seen }
                    seen += event.packageName
                    if (startedAt != null) close(event.packageName, startedAt, event.timeMillis)
                }
            }
        }
        openSince.forEach { (name, startedAt) -> close(name, startedAt, endMillis) }

        return UsageSnapshot(
            totalForegroundMillis = totals.values.sum(),
            usageByPackage = totals.toMap(),
            unlockCount = unlocks,
        )
    }
}
