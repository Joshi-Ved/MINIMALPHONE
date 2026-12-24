package com.example.minimalphone.data.datasource

import android.content.Context
import android.text.format.DateFormat
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.example.minimalphone.domain.model.AppBlockMode
import com.example.minimalphone.domain.model.ClockStyle
import com.example.minimalphone.domain.model.FocusSchedule
import com.example.minimalphone.domain.model.FocusSession
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.domain.model.HomeSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Every setting, kept in one DataStore file on the phone. Writes throw an IOException if the disk is full. */
class SettingsDataSource(private val context: Context) {

    private val dataStore = PreferenceDataStoreFactory.create(
        // A damaged file would otherwise crash the app, and so the home screen, at every start.
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    ) {
        context.preferencesDataStoreFile("focuslite_settings")
    }

    private object Keys {
        val DAILY_LIMIT_MINUTES = intPreferencesKey("daily_limit_minutes")
        val LOCK_MODE_ENABLED = booleanPreferencesKey("lock_mode_enabled")
        val PREMIUM_ENABLED = booleanPreferencesKey("premium_enabled")
        val BLOCK_MODE = stringPreferencesKey("block_mode")
        val BLOCKED_PACKAGES = stringSetPreferencesKey("blocked_packages")
        val ALLOWED_PACKAGES = stringSetPreferencesKey("allowed_packages")
        val LAST_RESET_DATE = stringPreferencesKey("last_reset_date")

        val APP_LIMITS = stringSetPreferencesKey("app_limits")
        val LOCKED_DAY = stringPreferencesKey("locked_day")
        val LOCKED_PACKAGES = stringSetPreferencesKey("locked_packages")
        val PROTECT_LOCKS = booleanPreferencesKey("protect_locks")
        val HOME_SINCE = longPreferencesKey("home_since")
        val PAUSE_ENABLED = booleanPreferencesKey("pause_enabled")
        val SCHEDULES = stringSetPreferencesKey("schedules")

        val SESSION_STARTED_AT = longPreferencesKey("session_started_at")
        val SESSION_FOCUS_MINUTES = intPreferencesKey("session_focus_minutes")
        val SESSION_BREAK_MINUTES = intPreferencesKey("session_break_minutes")
        val SESSION_ROUNDS = intPreferencesKey("session_rounds")

        val CLOCK_STYLE = stringPreferencesKey("clock_style")
        val CLOCK_24_HOUR = booleanPreferencesKey("clock_24_hour")
        val CLOCK_SECONDS = booleanPreferencesKey("clock_seconds")
        val CLOCK_DATE = booleanPreferencesKey("clock_date")
        val FAVOURITES = stringPreferencesKey("favourites")
        val SWIPE_LEFT = stringPreferencesKey("swipe_left_package")
        val SWIPE_RIGHT = stringPreferencesKey("swipe_right_package")
        val DOUBLE_TAP_LOCK = booleanPreferencesKey("double_tap_lock")
        val SHOW_WALLPAPER = booleanPreferencesKey("show_wallpaper")
    }

    /** The current settings, and again after each change. Missing or unreadable values become their defaults. */
    fun observeSettings(): Flow<FocusSettings> {
        return dataStore.data.map { preferences ->
            FocusSettings(
                dailyLimitMinutes = (preferences[Keys.DAILY_LIMIT_MINUTES] ?: 120).coerceAtLeast(1),
                lockModeEnabled = preferences[Keys.LOCK_MODE_ENABLED] ?: true,
                premiumEnabled = preferences[Keys.PREMIUM_ENABLED] ?: false,
                blockMode = runCatching {
                    AppBlockMode.valueOf(preferences[Keys.BLOCK_MODE] ?: AppBlockMode.BLOCK_SELECTED.name)
                }.getOrDefault(AppBlockMode.BLOCK_SELECTED),
                blockedPackages = preferences[Keys.BLOCKED_PACKAGES] ?: emptySet(),
                allowedPackages = preferences[Keys.ALLOWED_PACKAGES] ?: emptySet(),
                lastResetDate = preferences[Keys.LAST_RESET_DATE] ?: "",
                appLimits = readAppLimits(preferences),
                lockedDay = preferences[Keys.LOCKED_DAY] ?: "",
                lockedPackages = preferences[Keys.LOCKED_PACKAGES] ?: emptySet(),
                protectLocks = preferences[Keys.PROTECT_LOCKS] ?: true,
                homeSinceMillis = preferences[Keys.HOME_SINCE],
                pauseEnabled = preferences[Keys.PAUSE_ENABLED] ?: false,
                schedules = readSchedules(preferences),
                focusSession = readSession(preferences),
                home = readHome(preferences),
            )
        }
    }

