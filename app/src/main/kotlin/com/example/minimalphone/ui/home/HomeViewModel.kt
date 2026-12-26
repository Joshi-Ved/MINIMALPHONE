package com.example.minimalphone.ui.home

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.minimalphone.appContainer
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.domain.model.InstalledApp
import com.example.minimalphone.service.FocusAccessibilityService
import com.example.minimalphone.service.FocusTrackingService
import com.example.minimalphone.ui.block.BlockActivity
import com.example.minimalphone.util.launchApp
import com.example.minimalphone.util.openSettingsPage
import com.example.minimalphone.util.saveOrWarn
import com.example.minimalphone.util.searchGoogle
import com.example.minimalphone.util.todayStamp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the home screen can say about today's screen time. */
sealed interface HomeUsage {
    /** Not read yet. */
    data object Loading : HomeUsage
    /** The user has not granted usage access. */
    data object NoAccess : HomeUsage
    /** Screen time today, in whole [minutes], and [byApp] in minutes per package. */
    data class Ready(val minutes: Int, val byApp: Map<String, Int> = emptyMap()) : HomeUsage
}

/** Everything the home screen draws. [favourites] holds installed apps only. */
data class HomeUiState(
    val settings: FocusSettings,
    val apps: List<InstalledApp>,
    val favourites: List<InstalledApp>,
    val usage: HomeUsage,
    /** The apps that may get a limit. Leaves out essentials like the dialer. */
    val blockable: Set<String> = emptySet(),
    /** Whether FocusLite has accessibility access, which some protections need. */
    val accessibility: Boolean = false,
) {
    /** Whether [packageName] is locked for today. */
    fun isLocked(packageName: String) = settings.isLockedOn(todayStamp(), packageName)
}

/** State and actions of the home screen. */
class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val container = application.appContainer
    private val usage = MutableStateFlow<HomeUsage>(HomeUsage.Loading)
    private val suggestedFavourites = flow { emit(container.appsRepository.suggestFavourites()) }

    /** Null until settings have loaded, so the wrong clock never flashes up first. */
    val uiState: StateFlow<HomeUiState?> = combine(
        container.settingsRepository.observeSettings(),
        container.appsRepository.observeLaunchableApps().map { it to container.appsRepository.getBlockableApps() },
        suggestedFavourites,
        usage,
    ) { settings, (apps, blockable), suggested, usage ->
        val byPackage = apps.associateBy { it.packageName }
        HomeUiState(
            settings = settings,
            apps = apps,
            favourites = (settings.home.favourites ?: suggested).mapNotNull(byPackage::get),
            usage = usage,
            blockable = blockable.map { it.packageName }.toSet(),
            accessibility = FocusAccessibilityService.isEnabled(application),
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        FocusTrackingService.start(application)
    }

    /** Reads today's screen time again. */
    suspend fun refreshUsage() {
        val repository = container.usageRepository
        usage.value = if (repository.hasUsageAccessPermission()) {
            val today = repository.queryTodayUsage()
            HomeUsage.Ready(today.totalForegroundMinutes, today.usageByPackage.mapValues { today.minutesFor(it.key) })
        } else {
            HomeUsage.NoAccess
        }
    }

    /** Applies the blocking rules first, so they work here even without the accessibility service. */
    fun openApp(packageName: String) {
        viewModelScope.launch {
            if (!showBlock(packageName)) getApplication<Application>().launchApp(packageName)
        }
    }

    /** Adds an app to the favourites, or removes it. */
    fun toggleFavourite(packageName: String) = edit {
        val installed = container.appsRepository.getLaunchableApps().map { it.packageName }.toSet()
        val suggested = container.appsRepository.suggestFavourites()
        container.settingsRepository.updateHome { it.withFavouriteToggled(packageName, suggested, installed) }
    }

    /** Sets an app's daily limit, or removes it when [minutes] is null. Locks the app now if it is over already. */
    fun setAppLimit(packageName: String, minutes: Int?) = edit {
        val repository = container.settingsRepository
        repository.setAppLimit(packageName, minutes)
        if (container.usageRepository.hasUsageAccessPermission()) {
            container.focusGuard.lockAppsOverLimit(repository.observeSettings().first(), container.usageRepository.queryTodayUsage())
        }
    }

    /** Opens Android's page about an app, where it can be uninstalled. */
    fun openAppInfo(packageName: String) = getApplication<Application>().openSettingsPage(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
    )

    private fun edit(change: suspend () -> Unit) {
        viewModelScope.launch { getApplication<Application>().saveOrWarn(change) }
    }

    /** Searches Google for [query] in the default browser, unless that browser is blocked right now. */
    fun searchWeb(query: String) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val browser = container.appsRepository.defaultBrowser()
            if (browser != null && showBlock(browser)) return@launch
            if (!context.searchGoogle(query, browser)) {
                Toast.makeText(context, "No browser found to search with", Toast.LENGTH_LONG).show()
            }
        }
    }

    /** Returns true, after showing why, if the app may not be used right now. */
    private suspend fun showBlock(packageName: String): Boolean {
        val block = container.focusGuard.check(packageName, isOpening = true).block ?: return false
        val context = getApplication<Application>()
        context.startActivity(BlockActivity.intent(context, packageName, block))
        return true
    }

    /** Returns false if the accessibility service, which does the locking, is off. */
    fun lockPhone(): Boolean = FocusAccessibilityService.lockScreen()
}
