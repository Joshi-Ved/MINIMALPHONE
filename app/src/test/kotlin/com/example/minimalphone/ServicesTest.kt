package com.example.minimalphone

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.app.Service
import android.app.role.RoleManager
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.app.usage.UsageEvents.Event
import androidx.test.core.app.ApplicationProvider
import com.example.minimalphone.domain.model.BlockKind
import com.example.minimalphone.domain.model.FocusSession
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.domain.model.InstalledApp
import com.example.minimalphone.service.BootCompletedReceiver
import com.example.minimalphone.service.FocusAccessibilityService
import com.example.minimalphone.service.FocusTrackingService
import com.example.minimalphone.service.MidnightResetReceiver
import com.example.minimalphone.service.RemovalGuard
import com.example.minimalphone.service.ScreenReader
import com.example.minimalphone.ui.block.BlockActivity
import com.example.minimalphone.ui.home.HomeActivity
import com.example.minimalphone.util.startOfDayMillis
import com.example.minimalphone.util.todayStamp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import java.time.LocalDate

private fun node(text: String? = null, name: String? = null, viewId: String? = null, vararg children: AccessibilityNodeInfo) =
    @Suppress("DEPRECATION") AccessibilityNodeInfo.obtain().apply {
        this.text = text
        packageName = name
        viewIdResourceName = viewId
        children.forEach { shadowOf(this).addChild(it) }
    }

