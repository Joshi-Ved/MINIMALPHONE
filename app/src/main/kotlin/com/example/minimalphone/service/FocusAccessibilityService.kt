package com.example.minimalphone.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import com.example.minimalphone.R
import com.example.minimalphone.appContainer
import com.example.minimalphone.domain.model.BlockKind
import com.example.minimalphone.domain.model.BlockReason
import com.example.minimalphone.ui.block.BlockActivity
import com.example.minimalphone.ui.home.HomeActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Optional. Blocks apps the moment they open, blocks websites, and guards locks and the first home day.
 * Without it, [FrontAppWatcher] blocks apps.
 */
class FocusAccessibilityService : AccessibilityService() {

    // Events and state stay on the main thread; the repositories move slow work off it.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val powerManager by lazy { getSystemService(Context.POWER_SERVICE) as PowerManager }

    /**
     * Held while deciding what an opened screen means. Screens wait their turn, so the last one opened
     * always wins, and no block screen appears while a newer screen is still being looked at.
     */
    private val screens = Mutex()

    private var watchedPackage: String? = null
    private var watchJob: Job? = null
    private var removalJob: Job? = null
    private var isClosingPage = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        // No event arrives for a screen that was already open, as after an update.
        scope.launch {
            val open = rootInActiveWindow?.packageName?.toString() ?: return@launch
            val isOtherLauncher = open != packageName && open != "com.android.settings" &&
                appContainer.appsRepository.isHomeApp(open)
            if (isOtherLauncher && appContainer.homeKeeper.isDefaultHome()) returnToFocusLite(explain = false)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val foregroundPackage = event.packageName?.toString() ?: return
        // The event object is reused by Android, so read it before waiting.
        val screenName = event.className?.toString().orEmpty()
        scope.launch { screens.withLock { onScreenOpened(foregroundPackage, screenName) } }
    }

    private suspend fun onScreenOpened(foregroundPackage: String, screenName: String) {
        if (foregroundPackage == packageName) {
            stopWatching()
            removalJob?.cancel()
            return
        }

        val apps = appContainer.appsRepository
        if (apps.isOtherHomeScreen(foregroundPackage, screenName)) {
            val leftEarly = appContainer.homeKeeper.leftEarly()
            // If FocusLite closes, as it does during an update, Android falls back to the phone's
            // own home screen and stays there, even though FocusLite is still the chosen one.
            if (leftEarly || appContainer.homeKeeper.isDefaultHome()) {
                returnToFocusLite(explain = leftEarly)
                return
            }
        }

        val isHome = apps.isHomeApp(foregroundPackage)
        if (appContainer.removalGuard.isWatched(foregroundPackage) || isHome) {
            watchForRemoval(screenName, untilLeft = !isHome || foregroundPackage == "com.android.settings")
        } else if (isLaunchable(foregroundPackage)) {
            removalJob?.cancel()
        }

        when {
            foregroundPackage == watchedPackage && watchJob?.isActive == true -> Unit
            apps.isBlockable(foregroundPackage) -> watch(foregroundPackage)
            // Keyboards, the notification shade and system pop-ups appear on top of the app
            // being used, so only stop watching when the user really went somewhere else.
            // A call counts as going elsewhere, so a lock never appears over it.
            isHome || apps.isCallApp(foregroundPackage) ||
                isLaunchable(foregroundPackage) -> stopWatching()
        }
    }

    /** Waits for newer screens to be handled first. If one of them ended the watch, nothing is shown. */
    private suspend fun showBlock(intent: Intent) = screens.withLock { startActivity(intent) }

    private suspend fun isLaunchable(name: String): Boolean =
        appContainer.appsRepository.getLaunchableApps().any { it.packageName == name }

