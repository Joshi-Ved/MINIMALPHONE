package com.example.minimalphone.ui.state

import com.example.minimalphone.domain.model.DailyRecord
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.domain.model.InstalledApp
import com.example.minimalphone.domain.model.UsageSnapshot
import com.example.minimalphone.util.todayStamp
import com.example.minimalphone.viewmodel.Screen

/** Which of the phone's own settings FocusLite still needs. */
data class SetupStatus(
    val usageAccess: Boolean = true,
    val coverApps: Boolean = true,
    /** Optional, unlike the others: it adds website blocking and uninstall protection. */
    val accessibility: Boolean = true,
    val notifications: Boolean = true,
    val defaultHome: Boolean = true,
)

/** Everything the app's own screens draw. */
data class AppUiState(
    val screen: Screen = Screen.TODAY,
    val settings: FocusSettings = FocusSettings(),
    val apps: List<InstalledApp> = emptyList(),
    /** [apps] without essentials like the dialer, which may never be blocked. */
    val blockableApps: List<InstalledApp> = emptyList(),
    val suggestedFavourites: List<String> = emptyList(),
    val setup: SetupStatus = SetupStatus(),
    /** Null until the first reading arrives. */
    val usage: UsageSnapshot? = null,
    val history: List<DailyRecord> = emptyList(),
    /** Null while loading. */
    val weekByPackage: Map<String, Long>? = null,
) {
    /** Whether [packageName] may get a limit, or a different one: not an essential app, and not locked now. */
    fun canLimit(packageName: String): Boolean =
        blockableApps.any { it.packageName == packageName } && !settings.isLockedOn(todayStamp(), packageName)

    /** The name of an app, or its package name if it is no longer installed. */
    fun labelOf(packageName: String): String =
        apps.firstOrNull { it.packageName == packageName }?.label ?: packageName
}
