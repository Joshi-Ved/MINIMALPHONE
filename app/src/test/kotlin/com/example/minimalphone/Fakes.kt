package com.example.minimalphone

import com.example.minimalphone.domain.model.AppBlockMode
import com.example.minimalphone.domain.model.FocusSchedule
import com.example.minimalphone.domain.model.FocusSession
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.domain.model.FrontScreen
import com.example.minimalphone.domain.model.HomeSettings
import com.example.minimalphone.domain.model.InstalledApp
import com.example.minimalphone.domain.model.UsageSnapshot
import com.example.minimalphone.domain.repository.AppsRepository
import com.example.minimalphone.domain.repository.SettingsRepository
import com.example.minimalphone.domain.repository.UsageRepository
import com.example.minimalphone.util.todayStamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import java.time.LocalDate

/** Settings held in memory, following the same lock rules as the real data source. */
class FakeSettingsRepository(initial: FocusSettings = FocusSettings()) : SettingsRepository {
    val state = MutableStateFlow(initial)
    val current: FocusSettings get() = state.value

    override fun observeSettings(): Flow<FocusSettings> = state
    override suspend fun updateDailyLimit(minutes: Int) = state.update { it.copy(dailyLimitMinutes = minutes) }
    override suspend fun setLockModeEnabled(enabled: Boolean) = state.update { it.copy(lockModeEnabled = enabled) }
    override suspend fun setPremiumEnabled(enabled: Boolean) = state.update { it.copy(premiumEnabled = enabled) }
    override suspend fun setBlockMode(mode: AppBlockMode) = state.update { it.copy(blockMode = mode) }
    override suspend fun toggleBlockedPackage(packageName: String) =
        state.update { it.copy(blockedPackages = it.blockedPackages.toggled(packageName)) }
    override suspend fun toggleAllowedPackage(packageName: String) =
        state.update { it.copy(allowedPackages = it.allowedPackages.toggled(packageName)) }
    override suspend fun clearDailyResetStamp() = state.update { it.copy(lastResetDate = "") }
    override suspend fun setDailyResetStamp(dateStamp: String) = state.update { it.copy(lastResetDate = dateStamp) }
    override suspend fun setAppLimit(packageName: String, minutes: Int?) = state.update {
        when {
            it.isLockedOn(todayStamp(), packageName) -> it
            minutes == null -> it.copy(appLimits = it.appLimits - packageName)
            else -> it.copy(appLimits = it.appLimits + (packageName to minutes))
        }
    }
    override suspend fun lockOn(day: LocalDate, packages: Set<String>) = state.update {
        val held = if (it.lockedDay == day.toString()) it.lockedPackages else emptySet()
        it.copy(lockedDay = day.toString(), lockedPackages = held + packages)
    }
    override suspend fun setProtectLocks(enabled: Boolean) = state.update {
        if (enabled || !it.hasLocksOn(todayStamp())) it.copy(protectLocks = enabled) else it
    }
    override suspend fun setHomeSince(millis: Long?) = state.update { it.copy(homeSinceMillis = millis) }
    override suspend fun setPauseEnabled(enabled: Boolean) = state.update { it.copy(pauseEnabled = enabled) }
    override suspend fun saveSchedule(schedule: FocusSchedule) =
        state.update { s -> s.copy(schedules = s.schedules.filterNot { it.id == schedule.id } + schedule) }
    override suspend fun deleteSchedule(id: String) =
        state.update { s -> s.copy(schedules = s.schedules.filterNot { it.id == id }) }
    override suspend fun setFocusSession(session: FocusSession?) = state.update { it.copy(focusSession = session) }
    override suspend fun updateHome(transform: (HomeSettings) -> HomeSettings) =
        state.update { it.copy(home = transform(it.home)) }

    private fun Set<String>.toggled(name: String) = if (name in this) this - name else this + name
}

class FakeUsageRepository(
    var today: UsageSnapshot = UsageSnapshot(),
    var hasAccess: Boolean = true,
) : UsageRepository {
    val byDate = mutableMapOf<LocalDate, UsageSnapshot>()
    var queries = 0

    override fun hasUsageAccessPermission(): Boolean = hasAccess
    override fun openUsageAccessSettings() = Unit
    override suspend fun queryTodayUsage(): UsageSnapshot = today.also { queries++ }
    override suspend fun queryUsageOn(date: LocalDate): UsageSnapshot =
        (byDate[date] ?: if (date == LocalDate.now()) today else UsageSnapshot()).also { queries++ }

    var front: FrontScreen? = null
    override suspend fun screenInFront(sinceMillis: Long, previous: FrontScreen?): FrontScreen? = front
}

class FakeAppsRepository(
    private val apps: List<InstalledApp> = emptyList(),
    private val essential: Set<String> = emptySet(),
    private val homeApps: Set<String> = emptySet(),
    private val callApps: Set<String> = emptySet(),
) : AppsRepository {
    override fun observeLaunchableApps(): Flow<List<InstalledApp>> = flowOf(apps)
    override suspend fun getLaunchableApps(): List<InstalledApp> = apps
    override suspend fun getBlockableApps(): List<InstalledApp> = apps.filter { it.packageName !in essential }
    override suspend fun isBlockable(packageName: String) = getBlockableApps().any { it.packageName == packageName }
    override suspend fun isHomeApp(packageName: String) = packageName in homeApps
    override suspend fun isOtherHomeScreen(packageName: String, screenName: String) = packageName in homeApps
    override suspend fun isCallApp(packageName: String) = packageName in callApps
    override suspend fun defaultBrowser(): String? = null
    override suspend fun suggestFavourites(): List<String> = emptyList()
}

/** Usage with [minutes] spent in each app. */
fun usageOf(vararg minutes: Pair<String, Int>): UsageSnapshot {
    val millis = minutes.associate { (name, value) -> name to value * 60_000L }
    return UsageSnapshot(millis.values.sum(), millis)
}
