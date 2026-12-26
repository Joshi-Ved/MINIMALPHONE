package com.example.minimalphone.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.minimalphone.viewmodel.FocusViewModel
import com.example.minimalphone.viewmodel.Screen
import kotlinx.coroutines.delay

private const val REFRESH_MILLIS = 15_000L

/** Shows the current screen with the tab bar, and refreshes the data while the app is open. */
@Composable
fun AppNavigation(viewModel: FocusViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    // Refreshes straight away on returning from a system settings page, then every 15 seconds.
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                viewModel.refresh()
                delay(REFRESH_MILLIS)
            }
        }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Box(Modifier.weight(1f)) {
            when (state.screen) {
                Screen.TODAY -> DashboardScreen(state, viewModel)
                Screen.FOCUS -> FocusScreen(
                    state = state,
                    onStart = viewModel::startSession,
                    onEnd = viewModel::endSession,
                    onOpen = viewModel::open,
                    onPauseChange = viewModel::setPauseEnabled,
                    onAlwaysBlockChange = viewModel::setPremiumEnabled,
                )
                Screen.STATS -> StatsScreen(
                    state = state,
                    onLoadWeek = viewModel::loadWeek,
                    onSetLimit = viewModel::setAppLimit,
                    onOpenUsageAccess = viewModel::openUsageAccessSettings,
                )
                Screen.SETTINGS -> SettingsScreen(state, viewModel)

                Screen.SET_LIMIT -> SetLimitScreen(
                    currentLimitMinutes = state.settings.dailyLimitMinutes,
                    onSave = viewModel::saveDailyLimit,
                    onBack = viewModel::back,
                )
                Screen.APP_LIMITS -> AppLimitsScreen(
                    state = state,
                    onSetLimit = viewModel::setAppLimit,
                    onBack = viewModel::back,
                )
                Screen.BLOCK_LIST -> AppSelectionScreen(
                    apps = state.blockableApps,
                    settings = state.settings,
                    onTogglePackage = viewModel::toggleListedPackage,
                    onModeChanged = viewModel::setBlockMode,
                    onBack = viewModel::back,
                )
                Screen.SCHEDULES -> SchedulesScreen(
                    settings = state.settings,
                    onSave = viewModel::saveSchedule,
                    onDelete = viewModel::deleteSchedule,
                    onBack = viewModel::back,
                )
                Screen.HOME_SETUP -> HomeSetupScreen(state, viewModel)
                Screen.HOME_SWITCH -> HomeSwitchScreen(state, viewModel::openHomeAppSettings, viewModel::back)
                Screen.CLOCK -> ClockPickerScreen(
                    home = state.settings.home,
                    onUpdate = viewModel::updateHome,
                    onBack = viewModel::back,
                )
                Screen.FAVOURITES -> FavouritesScreen(
                    state = state,
                    onUpdate = viewModel::updateHome,
                    onBack = viewModel::back,
                )
                Screen.SWIPE_LEFT -> SwipeAppScreen(
                    title = "Swipe left opens",
                    apps = state.apps,
                    selected = state.settings.home.swipeLeftPackage,
                    onSelect = { choice -> viewModel.updateHome { it.copy(swipeLeftPackage = choice) } },
                    onBack = viewModel::back,
                )
                Screen.SWIPE_RIGHT -> SwipeAppScreen(
                    title = "Swipe right opens",
                    apps = state.apps,
                    selected = state.settings.home.swipeRightPackage,
                    onSelect = { choice -> viewModel.updateHome { it.copy(swipeRightPackage = choice) } },
                    onBack = viewModel::back,
                )
            }
        }
        if (state.screen.isTab) {
            BackHandler(enabled = state.screen != Screen.TODAY, onBack = viewModel::back)
            TabBar(state.screen, onSelect = viewModel::open)
        }
    }
}

@Composable
private fun TabBar(current: Screen, onSelect: (Screen) -> Unit) {
    HorizontalDivider()
    Row(Modifier.fillMaxWidth().selectableGroup()) {
        listOf(
            Screen.TODAY to "Today",
            Screen.FOCUS to "Focus",
            Screen.STATS to "Stats",
            Screen.SETTINGS to "Settings",
        ).forEach { (screen, label) ->
            val selected = screen == current
            Box(
                modifier = Modifier
                    .weight(1f)
                    .selectable(selected = selected, role = Role.Tab) { onSelect(screen) }
                    .heightIn(min = 56.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Box(
                        Modifier.align(Alignment.TopCenter).size(width = 32.dp, height = 3.dp)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    ),
                    color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}
