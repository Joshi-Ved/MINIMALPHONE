package com.example.minimalphone.domain.repository

import com.example.minimalphone.domain.model.UsageSnapshot
import java.time.LocalDate

/** Screen time, as measured by Android. */
interface UsageRepository {
    /** Whether the user has granted usage access in Android's settings. */
    fun hasUsageAccessPermission(): Boolean
    /** Opens Android's usage access page. */
    fun openUsageAccessSettings()
    /** Empty when usage access has not been granted. */
    suspend fun queryTodayUsage(): UsageSnapshot
    /** Android only keeps the detailed events behind this for about a week. */
    suspend fun queryUsageOn(date: LocalDate): UsageSnapshot
}
