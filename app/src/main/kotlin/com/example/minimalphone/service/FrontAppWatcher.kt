package com.example.minimalphone.service

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import com.example.minimalphone.domain.model.FrontScreen
import com.example.minimalphone.domain.repository.SettingsRepository
import com.example.minimalphone.domain.repository.UsageRepository
import com.example.minimalphone.ui.block.BlockActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * Blocks apps without accessibility access, by asking Android every second which app is in front. This is
 * the normal way: Google Pay refuses to pay while an app it does not recognise has accessibility access.
 * It steps aside while [FocusAccessibilityService] runs, which notices apps at once.
 */
class FrontAppWatcher(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val usageRepository: UsageRepository,
    private val focusGuard: FocusGuard,
    /** Called with the package and its block screen if Android did not let that screen open. */
    private val onCouldNotCover: (packageName: String, blockScreen: Intent) -> Unit,
) {
    private val powerManager = context.getSystemService(PowerManager::class.java)

    private var front: FrontScreen? = null
    private var readUntil = 0L
    private var checkedPackage: String? = null
    private var nextCheckAt = 0L
    private var timesCovered = 0

    /** Watches until cancelled. */
    suspend fun run() {
        while (true) delay(check())
    }

    /** Looks once, and returns how long to wait before looking again. */
    suspend fun check(): Long {
        val needed = powerManager.isInteractive && !FocusAccessibilityService.isRunning() &&
            usageRepository.hasUsageAccessPermission() && settingsRepository.observeSettings().first().canBlock
        if (!needed) {
            front = null
            readUntil = 0L
            checkedPackage = null
            return IDLE_MILLIS
        }

        val opened = readFront()?.packageName
        if (opened == null || opened == context.packageName) {
            checkedPackage = null
            return LOOK_MILLIS
        }
        val isOpening = opened != checkedPackage
        if (isOpening) timesCovered = 0
        if (!isOpening && SystemClock.elapsedRealtime() < nextCheckAt) return LOOK_MILLIS

        val verdict = focusGuard.check(opened, isOpening)
        checkedPackage = opened
        nextCheckAt = SystemClock.elapsedRealtime() + (verdict.recheckAfterMillis ?: Long.MAX_VALUE / 2)
        // The check takes a moment. The user may have left by now.
        if (verdict.block != null && readFront()?.packageName == opened) {
            cover(opened, BlockActivity.intent(context, opened, verdict.block))
            nextCheckAt = SystemClock.elapsedRealtime() + RETRY_MILLIS
        }
        return LOOK_MILLIS
    }

    private fun cover(packageName: String, blockScreen: Intent) {
        // Without "Display over other apps", Android ignores this without an error.
        context.startActivity(blockScreen)
        timesCovered++
        if (timesCovered == 2) onCouldNotCover(packageName, blockScreen)
    }

    private suspend fun readFront(): FrontScreen? {
        val now = System.currentTimeMillis()
        // Events can be reported a little late, so the last ones are read again. A clock set back starts over.
        val since = if (readUntil in 1..now) readUntil - OVERLAP_MILLIS else now - LOOK_BACK_MILLIS
        front = usageRepository.screenInFront(since, front)
        readUntil = now
        return front
    }

    private companion object {
        const val LOOK_MILLIS = 1_000L
        const val IDLE_MILLIS = 3_000L
        const val RETRY_MILLIS = 3_000L
        const val OVERLAP_MILLIS = 2_000L
        const val LOOK_BACK_MILLIS = 60 * 60_000L
    }
}
