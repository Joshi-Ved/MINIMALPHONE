package com.example.minimalphone.data.datasource

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import com.example.minimalphone.domain.model.FrontScreen
import com.example.minimalphone.domain.model.UsageSnapshot
import com.example.minimalphone.domain.usecase.AggregateUsageUseCase
import com.example.minimalphone.domain.usecase.UsageEventKind
import com.example.minimalphone.domain.usecase.UsageEventRecord
import com.example.minimalphone.util.openSettingsPage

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
        context.openSettingsPage(intent)
    }

    /**
     * Totals for [trackedPackages] between two times. Also reads the hours before, to find apps that were
     * already open at the start. Slow for a full day, so call it off the main thread.
     */
    fun queryUsageEvents(
        startMillis: Long,
        endMillis: Long,
        trackedPackages: Set<String>,
    ): UsageSnapshot {
        // Null while the phone is still locked after a restart.
        val usageEvents = usageStatsManager.queryEvents(startMillis - LOOK_BACK_MILLIS, endMillis) ?: return UsageSnapshot()
        return aggregateUsage(usageEvents.asRecords(), startMillis, endMillis, trackedPackages)
    }

    /** The screen in front after the events since [sinceMillis], when [previous] was in front before them. */
    fun screenInFront(sinceMillis: Long, previous: FrontScreen?): FrontScreen? {
        val events = usageStatsManager.queryEvents(sinceMillis, System.currentTimeMillis()) ?: return previous
        val event = UsageEvents.Event()
        var front = previous
        while (events.getNextEvent(event)) {
            val screen = FrontScreen(event.packageName.orEmpty(), event.className.orEmpty())
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> front = screen
                // Only the screen in front counts: an app's old screen may close after its new one opens.
                UsageEvents.Event.ACTIVITY_PAUSED -> if (front == screen) front = null
                UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.DEVICE_SHUTDOWN -> front = null
            }
        }
        return front
    }

    private fun UsageEvents.asRecords(): Sequence<UsageEventRecord> = sequence {
        val event = UsageEvents.Event()
        while (getNextEvent(event)) {
            val kind = when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> UsageEventKind.FOREGROUND
                UsageEvents.Event.ACTIVITY_PAUSED -> UsageEventKind.BACKGROUND
                UsageEvents.Event.KEYGUARD_HIDDEN -> UsageEventKind.UNLOCK
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> UsageEventKind.SCREEN_OFF
                UsageEvents.Event.DEVICE_SHUTDOWN -> UsageEventKind.SHUTDOWN
                else -> continue
            }
            yield(UsageEventRecord(kind, event.packageName.orEmpty(), event.timeStamp))
        }
    }

    private companion object {
        const val LOOK_BACK_MILLIS = 6 * 3_600_000L
    }
}
