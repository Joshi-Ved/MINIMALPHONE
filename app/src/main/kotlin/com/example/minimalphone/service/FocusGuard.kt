package com.example.minimalphone.service

import com.example.minimalphone.domain.model.BlockReason
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.domain.model.UsageSnapshot
import com.example.minimalphone.domain.repository.AppsRepository
import com.example.minimalphone.domain.repository.SettingsRepository
import com.example.minimalphone.domain.repository.UsageRepository
import com.example.minimalphone.domain.usecase.DecideBlockUseCase
import com.example.minimalphone.domain.usecase.SiteRules
import com.example.minimalphone.util.todayStamp
import com.example.minimalphone.util.trySaving
import kotlinx.coroutines.flow.first
import java.time.LocalDateTime

/** The single place that answers "may this app be open right now?". */
class FocusGuard(
    private val settingsRepository: SettingsRepository,
    private val usageRepository: UsageRepository,
    private val appsRepository: AppsRepository,
    private val pausePasses: PausePasses,
) {
    private val decideBlock = DecideBlockUseCase()

    /** [recheckAfterMillis] is null when the app can never be blocked. */
    data class Verdict(val block: BlockReason?, val recheckAfterMillis: Long?)

    /** [isOpening] is false when re-checking an app that has been open for a while. */
    suspend fun check(packageName: String, isOpening: Boolean): Verdict {
        if (!appsRepository.isBlockable(packageName)) return Verdict(block = null, recheckAfterMillis = null)

        val settings = settingsRepository.observeSettings().first()
        val usage = usageRepository.queryTodayUsage()
        lockAppsOverLimit(settings, usage)

        val block = decideBlock(
            settings = settings,
            packageName = packageName,
            usage = usage,
            now = LocalDateTime.now(),
            needsPause = isOpening && !pausePasses.isValid(packageName),
        )
        if (block == null) pausePasses.touch(packageName)
        return Verdict(block, millisUntilNextCheck(settings, usage, packageName))
    }

    /** A blocked website: the app it belongs to, the address that was open, and the rule that blocked it. */
    data class SiteBlock(val packageName: String, val host: String, val reason: BlockReason)

    /** Blocks an app's website whenever the app is blocked, even if it has been uninstalled. */
    suspend fun checkSite(address: String): SiteBlock? {
        val host = SiteRules.hostOf(address) ?: return null
        val packages = SiteRules.packagesFor(host)
        if (packages.isEmpty()) return null

        val settings = settingsRepository.observeSettings().first()
        val usage = usageRepository.queryTodayUsage()
        // Instagram and Instagram Lite share a site. The one that is not installed cannot be ticked in the list of
        // allowed apps, so it must not decide. A locked app still counts, or removing it would open its site.
        val installed = appsRepository.getLaunchableApps().map { it.packageName }.toSet()
        val deciding = packages.filter { it in installed || settings.isLockedOn(todayStamp(), it) }
        return deciding.ifEmpty { packages }.firstNotNullOfOrNull { packageName ->
            decideBlock(settings, packageName, usage, LocalDateTime.now())?.let { SiteBlock(packageName, host, it) }
        }
    }

    /**
     * Records the lock, so it holds until midnight even if the limit is changed later. It belongs to the
     * day the usage was measured on, which may have just ended. If saving fails, the next check tries
     * again, and until then the usage itself still blocks the app.
     */
    suspend fun lockAppsOverLimit(settings: FocusSettings, usage: UsageSnapshot) {
        val day = usage.day.toString()
        val newlyOver = settings.appLimits.keys.filter {
            DecideBlockUseCase.hasUsedUpLimit(settings, it, usage) && !settings.isLockedOn(day, it)
        }
        if (newlyOver.isNotEmpty()) trySaving("lock apps") { settingsRepository.lockOn(usage.day, newlyOver.toSet()) }
    }

    /** Waits exactly as long as the allowance lasts, but notices new schedules within 30 seconds. */
    private fun millisUntilNextCheck(settings: FocusSettings, usage: UsageSnapshot, packageName: String): Long {
        val appLeft = settings.appLimits[packageName]
            ?.let { it * 60_000L - (usage.usageByPackage[packageName] ?: 0L) }
        val dayLeft = (settings.dailyLimitMinutes * 60_000L - usage.totalForegroundMillis)
            .takeIf { settings.lockModeEnabled && settings.isDistracting(packageName) }
        return listOfNotNull(appLeft, dayLeft, MAX_RECHECK_MILLIS).min()
            .coerceIn(MIN_RECHECK_MILLIS, MAX_RECHECK_MILLIS)
    }

    private companion object {
        const val MIN_RECHECK_MILLIS = 1_000L
        const val MAX_RECHECK_MILLIS = 30_000L
    }
}
