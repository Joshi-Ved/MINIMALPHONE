package com.example.minimalphone.domain.repository

import com.example.minimalphone.domain.model.UsageSnapshot
import java.time.LocalDate

interface UsageRepository {
    fun hasUsageAccessPermission(): Boolean
    fun openUsageAccessSettings()
    /** Empty when usage access has not been granted. */
    suspend fun queryTodayUsage(): UsageSnapshot
    /** Android only keeps the detailed events behind this for about a week. */
    suspend fun queryUsageOn(date: LocalDate): UsageSnapshot
}
