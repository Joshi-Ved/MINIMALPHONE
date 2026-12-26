package com.example.minimalphone.data.repository

import com.example.minimalphone.data.datasource.SettingsDataSource
import com.example.minimalphone.domain.model.AppBlockMode
import com.example.minimalphone.domain.model.FocusSchedule
import com.example.minimalphone.domain.model.FocusSession
import com.example.minimalphone.domain.model.HomeSettings
import com.example.minimalphone.domain.repository.SettingsRepository
import com.example.minimalphone.util.todayStamp
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/** [SettingsRepository] on top of DataStore. Raises limits below one minute to one minute. */
class SettingsRepositoryImpl(
    private val settingsDataSource: SettingsDataSource,
) : SettingsRepository {

    override fun observeSettings() = settingsDataSource.observeSettings()

    override suspend fun updateDailyLimit(minutes: Int) {
        settingsDataSource.updateDailyLimit(minutes.coerceAtLeast(1))
    }

    override suspend fun setLockModeEnabled(enabled: Boolean) {
        settingsDataSource.setLockModeEnabled(enabled)
    }

    override suspend fun setPremiumEnabled(enabled: Boolean) {
        settingsDataSource.setPremiumEnabled(enabled)
    }

    override suspend fun setBlockMode(mode: AppBlockMode) {
        settingsDataSource.setBlockMode(mode)
    }

    override suspend fun toggleBlockedPackage(packageName: String) {
        val current = observeSettings().first().blockedPackages.toMutableSet()
        if (!current.add(packageName)) current.remove(packageName)
        settingsDataSource.setBlockedPackages(current)
    }

    override suspend fun toggleAllowedPackage(packageName: String) {
        val current = observeSettings().first().allowedPackages.toMutableSet()
        if (!current.add(packageName)) current.remove(packageName)
        settingsDataSource.setAllowedPackages(current)
    }

    override suspend fun clearDailyResetStamp() {
        settingsDataSource.clearDailyResetStamp()
    }

    override suspend fun setDailyResetStamp(dateStamp: String) {
        settingsDataSource.setDailyResetStamp(dateStamp)
    }

    override suspend fun setAppLimit(packageName: String, minutes: Int?) {
        settingsDataSource.setAppLimit(packageName, minutes?.coerceAtLeast(1), todayStamp())
    }

    override suspend fun lockOn(day: LocalDate, packages: Set<String>) {
        settingsDataSource.lockPackages(packages, day)
    }

    override suspend fun setProtectLocks(enabled: Boolean) {
        settingsDataSource.setProtectLocks(enabled, todayStamp())
    }

    override suspend fun setHomeSince(millis: Long?) {
        settingsDataSource.setHomeSince(millis)
    }

    override suspend fun setPauseEnabled(enabled: Boolean) {
        settingsDataSource.setPauseEnabled(enabled)
    }

    override suspend fun saveSchedule(schedule: FocusSchedule) {
        settingsDataSource.saveSchedule(schedule)
    }

    override suspend fun deleteSchedule(id: String) {
        settingsDataSource.deleteSchedule(id)
    }

    override suspend fun setFocusSession(session: FocusSession?) {
        settingsDataSource.setFocusSession(session)
    }

    override suspend fun updateHome(transform: (HomeSettings) -> HomeSettings) {
        settingsDataSource.updateHome(transform)
    }
}
