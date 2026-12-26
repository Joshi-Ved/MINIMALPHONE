package com.example.minimalphone.ui

import androidx.compose.runtime.Composable
import com.example.minimalphone.ui.components.LinkRow
import com.example.minimalphone.ui.components.Section
import com.example.minimalphone.ui.components.SwitchRow
import com.example.minimalphone.ui.components.TabScreen
import com.example.minimalphone.ui.state.AppUiState
import com.example.minimalphone.util.todayStamp
import com.example.minimalphone.viewmodel.FocusViewModel
import com.example.minimalphone.viewmodel.Screen

/** The Settings tab: the home screen, protection of locks, and permissions. */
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
                title = "Switch home screen",
                value = if (state.setup.defaultHome) "FocusLite" else "System",
                onClick = { viewModel.open(Screen.HOME_SWITCH) },
            )
            LinkRow(
                title = "Clock",
                value = settings.home.clockStyle.label,
                onClick = { viewModel.open(Screen.CLOCK) },
            )
            LinkRow(
                title = "Favourites, wallpaper and gestures",
                onClick = { viewModel.open(Screen.HOME_SETUP) },
            )
        }

        Section(title = "While an app is locked") {
            val locked = settings.hasLocksOn(todayStamp())
            if (state.setup.accessibility) {
                SwitchRow(
                    title = "Prevent uninstalling",
                    subtitle = if (locked && settings.protectLocks) {
                        "On until midnight, because an app is locked"
                    } else {
                        "Keeps the locked app and FocusLite installed until midnight"
                    },
                    checked = settings.protectLocks,
                    onCheckedChange = viewModel::setProtectLocks,
                )
            } else {
                // A switch would look on while doing nothing.
                LinkRow(
                    title = "Prevent uninstalling",
                    subtitle = "Needs accessibility access",
                    value = "Off",
                    onClick = changeAccessibility,
                )
            }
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
