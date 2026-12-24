package com.example.minimalphone.domain.repository

import com.example.minimalphone.domain.model.AppBlockMode
import com.example.minimalphone.domain.model.FocusSchedule
import com.example.minimalphone.domain.model.FocusSession
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.domain.model.HomeSettings
import kotlinx.coroutines.flow.Flow

/** Everything the user has chosen. Every change is saved before the call returns. */
interface SettingsRepository {
    /** The current settings, and again after each change. */
    fun observeSettings(): Flow<FocusSettings>
    /** Sets the limit for all apps together. Values below 1 become 1. */
    suspend fun updateDailyLimit(minutes: Int)
    /** Turns blocking distracting apps at the daily limit on or off. */
    suspend fun setLockModeEnabled(enabled: Boolean)
    /** Turns "always block distracting apps" on or off. */
    suspend fun setPremiumEnabled(enabled: Boolean)
    /** Chooses whether the ticked apps are the blocked ones or the only allowed ones. */
    suspend fun setBlockMode(mode: AppBlockMode)
    /** Adds the app to the blocked list, or removes it if it is there. */
    suspend fun toggleBlockedPackage(packageName: String)
    /** Adds the app to the allowed list, or removes it if it is there. */
    suspend fun toggleAllowedPackage(packageName: String)
    /** Forgets the day saved by [setDailyResetStamp]. */
    suspend fun clearDailyResetStamp()
    /** Saves the day the midnight alarm last ran. Nothing reads this yet. */
    suspend fun setDailyResetStamp(dateStamp: String)

    /** Null removes the limit. Does nothing if the app is already locked today. */
    suspend fun setAppLimit(packageName: String, minutes: Int?)
    /** Locks apps until midnight. There is deliberately no matching unlock. */
    suspend fun lockForToday(packages: Set<String>)
    /** Does nothing when turning it off while an app is locked. */
    suspend fun setProtectLocks(enabled: Boolean)
    /** Saves when FocusLite became the home screen, or null if it is not. */
    suspend fun setHomeSince(millis: Long?)
    /** Turns the breathing pause before distracting apps on or off. */
    suspend fun setPauseEnabled(enabled: Boolean)
    /** Adds [schedule], or replaces the one with the same id. */
    suspend fun saveSchedule(schedule: FocusSchedule)
    /** Removes the schedule with this [id], if there is one. */
    suspend fun deleteSchedule(id: String)
    /** Saves the running session, or ends it when [session] is null. */
    suspend fun setFocusSession(session: FocusSession?)
    /** Changes the home settings in one step, so changes made at the same moment are not lost. */
    suspend fun updateHome(transform: (HomeSettings) -> HomeSettings)
}
