package com.example.minimalphone.domain.repository

import com.example.minimalphone.domain.model.AppBlockMode
import com.example.minimalphone.domain.model.FocusSchedule
import com.example.minimalphone.domain.model.FocusSession
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.domain.model.HomeSettings
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    fun observeSettings(): Flow<FocusSettings>
    suspend fun updateDailyLimit(minutes: Int)
    suspend fun setLockModeEnabled(enabled: Boolean)
    suspend fun setPremiumEnabled(enabled: Boolean)
    suspend fun setBlockMode(mode: AppBlockMode)
    suspend fun toggleBlockedPackage(packageName: String)
    suspend fun toggleAllowedPackage(packageName: String)
    suspend fun clearDailyResetStamp()
    suspend fun setDailyResetStamp(dateStamp: String)

    /** Null removes the limit. Does nothing if the app is already locked today. */
    suspend fun setAppLimit(packageName: String, minutes: Int?)
    /** Locks apps until midnight. There is deliberately no matching unlock. */
    suspend fun lockForToday(packages: Set<String>)
    /** Does nothing when turning it off while an app is locked. */
    suspend fun setProtectLocks(enabled: Boolean)
    suspend fun setHomeSince(millis: Long?)
    suspend fun setPauseEnabled(enabled: Boolean)
    suspend fun saveSchedule(schedule: FocusSchedule)
    suspend fun deleteSchedule(id: String)
    suspend fun setFocusSession(session: FocusSession?)
    suspend fun updateHome(transform: (HomeSettings) -> HomeSettings)
}
