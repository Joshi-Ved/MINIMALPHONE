package com.example.minimalphone.ui.home

import android.app.Application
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
import com.example.minimalphone.util.searchGoogle
import com.example.minimalphone.util.todayStamp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the home screen can say about today's screen time. */
sealed interface HomeUsage {
    /** Not read yet. */
    data object Loading : HomeUsage
    /** The user has not granted usage access. */
    data object NoAccess : HomeUsage
    /** Screen time today, in whole [minutes]. */
    data class Ready(val minutes: Int) : HomeUsage
}

/** Everything the home screen draws. [favourites] holds installed apps only. */
data class HomeUiState(
    val settings: FocusSettings,
    val apps: List<InstalledApp>,
    val favourites: List<InstalledApp>,
    val usage: HomeUsage,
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
        container.appsRepository.observeLaunchableApps(),
        suggestedFavourites,
        usage,
    ) { settings, apps, suggested, usage ->
        val byPackage = apps.associateBy { it.packageName }
        HomeUiState(
            settings = settings,
            apps = apps,
            favourites = (settings.home.favourites ?: suggested).mapNotNull(byPackage::get),
            usage = usage,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        FocusTrackingService.start(application)
    }

    /** Reads today's screen time again. */
    suspend fun refreshUsage() {
        val repository = container.usageRepository
        usage.value = if (repository.hasUsageAccessPermission()) {
            HomeUsage.Ready(repository.queryTodayUsage().totalForegroundMinutes)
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
