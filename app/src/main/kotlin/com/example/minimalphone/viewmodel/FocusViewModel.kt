package com.example.minimalphone.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.minimalphone.R
import com.example.minimalphone.appContainer
import com.example.minimalphone.domain.model.AppBlockMode
import com.example.minimalphone.domain.model.FocusSchedule
import com.example.minimalphone.domain.model.FocusSession
import com.example.minimalphone.domain.model.HomeSettings
import com.example.minimalphone.service.FocusAccessibilityService
import com.example.minimalphone.service.FocusTrackingService
import com.example.minimalphone.ui.state.AppUiState
import com.example.minimalphone.ui.state.SetupStatus
import com.example.minimalphone.util.openSettingsPage
import com.example.minimalphone.util.setPlainWallpaper
import com.example.minimalphone.util.trySaving
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Every screen in the app. The first four are the tabs, so their position matters. */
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

/** State and actions of the app's own screens, including which one is open. */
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

    /** Closes the current screen. The last tab goes back to Today. */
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

    /** Adds up the last seven days per app. Reads seven days of events, so it only runs when needed. */
    suspend fun loadWeek() {
        val week = container.statsRepository.queryWeekByPackage()
        _uiState.update { it.copy(weekByPackage = week) }
    }

    private fun readSetupStatus(): SetupStatus {
        val context = getApplication<Application>()
        return SetupStatus(
            usageAccess = usageRepository.hasUsageAccessPermission(),
            coverApps = Settings.canDrawOverlays(context),
            accessibility = FocusAccessibilityService.isEnabled(context),
            notifications = NotificationManagerCompat.from(context).areNotificationsEnabled(),
            defaultHome = container.homeKeeper.isDefaultHome(),
        )
    }

    /** Opens Android's usage access page. */
    fun openUsageAccessSettings() = usageRepository.openUsageAccessSettings()

    /** Opens Android's "Display over other apps" page, which also decides whether the block screen may open. */
    fun openCoverAppsSettings() = openSystemSettings(
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${getApplication<Application>().packageName}")),
    )

    /** Opens Android's accessibility page. */
    fun openAccessibilitySettings() = openSystemSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    /** Gives up accessibility access, so that payment apps work. Blocking apps goes on without it. */
    fun turnOffAccessibility() {
        FocusAccessibilityService.turnOff()
        // Android takes a moment to report the change; the next refresh confirms it.
        _uiState.update { it.copy(setup = it.setup.copy(accessibility = false)) }
    }

    /** Opens Android's notification page for FocusLite. */
    fun openNotificationSettings() = openSystemSettings(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, getApplication<Application>().packageName),
    )

    /** Opens Android's page for choosing the home screen. */
    fun openHomeAppSettings() = openSystemSettings(Intent(Settings.ACTION_HOME_SETTINGS))

    /** Lets the user pick a wallpaper with any app that offers them. */
    fun chooseWallpaper() =
        openSystemSettings(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Change wallpaper"))

    /** Makes the home wallpaper black, and says whether that worked. */
    fun usePlainWallpaper() = edit {
        val context = getApplication<Application>()
        val done = withContext(Dispatchers.IO) { context.setPlainWallpaper() }
        val message = if (done) "Wallpaper changed" else "Your phone didn't allow changing the wallpaper"
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    private fun openSystemSettings(intent: Intent) {
        getApplication<Application>().openSettingsPage(intent)
    }

    private fun edit(change: suspend () -> Unit) {
        viewModelScope.launch {
            if (trySaving("save a change", change)) return@launch
            Toast.makeText(getApplication(), R.string.save_failed, Toast.LENGTH_LONG).show()
        }
    }

    /** Saves the daily limit and closes the screen it was set on. */
    fun saveDailyLimit(minutes: Int) {
        edit { settingsRepository.updateDailyLimit(minutes) }
        back()
    }

    /** Turns blocking distracting apps at the daily limit on or off. */
    fun setLockModeEnabled(enabled: Boolean) = edit { settingsRepository.setLockModeEnabled(enabled) }

    /** Turns "always block distracting apps" on or off. */
    fun setPremiumEnabled(enabled: Boolean) = edit { settingsRepository.setPremiumEnabled(enabled) }

    /** Turns uninstall protection on or off. It stays on while an app is locked. */
    fun setProtectLocks(enabled: Boolean) = edit { settingsRepository.setProtectLocks(enabled) }

    /** Turns the breathing pause before distracting apps on or off. */
    fun setPauseEnabled(enabled: Boolean) = edit { settingsRepository.setPauseEnabled(enabled) }

    /** Chooses whether the ticked apps are the blocked ones or the only allowed ones. */
    fun setBlockMode(mode: AppBlockMode) = edit { settingsRepository.setBlockMode(mode) }

    /** Ticks or unticks an app in the list of the current block mode. */
    fun toggleListedPackage(packageName: String) = edit {
        when (settingsRepository.observeSettings().first().blockMode) {
            AppBlockMode.BLOCK_SELECTED -> settingsRepository.toggleBlockedPackage(packageName)
            AppBlockMode.ALLOW_ONLY_WHITELIST -> settingsRepository.toggleAllowedPackage(packageName)
        }
    }

    /** Sets an app's daily limit, or removes it when [minutes] is null. */
    fun setAppLimit(packageName: String, minutes: Int?) = edit {
        settingsRepository.setAppLimit(packageName, minutes)
        // Shows the lock straight away if today's use is already over the new limit.
        refresh()
    }

    /** Adds [schedule], or replaces the one with the same id. */
    fun saveSchedule(schedule: FocusSchedule) = edit { settingsRepository.saveSchedule(schedule) }

    /** Removes the schedule with this [id]. */
    fun deleteSchedule(id: String) = edit { settingsRepository.deleteSchedule(id) }

    /** Starts a focus session now, with a break between rounds. */
    fun startSession(focusMinutes: Int, breakMinutes: Int, rounds: Int) = edit {
        settingsRepository.setFocusSession(
            FocusSession(System.currentTimeMillis(), focusMinutes, breakMinutes, rounds),
        )
        // Makes the service pick up the new timer now instead of at its next poll.
        startTrackingService()
    }

    /** Ends the running focus session early. */
    fun endSession() = edit {
        settingsRepository.setFocusSession(null)
        startTrackingService()
    }

    /** Changes the home settings in one step. */
    fun updateHome(transform: (HomeSettings) -> HomeSettings) = edit { settingsRepository.updateHome(transform) }

    private fun startTrackingService() = FocusTrackingService.start(getApplication())
}
