package com.example.minimalphone.domain.model

import android.os.SystemClock
import com.example.minimalphone.domain.usecase.HomeCommitment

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
    /** The day [lockedPackages] applies to. */
    val lockedDay: String = "",
    val lockedPackages: Set<String> = emptySet(),
    /**
     * When each lock ends, by [SystemClock.elapsedRealtime]. That clock ignores changes to the date, so
     * moving the date does not end a lock. It starts again with the phone, so this is empty after a restart.
     */
    val heldLocks: Map<String, Long> = emptyMap(),
    /** While an app is locked, stops it and FocusLite from being removed. */
    val protectLocks: Boolean = true,
    val pauseEnabled: Boolean = false,
    val schedules: List<FocusSchedule> = emptyList(),
    val focusSession: FocusSession? = null,
    val home: HomeSettings = HomeSettings(),
    /** When FocusLite became the home screen, or null if it is not. */
    val homeSinceMillis: Long? = null,
    /** When the first home day ends, by the same clock as [heldLocks], or null after a restart. */
    val homeHeldUntil: Long? = null,
) {
    /** Whether any rule could block an app. If not, there is no need to watch which one is open. */
    val canBlock: Boolean
        get() = appLimits.isNotEmpty() || lockedPackages.isNotEmpty() || blockedPackages.isNotEmpty() ||
            blockMode == AppBlockMode.ALLOW_ONLY_WHITELIST

    /** Whether any app counts as distracting, so that sessions, schedules and the pause have something to block. */
    val hasDistractingApps: Boolean
        get() = blockMode == AppBlockMode.ALLOW_ONLY_WHITELIST || blockedPackages.isNotEmpty()

    /** Whether any app is locked on [day], a date such as "2026-01-31". */
    fun hasLocksOn(day: String): Boolean =
        lockedDay == day && lockedPackages.isNotEmpty() || heldLocks.keys.any(::isHeld)

    /** Whether [packageName] is locked on [day], a date such as "2026-01-31". */
    fun isLockedOn(day: String, packageName: String): Boolean =
        lockedDay == day && packageName in lockedPackages || isHeld(packageName)

    private fun isHeld(packageName: String): Boolean =
        heldLocks[packageName]?.let { SystemClock.elapsedRealtime() < it } ?: false

    /** When FocusLite may be replaced as the home screen, or null if that is allowed at [nowMillis]. */
    fun homeKeptUntil(nowMillis: Long = System.currentTimeMillis()): Long? {
        val heldFor = homeHeldUntil?.let { it - SystemClock.elapsedRealtime() } ?: 0L
        if (heldFor > 0L) return nowMillis + heldFor
        return homeSinceMillis?.takeIf { HomeCommitment.isActive(it, nowMillis) }?.let(HomeCommitment::endsAt)
    }

    /** Apps that the daily limit, focus sessions, schedules and the breathing pause apply to. */
    fun isDistracting(packageName: String): Boolean = when (blockMode) {
        AppBlockMode.BLOCK_SELECTED -> packageName in blockedPackages
        AppBlockMode.ALLOW_ONLY_WHITELIST -> packageName !in allowedPackages
    }
}
