package com.example.minimalphone.domain.repository

import com.example.minimalphone.domain.model.InstalledApp
import kotlinx.coroutines.flow.Flow

/** The apps on the phone, and which of them FocusLite may block. */
interface AppsRepository {
    /** Every app with a launcher icon, updated as apps are installed and removed. */
    fun observeLaunchableApps(): Flow<List<InstalledApp>>
    /** Every app with a launcher icon except FocusLite, sorted by name. */
    suspend fun getLaunchableApps(): List<InstalledApp>
    /** Launchable apps without essentials such as the dialer, which may never be blocked. */
    suspend fun getBlockableApps(): List<InstalledApp>
    /** Whether [packageName] is one of [getBlockableApps]. */
    suspend fun isBlockable(packageName: String): Boolean
    /** Whether [packageName] is a launcher, FocusLite included. */
    suspend fun isHomeApp(packageName: String): Boolean

    /** Whether [screenName], a class name, is the home screen of a launcher other than FocusLite. */
    suspend fun isOtherHomeScreen(packageName: String, screenName: String): Boolean

    /** The dialer, or the screen shown during a call. */
    suspend fun isCallApp(packageName: String): Boolean

    /** Null if the phone has no browser, or asks each time which one to use. */
    suspend fun defaultBrowser(): String?
    /** Phone, messages, camera and browser, where the phone has them. */
    suspend fun suggestFavourites(): List<String>
}
