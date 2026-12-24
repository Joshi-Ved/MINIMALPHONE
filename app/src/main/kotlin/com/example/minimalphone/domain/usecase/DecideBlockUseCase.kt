package com.example.minimalphone.domain.usecase

import com.example.minimalphone.domain.model.BlockKind
import com.example.minimalphone.domain.model.BlockReason
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.domain.model.PhaseKind
import com.example.minimalphone.domain.model.UsageSnapshot
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Decides whether an app may be used right now, strictest rule first.
 *
 * This has no Android dependencies, so every rule can be unit tested. The caller must filter out
 * essential apps (dialer, launcher, system settings) beforehand.
 */
class DecideBlockUseCase {
    /** Returns the strictest rule that blocks [packageName] at [now], or null if it may be used. */
    operator fun invoke(
        settings: FocusSettings,
        packageName: String,
        usage: UsageSnapshot,
        now: LocalDateTime,
        needsPause: Boolean = false,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): BlockReason? {
        if (settings.isLockedOn(now.toLocalDate().toString(), packageName) ||
            hasUsedUpLimit(settings, packageName, usage)
        ) {
            return BlockReason(BlockKind.APP_LIMIT)
        }

        val distracting = settings.isDistracting(packageName)
        if (distracting) {
            val nowMillis = now.atZone(zoneId).toInstant().toEpochMilli()
            if (settings.focusSession?.phaseAt(nowMillis)?.kind == PhaseKind.FOCUS) {
                return BlockReason(BlockKind.FOCUS_SESSION)
            }
            settings.schedules.firstOrNull { it.isActiveAt(now) }?.let {
                return BlockReason(BlockKind.SCHEDULE, it.name)
            }
        }

        if (distracting && settings.lockModeEnabled && usage.totalForegroundMinutes >= settings.dailyLimitMinutes) {
            return BlockReason(BlockKind.DAILY_LIMIT)
        }
        if (distracting && settings.premiumEnabled) return BlockReason(BlockKind.BLOCK_LIST)
        if (distracting && settings.pauseEnabled && needsPause) return BlockReason(BlockKind.PAUSE)
        return null
    }

    companion object {
        /** Whether [packageName] has a daily limit of its own and has reached it. */
        fun hasUsedUpLimit(settings: FocusSettings, packageName: String, usage: UsageSnapshot): Boolean {
            val limit = settings.appLimits[packageName] ?: return false
            return usage.minutesFor(packageName) >= limit
        }
    }
}
