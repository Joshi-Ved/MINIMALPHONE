package com.example.minimalphone.data.datasource

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import com.example.minimalphone.domain.model.UsageSnapshot
import com.example.minimalphone.domain.usecase.AggregateUsageUseCase
import com.example.minimalphone.domain.usecase.UsageEventKind
import com.example.minimalphone.domain.usecase.UsageEventRecord

/** Reads screen time from Android's usage events. */
class UsageStatsDataSource(private val context: Context) {

    private val usageStatsManager =
        context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    private val aggregateUsage = AggregateUsageUseCase()

    /** Whether the user has granted usage access in Android's settings. */
    fun hasUsageAccessPermission(): Boolean {
        val appOpsManager = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOpsManager.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Opens Android's usage access page. */
    fun openUsageAccessSettings() {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** Totals for [trackedPackages] between two times. Slow for a full day, so call it off the main thread. */
    fun queryUsageEvents(
        startMillis: Long,
        endMillis: Long,
        trackedPackages: Set<String>,
    ): UsageSnapshot {
        // Null while the phone is still locked after a restart.
        val usageEvents = usageStatsManager.queryEvents(startMillis, endMillis) ?: return UsageSnapshot()
        return aggregateUsage(usageEvents.asRecords(), startMillis, endMillis, trackedPackages)
    }

    private fun UsageEvents.asRecords(): Sequence<UsageEventRecord> = sequence {
        val event = UsageEvents.Event()
        while (getNextEvent(event)) {
            val kind = when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> UsageEventKind.FOREGROUND
                UsageEvents.Event.ACTIVITY_PAUSED -> UsageEventKind.BACKGROUND
                UsageEvents.Event.KEYGUARD_HIDDEN -> UsageEventKind.UNLOCK
                UsageEvents.Event.DEVICE_SHUTDOWN -> UsageEventKind.SHUTDOWN
                else -> continue
            }
            yield(UsageEventRecord(kind, event.packageName.orEmpty(), event.timeStamp))
        }
    }
}
