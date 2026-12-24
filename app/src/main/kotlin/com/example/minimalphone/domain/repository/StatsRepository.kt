package com.example.minimalphone.domain.repository

import com.example.minimalphone.domain.model.DailyRecord
import com.example.minimalphone.domain.model.UsageSnapshot
import kotlinx.coroutines.flow.Flow

/** The history of daily totals, kept for a year. */
interface StatsRepository {
    /** Oldest first. */
    fun observeHistory(): Flow<List<DailyRecord>>
    /** Stores today's totals, and fills in recent days the first time it runs each day. */
    suspend fun record(today: UsageSnapshot, limitMinutes: Int)
    /** Foreground time per package over the last seven days, today included. */
    suspend fun queryWeekByPackage(): Map<String, Long>
}
