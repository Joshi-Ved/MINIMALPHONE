package com.example.minimalphone

import android.app.Application
import android.app.usage.UsageEvents.Event
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.example.minimalphone.data.datasource.InstalledAppsDataSource
import com.example.minimalphone.data.datasource.UsageStatsDataSource
import com.example.minimalphone.data.repository.AppsRepositoryImpl
import com.example.minimalphone.data.repository.UsageRepositoryImpl
import com.example.minimalphone.domain.model.FrontScreen
import com.example.minimalphone.domain.model.UsageSnapshot
import com.example.minimalphone.util.startOfDayMillis
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowUsageStatsManager
import java.time.LocalDate

/** The apps and usage repositories together with Android's package and usage services. */
@RunWith(RobolectricTestRunner::class)
class DeviceDataTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val appsSource = InstalledAppsDataSource(app)
    private val apps = AppsRepositoryImpl(appsSource)
    private val usage = UsageRepositoryImpl(UsageStatsDataSource(app), appsSource)
    private val yesterday = LocalDate.now().minusDays(1)
    private val dayStart = startOfDayMillis(yesterday)

    @Test fun `lists other apps by name, without FocusLite itself`() = runBlocking {
        app.installApp("z.app", "alpha")
        app.installApp("a.app", "Beta")
        assertEquals(listOf("alpha", "Beta"), apps.getLaunchableApps().map { it.label })
    }

    @Test fun `launchers, dialers and settings can never be blocked, but a third-party dialer app can`() = runBlocking {
        app.installApp("social", "Social")
        val icon = filter(Intent.ACTION_MAIN, Intent.CATEGORY_LAUNCHER)
        app.installApp("launcher", filters = listOf(icon, filter(Intent.ACTION_MAIN, Intent.CATEGORY_HOME)))
        app.installApp("dialer", system = true, filters = listOf(icon, filter(Intent.ACTION_DIAL)))
        app.installApp("settings", system = true, filters = listOf(icon, filter(Settings.ACTION_SETTINGS)))
        app.installApp("other.dialer", filters = listOf(icon, filter(Intent.ACTION_DIAL)))
        assertEquals(setOf("social", "other.dialer"), apps.getBlockableApps().map { it.packageName }.toSet())
        assertTrue(apps.isBlockable("social"))
        assertFalse(apps.isBlockable("not.installed"))
        assertTrue(apps.isHomeApp("launcher"))
        assertFalse(apps.isHomeApp("social"))
        assertTrue(apps.isOtherHomeScreen("launcher", "launcher.Main"))
        assertFalse(apps.isOtherHomeScreen("launcher", "launcher.Settings"))
        assertTrue(apps.isCallApp("dialer"))
        assertFalse(apps.isCallApp("other.dialer"))
    }

    @Test fun `the browser is unknown until one handles web links`() = runBlocking {
        assertNull(apps.defaultBrowser())
        val web = filter(Intent.ACTION_VIEW, Intent.CATEGORY_DEFAULT).apply { addDataScheme("https") }
        app.installApp("browser", filters = listOf(web))
        assertEquals("browser", apps.defaultBrowser())
        assertTrue("browser" in apps.suggestFavourites())
    }

    @Test fun `the app list is refreshed after an app is installed`() = runBlocking {
        assertEquals(0, apps.getLaunchableApps().size)
        app.installApp("new", "New")
        app.sendBroadcast(Intent(Intent.ACTION_PACKAGE_ADDED, Uri.parse("package:new")))
        eventually("the new app is listed") { runBlocking { apps.getLaunchableApps().size } == 1 }
    }

    @Test fun `without usage access everything reads as empty`() = runBlocking {
        app.setUsageAccess(false)
        app.installApp("social")
        app.addUsageEvent("social", dayStart, Event.ACTIVITY_RESUMED)
        assertFalse(usage.hasUsageAccessPermission())
        assertEquals(UsageSnapshot(day = yesterday), usage.queryUsageOn(yesterday))
    }

    @Test fun `system events become time per app and an unlock count`() = runBlocking {
        app.setUsageAccess(true)
        app.installApp("social")
        app.addUsageEvent("android", dayStart + 500, Event.KEYGUARD_HIDDEN)
        app.addUsageEvent("social", dayStart + 1_000, Event.ACTIVITY_RESUMED)
        app.addUsageEvent("social", dayStart + 2_000, Event.USER_INTERACTION)
        app.addUsageEvent("social", dayStart + 61_000, Event.ACTIVITY_PAUSED)
        app.addUsageEvent("social", dayStart + 70_000, Event.ACTIVITY_RESUMED)
        app.addUsageEvent("android", dayStart + 80_000, Event.DEVICE_SHUTDOWN)
        val day = usage.queryUsageOn(yesterday)
        assertTrue(usage.hasUsageAccessPermission())
        assertEquals(mapOf("social" to 70_000L), day.usageByPackage)
        assertEquals(1, day.unlockCount)
    }

    @Test fun `an app left open since before midnight counts from midnight`() {
        app.setUsageAccess(true)
        app.installApp("video")
        // Opened ten minutes before the day began, and not closed since: no event falls inside the day.
        app.addUsageEvent("video", dayStart - 600_000, Event.ACTIVITY_RESUMED)
        assertTrue(runBlocking { usage.queryUsageOn(yesterday) }.totalForegroundMinutes > 0)
    }

    @Test fun `an app that crashed before midnight and never reported closing is not counted`() = runBlocking {
        app.setUsageAccess(true)
        app.installApp("video")
        app.addUsageEvent("video", dayStart - 600_000, Event.ACTIVITY_RESUMED)
        app.addUsageEvent("android", dayStart - 300_000, Event.SCREEN_NON_INTERACTIVE)
        assertEquals(0L, usage.queryUsageOn(yesterday).totalForegroundMillis)
    }

    @Test fun `time and unlocks before midnight belong to the day before`() = runBlocking {
        app.setUsageAccess(true)
        app.installApp("video")
        app.addUsageEvent("android", dayStart - 700_000, Event.KEYGUARD_HIDDEN)
        app.addUsageEvent("video", dayStart - 600_000, Event.ACTIVITY_RESUMED)
        app.addUsageEvent("video", dayStart + 60_000, Event.ACTIVITY_PAUSED)
        val day = usage.queryUsageOn(yesterday)
        assertEquals(60_000L, day.totalForegroundMillis)
        assertEquals(0, day.unlockCount)
        assertEquals(yesterday, day.day)
    }

    @Test fun `the screen in front follows the newest events`() = runBlocking {
        app.setUsageAccess(true)
        val now = System.currentTimeMillis()
        fun event(name: String, screen: String, secondsAgo: Int, type: Int) =
            shadowOf(app.getSystemService(UsageStatsManager::class.java)).addEvent(
                ShadowUsageStatsManager.EventBuilder.buildEvent()
                    .setPackage(name).setClass(screen).setTimeStamp(now - secondsAgo * 1_000L).setEventType(type).build(),
            )
        suspend fun front(secondsAgo: Int = 100) = usage.screenInFront(now - secondsAgo * 1_000L, FrontScreen("old", "Old"))

        assertEquals("nothing happened", FrontScreen("old", "Old"), front())
        event("a", "One", 60, Event.ACTIVITY_RESUMED)
        event("a", "Two", 50, Event.ACTIVITY_RESUMED)
        event("a", "One", 49, Event.ACTIVITY_PAUSED)
        assertEquals("the first screen closing leaves the second", FrontScreen("a", "Two"), front())
        event("a", "Two", 40, Event.ACTIVITY_PAUSED)
        assertNull(front())
        event("b", "Main", 30, Event.ACTIVITY_RESUMED)
        assertEquals(FrontScreen("b", "Main"), front())
        event("android", "", 20, Event.SCREEN_NON_INTERACTIVE)
        assertNull(front())
        app.setUsageAccess(false)
        assertNull(front(1))
    }

    @Test fun `asking for usage access opens that settings page`() {
        usage.openUsageAccessSettings()
        assertEquals(Settings.ACTION_USAGE_ACCESS_SETTINGS, shadowOf(app).nextStartedActivity.action)
    }
}
