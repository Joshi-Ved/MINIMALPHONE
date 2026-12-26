package com.example.minimalphone.data.repository

import com.example.minimalphone.data.datasource.HistoryDataSource
import com.example.minimalphone.domain.model.DailyRecord
import com.example.minimalphone.domain.model.UsageSnapshot
import com.example.minimalphone.domain.repository.StatsRepository
import com.example.minimalphone.domain.repository.UsageRepository
import com.example.minimalphone.util.trySaving
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/** [StatsRepository] on top of the history file, filling gaps from Android's own usage events. */
class StatsRepositoryImpl(
    private val historyDataSource: HistoryDataSource,
    private val usageRepository: UsageRepository,
) : StatsRepository {

    private val mutex = Mutex()

    override fun observeHistory(): Flow<List<DailyRecord>> = historyDataSource.observe()

    override suspend fun record(today: UsageSnapshot, limitMinutes: Int): Unit = mutex.withLock {
        val date = today.day
        val records = historyDataSource.observe().first().associateBy { it.date }.toMutableMap()
        val todayRecord = DailyRecord(date, today.totalForegroundMinutes, today.unlockCount, limitMinutes)
        if (records[date] == todayRecord) return@withLock

        if (date !in records) {
            val trackingBegan = records.values.filter { it.limitMinutes != null }.minOfOrNull { it.date }
            // First run today: yesterday's last save may be a little old, so read recent days again.
            for (day in recentDays(date).filter { it != date }) {
                val usage = usageRepository.queryUsageOn(day)
                val saved = records[day]
                val tracked = trackingBegan != null && day > trackingBegan
                if (saved == null && !tracked && usage.totalForegroundMillis == 0L) continue
                records[day] = DailyRecord(
                    date = day,
                    // Android may have dropped part of an older day, so never lower a saved total.
                    minutes = maxOf(saved?.minutes ?: 0, usage.totalForegroundMinutes),
                    unlocks = maxOf(saved?.unlocks ?: 0, usage.unlockCount),
                    limitMinutes = saved?.limitMinutes ?: limitMinutes.takeIf { tracked },
                )
            }
        }
        records[date] = todayRecord
        // The next call tries again.
        trySaving("save today's record") { historyDataSource.save(records.values.toList()) }
    }

    override suspend fun queryWeekByPackage(): Map<String, Long> {
        val totals = mutableMapOf<String, Long>()
        for (day in recentDays(LocalDate.now())) {
            usageRepository.queryUsageOn(day).usageByPackage.forEach { (name, millis) ->
                totals[name] = (totals[name] ?: 0L) + millis
            }
        }
        return totals
    }

    private fun recentDays(today: LocalDate): List<LocalDate> =
        (6L downTo 0L).map(today::minusDays)
}