    /** Keeps checking while the app stays open, so a limit takes effect in the middle of use. */
    private fun watch(target: String) {
        watchJob?.cancel()
        watchedPackage = target
        watchJob = scope.launch {
            var isOpening = true
            while (isActive) {
                if (!powerManager.isInteractive) {
                    delay(SCREEN_OFF_DELAY_MILLIS)
                    continue
                }
                val verdict = appContainer.focusGuard.check(target, isOpening)
                isOpening = false
                if (verdict.block != null) {
                    showBlock(BlockActivity.intent(this@FocusAccessibilityService, target, verdict.block))
                    delay(RETRY_BLOCK_DELAY_MILLIS)
                } else {
                    val recheckAfter = verdict.recheckAfterMillis ?: break
                    if (ScreenReader.isBrowser(target)) watchAddress(target, recheckAfter) else delay(recheckAfter)
                }
            }
        }
    }

    /** Checks which website is open for the next [millis], as pages change without opening a new window. */
    private suspend fun watchAddress(browser: String, millis: Long) {
        val until = SystemClock.elapsedRealtime() + millis
        while (SystemClock.elapsedRealtime() < until) {
            val site = ScreenReader.address(browser, rootInActiveWindow)?.let { appContainer.focusGuard.checkSite(it) }
            if (site != null) {
                showBlock(BlockActivity.siteIntent(this, site, browser))
                delay(RETRY_BLOCK_DELAY_MILLIS)
            } else {
                delay(ADDRESS_CHECK_MILLIS)
            }
        }
    }

    /**
     * Looks at system screens for an attempt to remove a locked app or FocusLite. Settings pages can
     * change without an event, so they are checked until closed; launchers only as a dialog opens.
     */
    private fun watchForRemoval(screenName: String, untilLeft: Boolean) {
        if (isClosingPage) return
        removalJob?.cancel()
        removalJob = scope.launch {
            val guard = appContainer.removalGuard
            var checks = 0
            while (isActive && powerManager.isInteractive && guard.isOn()) {
                val target = rootInActiveWindow?.let { guard.packageBeingRemoved(it, screenName) }
                if (target != null) {
                    closePage(target)
                    return@launch
                }
                checks++
                if (checks > QUICK_CHECKS && !untilLeft) return@launch
                delay(if (checks <= QUICK_CHECKS) QUICK_CHECK_MILLIS else SLOW_CHECK_MILLIS)
            }
        }
    }

    /** Goes back, so that settings do not open on the same page next time, and then says why. */
    private fun closePage(target: String) {
        isClosingPage = true
        performGlobalAction(GLOBAL_ACTION_BACK)
        // Not part of removalJob, which the screen appearing underneath would cancel.
        scope.launch {
            delay(BACK_DELAY_MILLIS)
            startActivity(
                BlockActivity.intent(this@FocusAccessibilityService, target, BlockReason(BlockKind.REMOVAL)),
            )
            isClosingPage = false
        }
    }

    private fun returnToFocusLite(explain: Boolean) {
        startActivity(Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        if (explain) Toast.makeText(this, R.string.home_kept, Toast.LENGTH_LONG).show()
    }

    private fun stopWatching() {
        watchJob?.cancel()
        watchedPackage = null
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        // Android may already have connected a newer service.
        if (instance === this) instance = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val SCREEN_OFF_DELAY_MILLIS = 5_000L
        private const val RETRY_BLOCK_DELAY_MILLIS = 3_000L
        private const val ADDRESS_CHECK_MILLIS = 1_500L
        private const val BACK_DELAY_MILLIS = 300L
        private const val QUICK_CHECKS = 4
        private const val QUICK_CHECK_MILLIS = 250L
        private const val SLOW_CHECK_MILLIS = 1_000L

        @Volatile
        private var instance: FocusAccessibilityService? = null

        /** Whether Android has started this service. */
        fun isRunning(): Boolean = instance != null

        /** Gives up accessibility access. Only the user can turn it on again, in Android's settings. */
        fun turnOff() {
            instance?.disableSelf()
        }

        /** Turns the screen off. Returns false if the accessibility service is not running. */
        fun lockScreen(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) ?: false

        /** Whether the user has turned this service on in Android's accessibility settings. */
        fun isEnabled(context: Context): Boolean {
            val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
            return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .any { it.resolveInfo.serviceInfo.packageName == context.packageName }
        }
    }
}
