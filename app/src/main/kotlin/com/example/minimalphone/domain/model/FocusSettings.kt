package com.example.minimalphone.domain.model

/** Everything the user has chosen, plus today's locks and any running session. */
data class FocusSettings(
    val dailyLimitMinutes: Int = 120,
    val lockModeEnabled: Boolean = true,
    val premiumEnabled: Boolean = false,
    val blockMode: AppBlockMode = AppBlockMode.BLOCK_SELECTED,
    val blockedPackages: Set<String> = emptySet(),
    val allowedPackages: Set<String> = emptySet(),
    val lastResetDate: String = "",
    /** Daily minutes allowed per package. */
    val appLimits: Map<String, Int> = emptyMap(),
    /** The day [lockedPackages] applies to. Locks lapse by themselves once the date moves on. */
    val lockedDay: String = "",
    val lockedPackages: Set<String> = emptySet(),
    /** While an app is locked, stops it and FocusLite from being removed. */
    val protectLocks: Boolean = true,
    val pauseEnabled: Boolean = false,
    val schedules: List<FocusSchedule> = emptyList(),
    val focusSession: FocusSession? = null,
    val home: HomeSettings = HomeSettings(),
    /** When FocusLite became the home screen, or null if it is not. */
    val homeSinceMillis: Long? = null,
) {
    /** Whether any app is locked on [day], a date such as "2026-01-31". */
    fun hasLocksOn(day: String): Boolean = lockedDay == day && lockedPackages.isNotEmpty()

    /** Whether [packageName] is locked on [day], a date such as "2026-01-31". */
    fun isLockedOn(day: String, packageName: String): Boolean =
        lockedDay == day && packageName in lockedPackages

    /** Apps that the daily limit, focus sessions, schedules and the breathing pause apply to. */
    fun isDistracting(packageName: String): Boolean = when (blockMode) {
        AppBlockMode.BLOCK_SELECTED -> packageName in blockedPackages
        AppBlockMode.ALLOW_ONLY_WHITELIST -> packageName !in allowedPackages
    }
}
