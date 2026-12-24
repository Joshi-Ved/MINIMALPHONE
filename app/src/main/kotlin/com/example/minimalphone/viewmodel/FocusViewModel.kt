package com.example.minimalphone.viewmodel

import android.app.Application
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.minimalphone.appContainer
import com.example.minimalphone.domain.model.AppBlockMode
import com.example.minimalphone.domain.model.FocusSchedule
import com.example.minimalphone.domain.model.FocusSession
import com.example.minimalphone.domain.model.HomeSettings
import com.example.minimalphone.service.FocusAccessibilityService
import com.example.minimalphone.service.FocusTrackingService
import com.example.minimalphone.ui.state.AppUiState
import com.example.minimalphone.ui.state.SetupStatus
import com.example.minimalphone.util.setPlainWallpaper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen {
    // Tabs
    TODAY,
    FOCUS,
    STATS,
    SETTINGS,

    // Opened from a tab
    SET_LIMIT,
    APP_LIMITS,
    BLOCK_LIST,
    SCHEDULES,
    HOME_SETUP,
    HOME_SWITCH,
    CLOCK,
    FAVOURITES,
    SWIPE_LEFT,
    SWIPE_RIGHT;

    val isTab: Boolean get() = ordinal <= SETTINGS.ordinal
}

class FocusViewModel(application: Application) : AndroidViewModel(application) {

    private val container = application.appContainer
    private val settingsRepository = container.settingsRepository
    private val usageRepository = container.usageRepository
    private val appsRepository = container.appsRepository

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private val backStack = ArrayDeque(listOf(Screen.TODAY))

    init {
        viewModelScope.launch {
            settingsRepository.observeSettings().collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            appsRepository.observeLaunchableApps().collect { apps ->
                val blockable = appsRepository.getBlockableApps()
                _uiState.update { it.copy(apps = apps, blockableApps = blockable) }
            }
        }
        viewModelScope.launch {
            container.statsRepository.observeHistory().collect { history ->
                _uiState.update { it.copy(history = history) }
            }
        }
        viewModelScope.launch {
            val suggested = appsRepository.suggestFavourites()
            _uiState.update { it.copy(suggestedFavourites = suggested) }
        }
        startTrackingService()
    }

    /** Tabs replace whatever is open; other screens open on top and come back here. */
    fun open(screen: Screen) {
        if (screen.isTab) backStack.clear()
        if (backStack.lastOrNull() != screen) backStack.addLast(screen)
        showTopScreen()
    }

    fun back() {
        if (backStack.size > 1) backStack.removeLast() else backStack[0] = Screen.TODAY
        showTopScreen()
    }

    private fun showTopScreen() = _uiState.update { it.copy(screen = backStack.last()) }

    /** Called repeatedly while the app is on screen. */
    suspend fun refresh() {
        val setup = readSetupStatus()
        _uiState.update { it.copy(setup = setup) }
        if (!setup.usageAccess) return

        val settings = settingsRepository.observeSettings().first()
        val usage = usageRepository.queryTodayUsage()
        container.focusGuard.lockAppsOverLimit(settings, usage)
        container.statsRepository.record(usage, settings.dailyLimitMinutes)
        _uiState.update { it.copy(usage = usage) }
    }

    suspend fun loadWeek() {
        val week = container.statsRepository.queryWeekByPackage()
        _uiState.update { it.copy(weekByPackage = week) }
    }

    private fun readSetupStatus(): SetupStatus {
        val context = getApplication<Application>()
        return SetupStatus(
            usageAccess = usageRepository.hasUsageAccessPermission(),
            accessibility = FocusAccessibilityService.isEnabled(context),
            notifications = NotificationManagerCompat.from(context).areNotificationsEnabled(),
            defaultHome = container.homeKeeper.isDefaultHome(),
        )
    }

    fun openUsageAccessSettings() = usageRepository.openUsageAccessSettings()

    fun openAccessibilitySettings() = openSystemSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    fun openNotificationSettings() = openSystemSettings(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, getApplication<Application>().packageName),
    )

    fun openHomeAppSettings() = openSystemSettings(Intent(Settings.ACTION_HOME_SETTINGS))

    fun chooseWallpaper() =
        openSystemSettings(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Change wallpaper"))

    fun usePlainWallpaper() = edit {
        val context = getApplication<Application>()
        val done = withContext(Dispatchers.IO) { context.setPlainWallpaper() }
        val message = if (done) "Wallpaper changed" else "Your phone didn't allow changing the wallpaper"
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    private fun openSystemSettings(intent: Intent) {
        getApplication<Application>().startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun edit(change: suspend () -> Unit) {
        viewModelScope.launch { change() }
    }

    fun saveDailyLimit(minutes: Int) {
        edit { settingsRepository.updateDailyLimit(minutes) }
        back()
    }

    fun setLockModeEnabled(enabled: Boolean) = edit { settingsRepository.setLockModeEnabled(enabled) }

    fun setPremiumEnabled(enabled: Boolean) = edit { settingsRepository.setPremiumEnabled(enabled) }

    fun setProtectLocks(enabled: Boolean) = edit { settingsRepository.setProtectLocks(enabled) }

    fun setPauseEnabled(enabled: Boolean) = edit { settingsRepository.setPauseEnabled(enabled) }

    fun setBlockMode(mode: AppBlockMode) = edit { settingsRepository.setBlockMode(mode) }

    fun toggleListedPackage(packageName: String) = edit {
        when (settingsRepository.observeSettings().first().blockMode) {
            AppBlockMode.BLOCK_SELECTED -> settingsRepository.toggleBlockedPackage(packageName)
            AppBlockMode.ALLOW_ONLY_WHITELIST -> settingsRepository.toggleAllowedPackage(packageName)
        }
    }

    fun setAppLimit(packageName: String, minutes: Int?) = edit {
        settingsRepository.setAppLimit(packageName, minutes)
        // Shows the lock straight away if today's use is already over the new limit.
        refresh()
    }

    fun saveSchedule(schedule: FocusSchedule) = edit { settingsRepository.saveSchedule(schedule) }

    fun deleteSchedule(id: String) = edit { settingsRepository.deleteSchedule(id) }

    fun startSession(focusMinutes: Int, breakMinutes: Int, rounds: Int) = edit {
        settingsRepository.setFocusSession(
            FocusSession(System.currentTimeMillis(), focusMinutes, breakMinutes, rounds),
        )
        // Makes the service pick up the new timer now instead of at its next poll.
        startTrackingService()
    }

    fun endSession() = edit {
        settingsRepository.setFocusSession(null)
        startTrackingService()
    }

    fun updateHome(transform: (HomeSettings) -> HomeSettings) = edit { settingsRepository.updateHome(transform) }

    private fun startTrackingService() = FocusTrackingService.start(getApplication())
}
