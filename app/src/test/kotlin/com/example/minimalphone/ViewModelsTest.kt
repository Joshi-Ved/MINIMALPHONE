package com.example.minimalphone

import android.app.Application
import android.app.usage.UsageEvents.Event
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.example.minimalphone.domain.model.AppBlockMode
import com.example.minimalphone.domain.model.FocusSchedule
import com.example.minimalphone.domain.model.HomeSettings
import com.example.minimalphone.ui.block.BlockActivity
import com.example.minimalphone.ui.home.HomeUsage
import com.example.minimalphone.ui.home.HomeViewModel
import com.example.minimalphone.util.goHome
import com.example.minimalphone.util.launchApp
import com.example.minimalphone.util.openWebPage
import com.example.minimalphone.util.searchGoogle
import com.example.minimalphone.viewmodel.FocusViewModel
import com.example.minimalphone.viewmodel.Screen
import java.time.DayOfWeek
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/** Both view models with the real repositories, plus the helpers that open other apps. */
@RunWith(RobolectricTestRunner::class)
class ViewModelsTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val main by lazy { FocusViewModel(app) }
    private val home by lazy { HomeViewModel(app) }
    private val settings get() = main.uiState.value.settings

    @Test fun `tabs replace each other and other screens go back to where they were opened`() {
        fun screen() = main.uiState.value.screen
        main.open(Screen.SETTINGS)
        main.open(Screen.HOME_SETUP)
        main.open(Screen.CLOCK)
        main.open(Screen.CLOCK)
        main.back()
        assertEquals(Screen.HOME_SETUP, screen())
        main.back()
        assertEquals(Screen.SETTINGS, screen())
        main.back()
        assertEquals("the last tab goes back to Today", Screen.TODAY, screen())
        main.back()
        assertEquals(Screen.TODAY, screen())
        assertEquals(listOf(Screen.TODAY, Screen.FOCUS, Screen.STATS, Screen.SETTINGS), Screen.entries.filter { it.isTab })
    }

    @Test fun `each setting changed on screen reaches the saved settings`() {
        main.setLockModeEnabled(false)
        main.setPremiumEnabled(true)
        main.setProtectLocks(false)
        main.setPauseEnabled(true)
        main.updateHome { it.copy(showSeconds = true) }
        main.saveSchedule(FocusSchedule("1", "Work", 1, 2, setOf(DayOfWeek.MONDAY)))
        eventually("all settings are saved") {
            !settings.lockModeEnabled && settings.premiumEnabled && !settings.protectLocks && settings.pauseEnabled &&
                settings.home.showSeconds && settings.schedules.size == 1
        }
        main.deleteSchedule("1")
        eventually("the schedule is gone") { settings.schedules.isEmpty() }
    }

    @Test fun `a change that cannot be saved says so instead of crashing`() {
        main.setPauseEnabled(false)
        app.fillStorage()
        main.setPauseEnabled(true)
        eventually("the message") { ShadowToast.getTextOfLatestToast() == app.getString(R.string.save_failed) }
        assertFalse(settings.pauseEnabled)
    }

    @Test fun `saving the daily limit also closes that screen`() {
        main.open(Screen.SETTINGS)
        main.open(Screen.SET_LIMIT)
        main.saveDailyLimit(75)
        assertEquals(Screen.SETTINGS, main.uiState.value.screen)
        eventually("the limit is saved") { settings.dailyLimitMinutes == 75 }
    }

    @Test fun `ticking an app changes the list of the current mode only`() {
        main.toggleListedPackage("a")
        eventually("a is blocked") { settings.blockedPackages == setOf("a") }
        main.setBlockMode(AppBlockMode.ALLOW_ONLY_WHITELIST)
        eventually("the mode changes") { settings.blockMode == AppBlockMode.ALLOW_ONLY_WHITELIST }
        main.toggleListedPackage("b")
        eventually("b is allowed") { settings.allowedPackages == setOf("b") }
        assertEquals(setOf("a"), settings.blockedPackages)
    }

    @Test fun `starting and ending a session saves it and wakes the service each time`() {
        main
        while (shadowOf(app).nextStartedService != null) Unit
        main.startSession(25, 5, 2)
        eventually("the session is saved") { settings.focusSession?.rounds == 2 }
        eventually("the service is woken") { shadowOf(app).nextStartedService != null }
        main.endSession()
        eventually("the session is gone") { settings.focusSession == null }
    }

    @Test fun `a refresh without usage access reports what is missing and reads nothing`() = runBlocking {
        app.setUsageAccess(false)
        main.refresh()
        assertFalse(main.uiState.value.setup.usageAccess)
        assertNull(main.uiState.value.usage)
    }

    @Test fun `a refresh with usage access loads today, and the week on request`() = runBlocking {
        app.setUsageAccess(true)
        main.refresh()
        assertNotNull(main.uiState.value.usage)
        assertNull(main.uiState.value.weekByPackage)
        main.loadWeek()
        assertEquals(emptyMap<String, Long>(), main.uiState.value.weekByPackage)
    }

    @Test fun `setting a limit on an app saves it`() {
        app.setUsageAccess(true)
        main.setAppLimit("a", 30)
        eventually("the limit is saved") { settings.appLimits == mapOf("a" to 30) }
        main.setAppLimit("a", null)
        eventually("the limit is removed") { settings.appLimits.isEmpty() }
    }

    @Test fun `each permission link opens its settings page`() {
        fun opened() = shadowOf(app).nextStartedActivity.action
        main.openUsageAccessSettings()
        assertEquals(Settings.ACTION_USAGE_ACCESS_SETTINGS, opened())
        main.openCoverAppsSettings()
        assertEquals(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, opened())
        main.openAccessibilitySettings()
        assertEquals(Settings.ACTION_ACCESSIBILITY_SETTINGS, opened())
        main.openNotificationSettings()
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, opened())
        main.openHomeAppSettings()
        assertEquals(Settings.ACTION_HOME_SETTINGS, opened())
        main.chooseWallpaper()
        assertEquals(Intent.ACTION_CHOOSER, opened())
    }

    @Test fun `a phone without a settings page does not crash the app`() {
        shadowOf(app).checkActivities(true)
        main.openHomeAppSettings()
        main.openUsageAccessSettings()
        assertEquals(app.getString(R.string.settings_page_missing), ShadowToast.getTextOfLatestToast())
    }

    @Test fun `turning accessibility off shows at once`() {
        main.turnOffAccessibility()
        assertFalse(main.uiState.value.setup.accessibility)
    }

    @Test @Config(shadows = [FakeWallpaperManager::class])
    fun `the wallpaper button says whether the wallpaper changed`() {
        FakeWallpaperManager.allowed = true
        main.usePlainWallpaper()
        eventually("success") { ShadowToast.getTextOfLatestToast() == "Wallpaper changed" }
        FakeWallpaperManager.allowed = false
        main.usePlainWallpaper()
        eventually("refusal") { ShadowToast.getTextOfLatestToast() == "Your phone didn't allow changing the wallpaper" }
    }

    @Test fun `the home screen shows chosen favourites that are installed, in order`() {
        app.installApp("a", "Alpha")
        app.installApp("b", "Beta")
        main.updateHome { it.copy(favourites = listOf("b", "gone", "a")) }
        eventually("favourites load") { home.uiState.value?.favourites?.map { it.label } == listOf("Beta", "Alpha") }
        assertFalse(home.uiState.value!!.isLocked("a"))
    }

    @Test fun `the options of an app on the home screen change favourites and limits, and open its info`() {
        app.installApp("a", "Alpha")
        app.installApp("b", "Beta")
        main.updateHome { it.copy(favourites = listOf("gone", "a")) }
        home.toggleFavourite("b")
        eventually("b is added and the missing app dropped") { settings.home.favourites == listOf("a", "b") }
        home.toggleFavourite("a")
        eventually("a is removed") { settings.home.favourites == listOf("b") }
        home.setAppLimit("b", 20)
        eventually("the limit is saved") { settings.appLimits == mapOf("b" to 20) }
        home.setAppLimit("b", null)
        eventually("the limit is gone") { settings.appLimits.isEmpty() }
        home.openAppInfo("b")
        val opened = shadowOf(app).nextStartedActivity
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS to "package:b", opened.action to opened.dataString)
    }

    @Test fun `favourites never grow past the maximum`() {
        val all = (1..8).map { "p$it" }
        val full = HomeSettings(favourites = all.take(7))
        assertEquals(all.take(7), full.withFavouriteToggled("p8", emptyList(), all.toSet()).favourites)
        assertEquals(listOf("p1", "p2"), HomeSettings().withFavouriteToggled("p2", listOf("p1"), all.toSet()).favourites)
    }

    @Test fun `home usage says when access is missing and otherwise shows minutes`() = runBlocking {
        app.setUsageAccess(false)
        home.refreshUsage()
        eventually("no access") { home.uiState.value?.usage == HomeUsage.NoAccess }
        app.setUsageAccess(true)
        home.refreshUsage()
        eventually("minutes") { home.uiState.value?.usage == HomeUsage.Ready(0) }
    }

    @Test fun `opening an app from home starts it, or the block screen if it is blocked`() {
        app.installApp("social")
        home.openApp("social")
        eventually("the app opens") { shadowOf(app).nextStartedActivity?.component?.packageName == "social" }
        main.setPremiumEnabled(true)
        main.toggleListedPackage("social")
        eventually("it is blocked") { settings.premiumEnabled && "social" in settings.blockedPackages }
        home.openApp("social")
        eventually("the block screen opens") {
            shadowOf(app).nextStartedActivity?.component?.className == BlockActivity::class.java.name
        }
    }

    @Test fun `searching from home opens Google, or says there is no browser`() {
        home.searchWeb("a & b")
        eventually("the search opens") { shadowOf(app).nextStartedActivity?.dataString?.endsWith("q=a%20%26%20b") == true }
        shadowOf(app).checkActivities(true)
        home.searchWeb("again")
        eventually("a message") { ShadowToast.getTextOfLatestToast() == "No browser found to search with" }
        assertFalse(home.lockPhone())
    }

    @Test fun `opening other apps reports failure instead of crashing`() {
        assertFalse(app.launchApp("missing"))
        app.goHome()
        assertTrue(shadowOf(app).nextStartedActivity.hasCategory(Intent.CATEGORY_HOME))
        shadowOf(app).checkActivities(true)
        assertFalse(app.openWebPage("https://example.com", null))
        assertFalse(app.searchGoogle("x", "missing.browser"))
    }
}
