package com.example.minimalphone

import com.example.minimalphone.domain.model.AppBlockMode
import com.example.minimalphone.domain.model.BlockKind
import com.example.minimalphone.domain.model.FocusSchedule
import com.example.minimalphone.domain.model.FocusSession
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.domain.model.UsageSnapshot
import com.example.minimalphone.domain.usecase.DecideBlockUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneOffset

class DecideBlockUseCaseTest {
    private val app = "com.social"
    private val now = LocalDateTime.of(2026, 1, 7, 12, 0) // A Wednesday
    private val nowMillis = now.toInstant(ZoneOffset.UTC).toEpochMilli()
    private val decide = DecideBlockUseCase()

    private fun kind(
        settings: FocusSettings,
        minutes: Int = 0,
        total: Int = minutes,
        needsPause: Boolean = false,
        at: LocalDateTime = now,
    ) = decide(
        settings, app, UsageSnapshot(total * 60_000L, mapOf(app to minutes * 60_000L)), at, needsPause, ZoneOffset.UTC,
    )?.kind

    @Test fun `allows an app with no rules`() = assertNull(kind(FocusSettings()))

    @Test fun `blocks exactly when the app limit is used up`() {
        val settings = FocusSettings(appLimits = mapOf(app to 20))
        assertNull(kind(settings, minutes = 19))
        assertEquals(BlockKind.APP_LIMIT, kind(settings, minutes = 20))
    }

    @Test fun `a lock survives removing the limit, and ends the next day`() {
        val settings = FocusSettings(lockedDay = "2026-01-07", lockedPackages = setOf(app))
        assertEquals(BlockKind.APP_LIMIT, kind(settings))
        assertNull(kind(settings, at = now.plusDays(1)))
    }

    @Test fun `app limits work with the daily lock turned off`() {
        val settings = FocusSettings(lockModeEnabled = false, appLimits = mapOf(app to 5))
        assertEquals(BlockKind.APP_LIMIT, kind(settings, minutes = 6))
    }

    @Test fun `daily limit only blocks distracting apps, and only while lock mode is on`() {
        val settings = FocusSettings(dailyLimitMinutes = 60, blockedPackages = setOf(app))
        assertEquals(BlockKind.DAILY_LIMIT, kind(settings, total = 60))
        assertNull(kind(settings, total = 59))
        assertNull(kind(settings.copy(lockModeEnabled = false), total = 60))
        assertNull(kind(settings.copy(blockedPackages = emptySet()), total = 60))
    }

    @Test fun `focus session blocks distracting apps, but not during a break`() {
        val session = FocusSession(nowMillis, focusMinutes = 25, breakMinutes = 5, rounds = 2)
        val settings = FocusSettings(blockedPackages = setOf(app), focusSession = session)
        assertEquals(BlockKind.FOCUS_SESSION, kind(settings))
        assertNull(kind(settings, at = now.plusMinutes(26)))
        assertEquals(BlockKind.FOCUS_SESSION, kind(settings, at = now.plusMinutes(31)))
        assertNull(kind(settings, at = now.plusMinutes(56)))
        assertNull(kind(settings.copy(blockedPackages = emptySet())))
    }

    @Test fun `allow-only mode treats unlisted apps as distracting`() {
        val session = FocusSession(nowMillis, 25, 5, 1)
        val settings = FocusSettings(blockMode = AppBlockMode.ALLOW_ONLY_WHITELIST, focusSession = session)
        assertEquals(BlockKind.FOCUS_SESSION, kind(settings))
        assertNull(kind(settings.copy(allowedPackages = setOf(app))))
    }

    @Test fun `schedule blocks distracting apps`() {
        val schedule = FocusSchedule("1", "Work", 9 * 60, 17 * 60, setOf(DayOfWeek.WEDNESDAY))
        val settings = FocusSettings(blockedPackages = setOf(app), schedules = listOf(schedule))
        assertEquals(BlockKind.SCHEDULE, kind(settings))
        assertNull(kind(settings, at = now.withHour(17)))
    }

    @Test fun `pause only happens on opening, and stricter rules win`() {
        val settings = FocusSettings(blockedPackages = setOf(app), pauseEnabled = true)
        assertEquals(BlockKind.PAUSE, kind(settings, needsPause = true))
        assertNull(kind(settings, needsPause = false))
        assertEquals(BlockKind.BLOCK_LIST, kind(settings.copy(premiumEnabled = true), needsPause = true))
    }

    @Test fun `the strictest rule is the one shown`() {
        val everything = FocusSettings(
            dailyLimitMinutes = 1, blockedPackages = setOf(app), premiumEnabled = true, pauseEnabled = true,
            appLimits = mapOf(app to 1), focusSession = FocusSession(nowMillis, 25, 5, 1),
            schedules = listOf(FocusSchedule("1", "Work", 0, 1_439, DayOfWeek.entries.toSet())),
        )
        assertEquals(BlockKind.APP_LIMIT, kind(everything, minutes = 5, needsPause = true))
        val noLimit = everything.copy(appLimits = emptyMap())
        assertEquals(BlockKind.FOCUS_SESSION, kind(noLimit, minutes = 5, needsPause = true))
        val noSession = noLimit.copy(focusSession = null)
        assertEquals(BlockKind.SCHEDULE, kind(noSession, minutes = 5, needsPause = true))
        assertEquals(BlockKind.DAILY_LIMIT, kind(noSession.copy(schedules = emptyList()), minutes = 5, needsPause = true))
    }

    @Test fun `a schedule block carries the name of the active schedule`() {
        val asleep = FocusSchedule("1", "Bedtime", 1_320, 420, setOf(DayOfWeek.WEDNESDAY))
        val work = FocusSchedule("2", "Work", 540, 1_020, setOf(DayOfWeek.WEDNESDAY))
        val settings = FocusSettings(blockedPackages = setOf(app), schedules = listOf(asleep, work))
        assertEquals("Work", decide(settings, app, UsageSnapshot(), now)?.scheduleName)
    }
}