/** The tracking service, its receivers, the accessibility service and the guards, with real storage. */
@RunWith(RobolectricTestRunner::class)
class ServicesTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val repository = app.appContainer.settingsRepository
    private val notifications = shadowOf(app.getSystemService(NotificationManager::class.java))
    private val running = mutableListOf<Service>()

    private fun settings() = runBlocking { repository.observeSettings().first() }
    private fun titles() = notifications.allNotifications.map { shadowOf(it).contentTitle.toString() }
    private fun startTracking(): Service = Robolectric.buildService(FocusTrackingService::class.java).create().startCommand(0, 1)
        .get().also(running::add)
    private fun accessibility() = Robolectric.buildService(FocusAccessibilityService::class.java).create()
        .get().also(running::add)
    private fun FocusAccessibilityService.screenOpened(name: String, screen: String = "$name.Main") {
        @Suppress("DEPRECATION")
        val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
        event.packageName = name
        event.className = screen
        onAccessibilityEvent(event)
    }
    /** The next screen FocusLite opened, or null if none comes up in time. */
    private fun nextScreen(timeoutMillis: Long = 15_000L): Intent? {
        var intent: Intent? = null
        runCatching { eventually("a screen opens", timeoutMillis) { shadowOf(app).nextStartedActivity.also { intent = it } != null } }
        return intent
    }
    private fun block(name: String) = runBlocking {
        repository.toggleBlockedPackage(name)
        repository.setPremiumEnabled(true)
    }

    @After fun stopServices() = running.forEach { it.onDestroy() }

    @Test fun `tracking runs in the foreground and plans the midnight wake-up`() {
        val service = startTracking()
        assertNotNull(shadowOf(service).lastForegroundNotification)
        assertNotNull(shadowOf(app.getSystemService(AlarmManager::class.java)).nextScheduledAlarm)
        assertNull(service.onBind(null))
    }

    @Test fun `reaching the daily limit is announced and today is recorded`() {
        app.setUsageAccess(true)
        app.installApp("social")
        app.addUsageEvent("social", startOfDayMillis(LocalDate.now()), Event.ACTIVITY_RESUMED)
        runBlocking { repository.updateDailyLimit(1) }
        // Needs a day that is over a minute old.
        if (System.currentTimeMillis() - startOfDayMillis(LocalDate.now()) < 120_000L) return
        startTracking()
        eventually("the limit notification") { app.getString(R.string.limit_reached_title) in titles() }
        eventually("today's record") {
            runBlocking { app.appContainer.statsRepository.observeHistory().first() }.any { it.date == LocalDate.now() }
        }
    }

    @Test fun `a finished session is announced once and removed`() {
        runBlocking { repository.setFocusSession(FocusSession(System.currentTimeMillis() - 3_600_000L, 25, 5, 1)) }
        startTracking()
        eventually("the finished notification") { app.getString(R.string.session_done_title) in titles() }
        assertNull(settings().focusSession)
    }

    @Test fun `a break is announced when the focus round ends`() {
        val roundEndsSoon = System.currentTimeMillis() - 60_000L + 1_500L
        runBlocking { repository.setFocusSession(FocusSession(roundEndsSoon, focusMinutes = 1, breakMinutes = 5, rounds = 2)) }
        startTracking()
        eventually("the break notification") { app.getString(R.string.session_break_title) in titles() }
        assertNotNull(settings().focusSession)
    }

    @Test fun `tracking starts after a restart or update, and for nothing else`() {
        val receiver = BootCompletedReceiver()
        receiver.onReceive(app, Intent("something.else"))
        receiver.onReceive(app, null)
        assertNull(shadowOf(app).nextStartedService)
        listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED).forEach {
            receiver.onReceive(app, Intent(it))
            assertEquals(FocusTrackingService::class.java.name, shadowOf(app).nextStartedService.component?.className)
        }
    }

    @Test fun `midnight stamps the new day and restarts tracking`() {
        app.sendBroadcast(Intent(app, MidnightResetReceiver::class.java))
        eventually("the day stamp") { settings().lastResetDate == todayStamp() }
        assertEquals(FocusTrackingService::class.java.name, shadowOf(app).nextStartedService.component?.className)
    }

    @Test fun `opening a blocked app covers it with the block screen`() {
        app.installApp("social")
        block("social")
        accessibility().screenOpened("social")
        val screen = nextScreen()
        assertEquals(BlockActivity::class.java.name, screen?.component?.className)
        assertEquals("social", screen?.getStringExtra("package"))
        assertEquals(BlockKind.BLOCK_LIST.name, screen?.getStringExtra("kind"))
    }

    @Test fun `opening an app with no rules covers nothing`() {
        app.installApp("social")
        accessibility().screenOpened("social")
        assertNull(nextScreen(timeoutMillis = 1_500L))
    }

    @Test fun `leaving a blocked app at once does not bring the block screen up elsewhere`() {
        app.installApp("social")
        block("social")
        val service = accessibility()
        // The app list is still loading for the first event when the user is already back in FocusLite.
        service.screenOpened("social")
        service.screenOpened(app.packageName)
        assertNull(nextScreen())
    }

    @Suppress("DEPRECATION")
    @Test fun `another launcher opened in the first day leads back to FocusLite`() {
        shadowOf(app.getSystemService(RoleManager::class.java)).addAvailableRole(RoleManager.ROLE_HOME)
        app.installApp("launcher", filters = listOf(filter(Intent.ACTION_MAIN, Intent.CATEGORY_HOME)))
        runBlocking { repository.setHomeSince(System.currentTimeMillis()) }
        accessibility().screenOpened("launcher")
        assertEquals(HomeActivity::class.java.name, nextScreen()?.component?.className)
    }

    @Test fun `with a full disk an app over its limit is still blocked`() {
        app.setUsageAccess(true)
        app.installApp("social")
        // Needs a day that is over a minute old.
        if (System.currentTimeMillis() - startOfDayMillis(LocalDate.now()) < 120_000L) return
        app.addUsageEvent("social", startOfDayMillis(LocalDate.now()), Event.ACTIVITY_RESUMED)
        runBlocking { repository.setAppLimit("social", 1) }
        app.fillStorage()
        accessibility().screenOpened("social")
        assertEquals(BlockActivity::class.java.name, nextScreen()?.component?.className)
        assertTrue("the lock could not be saved", settings().lockedPackages.isEmpty())
    }

    @Test fun `with a full disk tracking goes on, and a finished session is announced only once`() {
        app.setUsageAccess(true)
        app.installApp("social")
        // Usage to record, so that a save has already failed before the session is looked at.
        app.addUsageEvent("social", startOfDayMillis(LocalDate.now()), Event.ACTIVITY_RESUMED)
        runBlocking { repository.setFocusSession(FocusSession(System.currentTimeMillis() - 3_600_000L, 25, 5, 1)) }
        app.fillStorage()
        val title = app.getString(R.string.session_done_title)
        val service = startTracking()
        eventually("the finished notification") { title in titles() }
        assertNotNull("the session could not be removed", settings().focusSession)

        app.getSystemService(NotificationManager::class.java).cancelAll()
        service.onStartCommand(null, 0, 2)
        Thread.sleep(1_000)
        assertFalse(title in titles())
    }

    @Test fun `other events, keyboards and settings pages are handled without covering anything`() {
        app.installApp("social")
        val service = accessibility()
        service.onInterrupt()
        service.onAccessibilityEvent(null)
        @Suppress("DEPRECATION")
        service.onAccessibilityEvent(AccessibilityEvent.obtain(AccessibilityEvent.TYPE_VIEW_CLICKED))
        runBlocking { repository.lockOn(LocalDate.now(), setOf("social")) }
        service.screenOpened("com.android.settings")
        service.screenOpened("keyboard")
        assertNull(nextScreen(timeoutMillis = 1_500L))
    }

    @Test fun `without usage access the notification says that limits do not work`() {
        app.setUsageAccess(false)
        startTracking()
        val off = app.getString(R.string.tracking_off_text)
        fun texts() = notifications.allNotifications.map { shadowOf(it).contentText.toString() }
        eventually("the warning") { off in texts() }
    }

    @Test fun `without accessibility the tracker covers a blocked app`() {
        app.setUsageAccess(true)
        app.installApp("social")
        block("social")
        app.addUsageEvent("social", System.currentTimeMillis() - 1_000L, Event.ACTIVITY_RESUMED)
        startTracking()
        assertEquals(BlockActivity::class.java.name, nextScreen()?.component?.className)
        // It is still in front, as if Android had refused to open the block screen.
        eventually("a notification to tap instead") {
            ShadowSystemClock.advanceBy(Duration.ofSeconds(1))
            app.getString(R.string.blocked_title, "social") in titles()
        }
    }

    @Test fun `the phone cannot be locked while the accessibility service is off`() {
        assertFalse(FocusAccessibilityService.lockScreen())
        assertFalse(FocusAccessibilityService.isEnabled(app))
    }

    private fun removalGuard(settings: FocusSettings) = RemovalGuard(
        app, FakeSettingsRepository(settings),
        FakeAppsRepository(listOf(InstalledApp("insta", "Instagram")), homeApps = setOf("launcher")),
    )
    private val locked = FocusSettings(lockedDay = todayStamp(), lockedPackages = setOf("insta"))

    @Test fun `removal is guarded only while an app is locked and protection is on`() = runBlocking {
        assertTrue(removalGuard(locked).isOn())
        assertFalse(removalGuard(locked.copy(protectLocks = false)).isOn())
        assertFalse(removalGuard(FocusSettings()).isOn())
        assertTrue(removalGuard(locked).isWatched("com.android.vending"))
        assertFalse(removalGuard(locked).isWatched("social"))
    }

    @Test fun `the app being uninstalled is found on installers and launchers, and nowhere else`() = runBlocking {
        val guard = removalGuard(locked)
        fun screen(name: String?, vararg texts: String) = node(name = name, children = texts.map { node(it) }.toTypedArray())
        assertEquals("insta", guard.packageBeingRemoved(screen("com.android.packageinstaller", "Instagram", "Uninstall this app?"), ""))
        assertEquals(app.packageName, guard.packageBeingRemoved(screen("com.android.packageinstaller", "FocusLite", "Uninstall this app?"), ""))
        assertEquals("insta", guard.packageBeingRemoved(screen("launcher", "Uninstall Instagram?"), ""))
        assertNull(guard.packageBeingRemoved(screen("social", "Uninstall Instagram?"), ""))
        assertNull(guard.packageBeingRemoved(screen(null, "Uninstall Instagram?"), ""))
    }

    @Test fun `screen texts are read top down, without blanks and up to a limit`() {
        val root = node("one", children = arrayOf(node("two", children = arrayOf(node("four"))), node(" "), node("three")))
        assertEquals(listOf("one", "two", "three", "four"), ScreenReader.texts(root))
        assertEquals(400, ScreenReader.texts(node("0", children = Array(600) { node("$it") })).size)
    }

    @Test fun `an address is read only from a supported browser that is really open`() {
        val chrome = "com.android.chrome"
        assertTrue(ScreenReader.isBrowser(chrome))
        assertFalse(ScreenReader.isBrowser("social"))
        assertNull(ScreenReader.address("social", node(name = "social")))
        assertNull(ScreenReader.address(chrome, null))
        assertNull(ScreenReader.address(chrome, node(name = "social")))
    }
}
