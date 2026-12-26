package com.example.minimalphone.data.repository

import com.example.minimalphone.data.datasource.InstalledAppsDataSource
import com.example.minimalphone.data.datasource.UsageStatsDataSource
import com.example.minimalphone.domain.model.FrontScreen
import com.example.minimalphone.domain.model.UsageSnapshot
import com.example.minimalphone.domain.repository.UsageRepository
import com.example.minimalphone.util.startOfDayMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** [UsageRepository] on top of Android's usage events, counting only apps with a launcher icon. */
class UsageRepositoryImpl(
    private val usageStatsDataSource: UsageStatsDataSource,
    private val installedAppsDataSource: InstalledAppsDataSource,
) : UsageRepository {

    override fun hasUsageAccessPermission(): Boolean = usageStatsDataSource.hasUsageAccessPermission()

    override fun openUsageAccessSettings() = usageStatsDataSource.openUsageAccessSettings()

    override suspend fun queryTodayUsage(): UsageSnapshot = queryUsageOn(LocalDate.now())

    override suspend fun queryUsageOn(date: LocalDate): UsageSnapshot = withContext(Dispatchers.IO) {
        if (!hasUsageAccessPermission()) return@withContext UsageSnapshot(day = date)

        val trackedPackages = installedAppsDataSource.getLaunchableApps()
            .map { it.packageName }
            .toSet()

        usageStatsDataSource.queryUsageEvents(
            startMillis = startOfDayMillis(date),
            endMillis = minOf(startOfDayMillis(date.plusDays(1)), System.currentTimeMillis()),
            trackedPackages = trackedPackages,
        ).copy(day = date)
    }

    override suspend fun screenInFront(sinceMillis: Long, previous: FrontScreen?): FrontScreen? =
        withContext(Dispatchers.IO) {
            if (hasUsageAccessPermission()) usageStatsDataSource.screenInFront(sinceMillis, previous) else null
        }
}
