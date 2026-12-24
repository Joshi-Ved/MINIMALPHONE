package com.example.minimalphone

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.minimalphone.data.datasource.SettingsDataSource
import com.example.minimalphone.data.repository.SettingsRepositoryImpl
import com.example.minimalphone.domain.model.AppBlockMode
import com.example.minimalphone.domain.model.ClockStyle
import com.example.minimalphone.domain.model.FocusSchedule
import com.example.minimalphone.domain.model.FocusSession
import com.example.minimalphone.util.todayStamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException
import java.time.DayOfWeek

/** The repository together with its real DataStore file. */
@RunWith(RobolectricTestRunner::class)
class SettingsRepositoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val source = SettingsDataSource(context)
    private val repository = SettingsRepositoryImpl(source)
    private fun settings() = runBlocking { repository.observeSettings().first() }

    @Test fun `a new install starts with the documented defaults`() {
        val settings = settings()
        assertEquals(120, settings.dailyLimitMinutes)
        assertTrue(settings.lockModeEnabled)
        assertTrue(settings.protectLocks)
        assertFalse(settings.premiumEnabled)
        assertFalse(settings.pauseEnabled)
        assertEquals(AppBlockMode.BLOCK_SELECTED, settings.blockMode)
        assertNull(settings.focusSession)
        assertNull(settings.home.favourites)
    }

    @Test fun `every simple setting is read back as it was saved`() = runBlocking {
        repository.updateDailyLimit(45)
        repository.setLockModeEnabled(false)
        repository.setPremiumEnabled(true)
        repository.setPauseEnabled(true)
        repository.setBlockMode(AppBlockMode.ALLOW_ONLY_WHITELIST)
        repository.setHomeSince(123L)
        repository.setDailyResetStamp("2026-01-01")
        val saved = settings()
        assertEquals(45, saved.dailyLimitMinutes)
        assertFalse(saved.lockModeEnabled)
        assertTrue(saved.premiumEnabled)
        assertTrue(saved.pauseEnabled)
        assertEquals(AppBlockMode.ALLOW_ONLY_WHITELIST, saved.blockMode)
        assertEquals(123L, saved.homeSinceMillis)
        assertEquals("2026-01-01", saved.lastResetDate)
        repository.setHomeSince(null)
        repository.clearDailyResetStamp()
        assertNull(settings().homeSinceMillis)
        assertEquals("", settings().lastResetDate)
    }

    @Test fun `limits below one minute are raised to one minute`() = runBlocking {
        repository.updateDailyLimit(0)
        repository.setAppLimit("a", -5)
        assertEquals(1, settings().dailyLimitMinutes)
        assertEquals(mapOf("a" to 1), settings().appLimits)
    }

    @Test fun `toggling a package twice puts the list back as it was`() = runBlocking {
        repository.toggleBlockedPackage("a")
        repository.toggleAllowedPackage("b")
        assertEquals(setOf("a"), settings().blockedPackages)
        assertEquals(setOf("b"), settings().allowedPackages)
        repository.toggleBlockedPackage("a")
        repository.toggleAllowedPackage("b")
        assertEquals(emptySet<String>(), settings().blockedPackages)
        assertEquals(emptySet<String>(), settings().allowedPackages)
    }

    @Test fun `apps ticked at the same moment are all saved`() = knownBug("AUDIT-05") {
        val names = (1..20).map { "app$it" }.toSet()
        runBlocking { names.map { launch(Dispatchers.Default) { repository.toggleBlockedPackage(it) } }.joinAll() }
        assertEquals(names, settings().blockedPackages)
    }

    @Test fun `a locked app keeps its limit until the lock ends`() = runBlocking {
        repository.setAppLimit("a", 30)
        repository.setAppLimit("b", 30)
        repository.lockForToday(setOf("a"))
        repository.setAppLimit("a", null)
        repository.setAppLimit("a", 500)
        repository.setAppLimit("b", null)
        assertEquals(mapOf("a" to 30), settings().appLimits)
    }

    @Test fun `locking more apps keeps the ones already locked today`() = runBlocking {
        repository.lockForToday(setOf("a"))
        repository.lockForToday(setOf("b"))
        assertEquals(setOf("a", "b"), settings().lockedPackages)
        assertEquals(todayStamp(), settings().lockedDay)
    }

    @Test fun `locks from an earlier day are dropped when a new one starts`() = runBlocking {
        source.lockPackages(setOf("old"), "2020-01-01")
        assertFalse(settings().hasLocksOn(todayStamp()))
        repository.lockForToday(setOf("new"))
        assertEquals(setOf("new"), settings().lockedPackages)
    }

    @Test fun `uninstall protection cannot be turned off while an app is locked`() = runBlocking {
        repository.setProtectLocks(false)
        assertFalse(settings().protectLocks)
        repository.setProtectLocks(true)
        repository.lockForToday(setOf("a"))
        repository.setProtectLocks(false)
        assertTrue(settings().protectLocks)
    }

    @Test fun `schedules are replaced by id, sorted by start and deleted by id`() = runBlocking {
        val evening = FocusSchedule("1", "Evening", 1_200, 1_300, setOf(DayOfWeek.MONDAY))
        val morning = FocusSchedule("2", "Morning", 400, 500, setOf(DayOfWeek.MONDAY))
        repository.saveSchedule(evening)
        repository.saveSchedule(morning)
        repository.saveSchedule(evening.copy(name = "Late"))
        assertEquals(listOf("Morning", "Late"), settings().schedules.map { it.name })
        repository.deleteSchedule("2")
        repository.deleteSchedule("missing")
        assertEquals(listOf("Late"), settings().schedules.map { it.name })
    }

    @Test fun `a focus session is saved whole and removed whole`() = runBlocking {
        val session = FocusSession(5L, 25, 5, 2)
        repository.setFocusSession(session)
        assertEquals(session, settings().focusSession)
        repository.setFocusSession(null)
        assertNull(settings().focusSession)
    }

    @Test fun `home settings are read back, and clearing an app forgets it`() = runBlocking {
        repository.updateHome {
            it.copy(
                clockStyle = ClockStyle.FLIP, use24Hour = false, showSeconds = true, showDate = false,
                favourites = listOf("b", "a"), swipeLeftPackage = "l", swipeRightPackage = "r",
                doubleTapToLock = true, showWallpaper = false,
            )
        }
        val home = settings().home
        assertEquals(ClockStyle.FLIP, home.clockStyle)
        assertEquals("the order they were ticked in", listOf("b", "a"), home.favourites)
        assertEquals("l" to "r", home.swipeLeftPackage to home.swipeRightPackage)
        assertTrue(home.showSeconds && home.doubleTapToLock)
        assertFalse(home.use24Hour || home.showDate || home.showWallpaper)
        repository.updateHome { it.copy(swipeLeftPackage = null, favourites = emptyList()) }
        assertNull(settings().home.swipeLeftPackage)
        assertEquals("none chosen is not the same as never chosen", emptyList<String>(), settings().home.favourites)
    }

    @Test fun `a full or unwritable disk surfaces as an IOException`() {
        // Nothing in the app catches this. See AUDIT-01.
        val folder = File(context.filesDir, "datastore")
        folder.deleteRecursively()
        folder.writeText("a file where the folder should be")
        assertThrows(IOException::class.java) { runBlocking { repository.setAppLimit("a", 5) } }
    }
}
