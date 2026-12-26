package com.example.minimalphone.domain.usecase

import com.example.minimalphone.domain.model.UsageSnapshot

/** The system events that matter for screen time. */
enum class UsageEventKind { FOREGROUND, BACKGROUND, UNLOCK, SCREEN_OFF, SHUTDOWN }

/** One system event. [packageName] only matters for the first two kinds. */
data class UsageEventRecord(val kind: UsageEventKind, val packageName: String, val timeMillis: Long)

/** Turns the raw system event stream for a time window into per-app totals. */
class AggregateUsageUseCase {
    /**
     * Adds up [events], which must be oldest first and may begin before [startMillis], though only time
     * after it counts. An app still open at the end counts until [endMillis].
     */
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
            totals[packageName] = (totals[packageName] ?: 0L) + (endedAt - maxOf(startedAt, startMillis)).coerceAtLeast(0L)
        }

        for (event in events) {
            when (event.kind) {
                UsageEventKind.UNLOCK -> if (event.timeMillis >= startMillis) unlocks++

                // An app that crashed last night may never have reported closing. Without this it would
                // seem to have been open since midnight, and could be locked without being used.
                UsageEventKind.SCREEN_OFF -> if (event.timeMillis < startMillis) openSince.clear()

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