    private fun readAppLimits(preferences: Preferences): Map<String, Int> =
        preferences[Keys.APP_LIMITS].orEmpty().mapNotNull { entry ->
            val minutes = entry.substringAfter('=', "").toIntOrNull() ?: return@mapNotNull null
            entry.substringBefore('=') to minutes
        }.toMap()

    private fun readSchedules(preferences: Preferences): List<FocusSchedule> =
        preferences[Keys.SCHEDULES].orEmpty()
            .mapNotNull(FocusSchedule::decode)
            .sortedWith(compareBy({ it.startMinute }, { it.id }))

    private fun readSession(preferences: Preferences): FocusSession? {
        return FocusSession(
            startedAtMillis = preferences[Keys.SESSION_STARTED_AT] ?: return null,
            focusMinutes = preferences[Keys.SESSION_FOCUS_MINUTES] ?: return null,
            breakMinutes = preferences[Keys.SESSION_BREAK_MINUTES] ?: return null,
            rounds = preferences[Keys.SESSION_ROUNDS] ?: return null,
        )
    }

    private fun readHome(preferences: Preferences) = HomeSettings(
        clockStyle = ClockStyle.entries.firstOrNull { it.name == preferences[Keys.CLOCK_STYLE] }
            ?: ClockStyle.DIGITAL_THIN,
        use24Hour = preferences[Keys.CLOCK_24_HOUR] ?: DateFormat.is24HourFormat(context),
        showSeconds = preferences[Keys.CLOCK_SECONDS] ?: false,
        showDate = preferences[Keys.CLOCK_DATE] ?: true,
        favourites = preferences[Keys.FAVOURITES]?.split(",")?.filter(String::isNotEmpty),
        swipeLeftPackage = preferences[Keys.SWIPE_LEFT],
        swipeRightPackage = preferences[Keys.SWIPE_RIGHT],
        doubleTapToLock = preferences[Keys.DOUBLE_TAP_LOCK] ?: false,
        showWallpaper = preferences[Keys.SHOW_WALLPAPER] ?: true,
    )

    /**
     * Sets or (with null) removes an app's daily limit. An app already locked on [today] is left
     * alone: the lock has no way out until midnight, and this is where that rule is enforced.
     */
    suspend fun setAppLimit(packageName: String, minutes: Int?, today: String) {
        dataStore.edit { preferences ->
            if (packageName in lockedOn(preferences, today)) return@edit
            val limits = readAppLimits(preferences).toMutableMap()
            if (minutes == null) limits.remove(packageName) else limits[packageName] = minutes
            preferences[Keys.APP_LIMITS] = limits.map { (name, limit) -> "$name=$limit" }.toSet()
        }
    }

    /** Adds [packages] to the apps locked on [today]. Locks from any other day are dropped. */
    suspend fun lockPackages(packages: Set<String>, today: String) {
        dataStore.edit { preferences ->
            preferences[Keys.LOCKED_PACKAGES] = lockedOn(preferences, today) + packages
            preferences[Keys.LOCKED_DAY] = today
        }
    }

    private fun lockedOn(preferences: Preferences, day: String): Set<String> =
        if (preferences[Keys.LOCKED_DAY] == day) preferences[Keys.LOCKED_PACKAGES].orEmpty() else emptySet()

    /** Cannot be turned off while an app is locked, as that would be a way out of the lock. */
    suspend fun setProtectLocks(enabled: Boolean, today: String) {
        dataStore.edit { preferences ->
            if (enabled || lockedOn(preferences, today).isEmpty()) preferences[Keys.PROTECT_LOCKS] = enabled
        }
    }

    /** Saves when FocusLite became the home screen, or null if it is not. */
    suspend fun setHomeSince(millis: Long?) {
        dataStore.edit { preferences -> preferences.put(Keys.HOME_SINCE, millis) }
    }

