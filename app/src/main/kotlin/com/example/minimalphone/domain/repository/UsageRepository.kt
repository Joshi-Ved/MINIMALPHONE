package com.example.minimalphone.domain.repository

import com.example.minimalphone.domain.model.FrontScreen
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
    /**
     * The screen in front now, or null if there is none. Reads events from [sinceMillis] on; [previous] is
     * what was in front then, and is returned if nothing has changed.
     */
    suspend fun screenInFront(sinceMillis: Long, previous: FrontScreen?): FrontScreen?
}
