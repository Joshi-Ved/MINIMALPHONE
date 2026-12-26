package com.example.minimalphone.service

import android.content.Context
import android.view.accessibility.AccessibilityNodeInfo
import com.example.minimalphone.R
import com.example.minimalphone.domain.repository.AppsRepository
import com.example.minimalphone.domain.repository.SettingsRepository
import com.example.minimalphone.domain.usecase.RemovalCheck
import com.example.minimalphone.domain.usecase.RemovalCheck.Source
import com.example.minimalphone.util.todayStamp
import kotlinx.coroutines.flow.first

/** While an app is locked for the day, spots attempts to remove it or FocusLite. */
class RemovalGuard(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val appsRepository: AppsRepository,
) {
    private val ownLabel = context.getString(R.string.app_name)

    private val check by lazy {
        RemovalCheck(
            ownLabel = ownLabel,
            // The first sentence is enough, as some phones shorten the rest.
            ownServiceDescription = context.getString(R.string.accessibility_description).substringBefore('.'),
            uninstallWord = settingsWord("uninstall_text", "Uninstall"),
            forceStopWord = settingsWord("force_stop", "Force stop"),
            clearStorageWord = settingsWord("clear_user_data_text", "Clear storage"),
        )
    }

    private fun sourceOf(packageName: String): Source? = when (packageName) {
        in INSTALLERS -> Source.INSTALLER
        in SETTINGS -> Source.SETTINGS
        PLAY_STORE -> Source.OTHER
        else -> null
    }

    /** System screens worth watching for as long as they are open. */
    fun isWatched(packageName: String): Boolean = sourceOf(packageName) != null

    /** Whether there is anything to guard: an app is locked today and the user has not turned this off. */
    suspend fun isOn(): Boolean {
        val settings = settingsRepository.observeSettings().first()
        return settings.protectLocks && settings.hasLocksOn(todayStamp())
    }

    /** Returns the package that [root] is about to remove or switch off, or null. */
    suspend fun packageBeingRemoved(root: AccessibilityNodeInfo, screenName: String): String? {
        val packageName = root.packageName?.toString() ?: return null
        val source = sourceOf(packageName) ?: Source.OTHER.takeIf { appsRepository.isHomeApp(packageName) }
            ?: return null
        val settings = settingsRepository.observeSettings().first()
        val today = todayStamp()
        val locked = appsRepository.getLaunchableApps().filter { settings.isLockedOn(today, it.packageName) }
        val label = check.appBeingRemoved(source, screenName, ScreenReader.texts(root), locked.map { it.label }.toSet())
            ?: return null
        return locked.firstOrNull { it.label == label }?.packageName ?: context.packageName
    }

    /** Uses the words from the phone's own settings app, so this works in every language. */
    private fun settingsWord(name: String, fallback: String): String = runCatching {
        val resources = context.packageManager.getResourcesForApplication("com.android.settings")
        resources.getString(resources.getIdentifier(name, "string", "com.android.settings"))
    }.getOrDefault(fallback)

    private companion object {
        const val PLAY_STORE = "com.android.vending"
        val INSTALLERS = setOf(
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            "com.samsung.android.packageinstaller",
            "com.miui.packageinstaller",
        )
        // Samsung keeps its accessibility pages in a separate app.
        val SETTINGS = setOf("com.android.settings", "com.samsung.accessibility")
    }
}