    /** Turns the breathing pause before distracting apps on or off. */
    suspend fun setPauseEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[Keys.PAUSE_ENABLED] = enabled
        }
    }

    /** Adds [schedule], or replaces the one with the same id. */
    suspend fun saveSchedule(schedule: FocusSchedule) = editSchedules { all ->
        all.filterNot { it.id == schedule.id } + schedule
    }

    /** Removes the schedule with this [id], if there is one. */
    suspend fun deleteSchedule(id: String) = editSchedules { all -> all.filterNot { it.id == id } }

    private suspend fun editSchedules(transform: (List<FocusSchedule>) -> List<FocusSchedule>) {
        dataStore.edit { preferences ->
            preferences[Keys.SCHEDULES] = transform(readSchedules(preferences)).map { it.encode() }.toSet()
        }
    }

    /** Saves the running session, or removes it when [session] is null. */
    suspend fun setFocusSession(session: FocusSession?) {
        dataStore.edit { preferences ->
            preferences.put(Keys.SESSION_STARTED_AT, session?.startedAtMillis)
            preferences.put(Keys.SESSION_FOCUS_MINUTES, session?.focusMinutes)
            preferences.put(Keys.SESSION_BREAK_MINUTES, session?.breakMinutes)
            preferences.put(Keys.SESSION_ROUNDS, session?.rounds)
        }
    }

    /** Changes the home settings in one step, so changes made at the same moment are not lost. */
    suspend fun updateHome(transform: (HomeSettings) -> HomeSettings) {
        dataStore.edit { preferences ->
            val home = transform(readHome(preferences))
            preferences[Keys.CLOCK_STYLE] = home.clockStyle.name
            preferences[Keys.CLOCK_24_HOUR] = home.use24Hour
            preferences[Keys.CLOCK_SECONDS] = home.showSeconds
            preferences[Keys.CLOCK_DATE] = home.showDate
            preferences[Keys.DOUBLE_TAP_LOCK] = home.doubleTapToLock
            preferences[Keys.SHOW_WALLPAPER] = home.showWallpaper
            preferences.put(Keys.FAVOURITES, home.favourites?.joinToString(","))
            preferences.put(Keys.SWIPE_LEFT, home.swipeLeftPackage)
            preferences.put(Keys.SWIPE_RIGHT, home.swipeRightPackage)
        }
    }

    private fun <T> MutablePreferences.put(key: Preferences.Key<T>, value: T?) {
        if (value == null) remove(key) else set(key, value)
    }

    /** Saves the daily limit for all apps together, in minutes. */
    suspend fun updateDailyLimit(minutes: Int) {
        dataStore.edit { preferences ->
            preferences[Keys.DAILY_LIMIT_MINUTES] = minutes
        }
    }

    /** Turns blocking at the daily limit on or off. */
    suspend fun setLockModeEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[Keys.LOCK_MODE_ENABLED] = enabled
        }
    }

    /** Turns "always block distracting apps" on or off. */
    suspend fun setPremiumEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[Keys.PREMIUM_ENABLED] = enabled
        }
    }

    /** Chooses whether the ticked apps are the blocked ones or the only allowed ones. */
    suspend fun setBlockMode(mode: AppBlockMode) {
        dataStore.edit { preferences ->
            preferences[Keys.BLOCK_MODE] = mode.name
        }
    }

    /** Replaces the list used by [AppBlockMode.BLOCK_SELECTED]. */
    suspend fun setBlockedPackages(packages: Set<String>) {
        dataStore.edit { preferences ->
            preferences[Keys.BLOCKED_PACKAGES] = packages
        }
    }

    /** Replaces the list used by [AppBlockMode.ALLOW_ONLY_WHITELIST]. */
    suspend fun setAllowedPackages(packages: Set<String>) {
        dataStore.edit { preferences ->
            preferences[Keys.ALLOWED_PACKAGES] = packages
        }
    }

    /** Saves the day the midnight alarm last ran. Nothing reads this yet. */
    suspend fun setDailyResetStamp(dateStamp: String) {
        dataStore.edit { preferences ->
            preferences[Keys.LAST_RESET_DATE] = dateStamp
        }
    }

    /** Forgets the day saved by [setDailyResetStamp]. */
    suspend fun clearDailyResetStamp() {
        dataStore.edit { preferences ->
            preferences[Keys.LAST_RESET_DATE] = ""
        }
    }
}
