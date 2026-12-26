package com.example.minimalphone.ui

import androidx.compose.runtime.Composable
import com.example.minimalphone.ui.components.LinkRow
import com.example.minimalphone.ui.components.Section
import com.example.minimalphone.ui.components.SwitchRow
import com.example.minimalphone.ui.components.TabScreen
import com.example.minimalphone.ui.state.AppUiState
import com.example.minimalphone.util.formatMinutes
import com.example.minimalphone.util.todayStamp
import com.example.minimalphone.viewmodel.FocusViewModel
import com.example.minimalphone.viewmodel.Screen

/** The Settings tab. */
@Composable
fun SettingsScreen(state: AppUiState, viewModel: FocusViewModel) {
    val settings = state.settings
    val changeAccessibility = rememberAccessibilityRequest(
        isOn = state.setup.accessibility,
        onOpenSettings = viewModel::openAccessibilitySettings,
        onTurnOff = viewModel::turnOffAccessibility,
    )

    TabScreen("Settings") {
        Section(title = "Home screen") {
            LinkRow(
                title = "Clock",
                value = settings.home.clockStyle.label,
                onClick = { viewModel.open(Screen.CLOCK) },
            )
            LinkRow(
                title = "Switch home screen",
                value = if (state.setup.defaultHome) "FocusLite" else "System",
                onClick = { viewModel.open(Screen.HOME_SWITCH) },
            )
            LinkRow(
                title = "Favourites and gestures",
                onClick = { viewModel.open(Screen.HOME_SETUP) },
            )
        }

        Section(title = "Limits") {
            LinkRow(
                title = "Daily limit",
                value = formatMinutes(settings.dailyLimitMinutes),
                onClick = { viewModel.open(Screen.SET_LIMIT) },
            )
            SwitchRow(
                title = "Lock at the daily limit",
                subtitle = "Blocks only your distracting apps. You can raise the limit at any time.",
                checked = settings.lockModeEnabled,
                onCheckedChange = viewModel::setLockModeEnabled,
            )
            LinkRow(
                title = "App limits",
                subtitle = "An app locks until midnight when its time runs out",
                value = if (settings.appLimits.isEmpty()) "None" else settings.appLimits.size.toString(),
                onClick = { viewModel.open(Screen.APP_LIMITS) },
            )
        }

        Section(title = "While an app is locked") {
            val locked = settings.hasLocksOn(todayStamp())
            SwitchRow(
                title = "Prevent uninstalling",
                subtitle = when {
                    !state.setup.accessibility -> "Needs accessibility access, which is off"
                    locked && settings.protectLocks -> "On until midnight, because an app is locked"
                    else -> "Keeps the locked app and FocusLite installed until midnight"
                },
                checked = settings.protectLocks,
                onCheckedChange = viewModel::setProtectLocks,
            )
        }

        Section(title = "Distracting apps") {
            LinkRow(
                title = "Choose apps",
                value = distractingSummary(settings),
                onClick = { viewModel.open(Screen.BLOCK_LIST) },
            )
            SwitchRow(
                title = "Pause before opening",
                subtitle = "Ten seconds to breathe and reconsider",
                checked = settings.pauseEnabled,
                onCheckedChange = viewModel::setPauseEnabled,
            )
            LinkRow(
                title = "Schedules",
                subtitle = "Block them at set times, such as bedtime",
                value = settings.schedules.count { it.enabled }.let { if (it == 0) "Off" else "$it on" },
                onClick = { viewModel.open(Screen.SCHEDULES) },
            )
            SwitchRow(
                title = "Premium: always block",
                subtitle = "Keeps distracting apps blocked all the time",
                checked = settings.premiumEnabled,
                onCheckedChange = viewModel::setPremiumEnabled,
            )
        }

        Section(title = "Permissions") {
            LinkRow("Usage access", viewModel::openUsageAccessSettings, value = onOff(state.setup.usageAccess))
            LinkRow(
                title = "Cover blocked apps",
                subtitle = "If a payment app objects, turn this off. You then get a notification instead.",
                value = onOff(state.setup.coverApps),
                onClick = viewModel::openCoverAppsSettings,
            )
            LinkRow(
                title = "Accessibility",
                subtitle = "Optional. Payment apps may refuse to pay while it is on.",
                value = onOff(state.setup.accessibility),
                onClick = changeAccessibility,
            )
            LinkRow("Notifications", viewModel::openNotificationSettings, value = onOff(state.setup.notifications))
        }
    }
}

private fun onOff(on: Boolean) = if (on) "On" else "Off"
