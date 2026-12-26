package com.example.minimalphone

import com.example.minimalphone.domain.model.AppBlockMode
import com.example.minimalphone.domain.model.BlockKind
import com.example.minimalphone.domain.model.FocusSession
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.domain.model.InstalledApp
import com.example.minimalphone.domain.model.UsageSnapshot
import com.example.minimalphone.service.FocusGuard
import com.example.minimalphone.service.PausePasses
import com.example.minimalphone.util.todayStamp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FocusGuardTest {
    private val insta = "com.instagram.android"
    private val passes = PausePasses()
    private val usage = FakeUsageRepository()
    private val settings = FakeSettingsRepository()
    private val apps = FakeAppsRepository(
        apps = listOf(InstalledApp(insta, "Instagram"), InstalledApp("dialer", "Phone")),
        essential = setOf("dialer"),
    )
    private val guard = FocusGuard(settings, usage, apps, passes)

    private fun check(name: String = insta, opening: Boolean = true) = runBlocking { guard.check(name, opening) }
    private fun session() = FocusSession(System.currentTimeMillis(), 25, 5, 1)

    @Test fun `an essential app is never blocked or checked again, even with its limit used up`() {
        settings.state.value = FocusSettings(appLimits = mapOf("dialer" to 1), premiumEnabled = true, blockedPackages = setOf("dialer"))
        usage.today = usageOf("dialer" to 60)
        assertEquals(FocusGuard.Verdict(null, null), check("dialer"))
    }

    @Test fun `an app with no rules is allowed and looked at again in 30 seconds`() =
        assertEquals(FocusGuard.Verdict(null, 30_000L), check())

    @Test fun `using up a limit blocks the app and locks it for today`() {
        settings.state.value = FocusSettings(appLimits = mapOf(insta to 20))
        usage.today = usageOf(insta to 20)
        assertEquals(BlockKind.APP_LIMIT, check().block?.kind)
        assertTrue(settings.current.isLockedOn(todayStamp(), insta))
    }

    @Test fun `the next check comes exactly when the app's time runs out, within 1 to 30 seconds`() {
        settings.state.value = FocusSettings(appLimits = mapOf(insta to 1))
        fun recheckAfter(usedMillis: Long): Long? {
            usage.today = UsageSnapshot(usedMillis, mapOf(insta to usedMillis))
            return check().recheckAfterMillis
        }
        assertEquals(30_000L, recheckAfter(0L))
        assertEquals(12_000L, recheckAfter(48_000L))
        assertEquals(1_000L, recheckAfter(59_900L))
    }

    @Test fun `the daily limit brings the next check forward for distracting apps only`() {
        usage.today = UsageSnapshot(50_000L)
        settings.state.value = FocusSettings(dailyLimitMinutes = 1, blockedPackages = setOf(insta))
        assertEquals(10_000L, check().recheckAfterMillis)
        settings.state.value = FocusSettings(dailyLimitMinutes = 1)
        assertEquals(30_000L, check().recheckAfterMillis)
    }

    @Test fun `the pause shows when opening, but not while in use or with a pass`() {
        settings.state.value = FocusSettings(blockedPackages = setOf(insta), pauseEnabled = true)
        assertEquals(BlockKind.PAUSE, check(opening = true).block?.kind)
        assertNull(check(opening = false).block)
        assertFalse("being checked does not give a pass", passes.isValid(insta))
        passes.grant(insta)
        assertNull(check(opening = true).block)
    }

    @Test fun `apps already locked today are not written again`() = runBlocking {
        val locked = FocusSettings(appLimits = mapOf(insta to 1), lockedDay = todayStamp(), lockedPackages = setOf(insta))
        settings.state.value = locked
        guard.lockAppsOverLimit(locked, usageOf(insta to 5))
        assertTrue(locked === settings.current)
    }

    @Test fun `usage read just before midnight does not lock the new day`() = runBlocking {
        val yesterday = LocalDate.now().minusDays(1)
        settings.state.value = FocusSettings(appLimits = mapOf(insta to 30))
        guard.lockAppsOverLimit(settings.current, usageOf(insta to 30).copy(day = yesterday))
        assertFalse(settings.current.isLockedOn(todayStamp(), insta))
        assertEquals(yesterday.toString(), settings.current.lockedDay)
    }

    @Test fun `a blocked app's website is blocked with the same reason`() {
        settings.state.value = FocusSettings(blockedPackages = setOf(insta), focusSession = session())
        val site = runBlocking { guard.checkSite("https://www.instagram.com/reels") }
        assertEquals(insta, site?.packageName)
        assertEquals("www.instagram.com", site?.host)
        assertEquals(BlockKind.FOCUS_SESSION, site?.reason?.kind)
    }

    @Test fun `searches, unknown sites and sites of allowed apps stay open`() = runBlocking {
        settings.state.value = FocusSettings(blockedPackages = setOf(insta), focusSession = session())
        listOf("what is instagram", "example.com", "reddit.com").forEach { assertNull(it, guard.checkSite(it)) }
    }

    @Test fun `allow-only mode leaves the website of an allowed app open`() {
        settings.state.value = FocusSettings(
            blockMode = AppBlockMode.ALLOW_ONLY_WHITELIST, allowedPackages = setOf(insta), focusSession = session(),
        )
        assertNull(runBlocking { guard.checkSite("instagram.com") })
        // Neither YouTube nor its site was allowed, and YouTube is not even installed.
        assertEquals("com.google.android.youtube", runBlocking { guard.checkSite("youtube.com") }?.packageName)
    }

    @Test fun `removing a locked app does not open the website it shares with an installed one`() {
        val lite = "com.instagram.lite"
        settings.state.value = FocusSettings(
            appLimits = mapOf(lite to 5), lockedDay = todayStamp(), lockedPackages = setOf(lite),
        )
        assertEquals(lite, runBlocking { guard.checkSite("instagram.com") }?.packageName)
    }
}
