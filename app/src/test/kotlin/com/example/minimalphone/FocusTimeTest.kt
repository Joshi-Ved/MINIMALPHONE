package com.example.minimalphone

import com.example.minimalphone.domain.model.DailyRecord
import com.example.minimalphone.domain.model.FocusSchedule
import com.example.minimalphone.domain.model.FocusSession
import com.example.minimalphone.domain.model.PhaseKind
import com.example.minimalphone.domain.usecase.bestStreak
import com.example.minimalphone.domain.usecase.currentStreak
import com.example.minimalphone.service.PausePasses
import com.example.minimalphone.util.formatCountdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

class FocusTimeTest {
    private fun minutes(value: Int) = value * 60_000L

    @Test fun `session moves through focus, break and done`() {
        val session = FocusSession(0L, focusMinutes = 25, breakMinutes = 5, rounds = 2)
        assertEquals(minutes(55), session.endsAtMillis)
        assertEquals(PhaseKind.FOCUS, session.phaseAt(0L).kind)
        assertEquals(minutes(25), session.phaseAt(0L).remainingMillis)
        assertEquals(PhaseKind.BREAK, session.phaseAt(minutes(25)).kind)
        assertEquals(2, session.phaseAt(minutes(30)).round)
        assertEquals(PhaseKind.FOCUS, session.phaseAt(minutes(30)).kind)
        assertEquals(PhaseKind.DONE, session.phaseAt(minutes(55)).kind)
    }

    @Test fun `session does not break if the phone clock moves back`() {
        val phase = FocusSession(minutes(100), 25, 5, 1).phaseAt(0L)
        assertEquals(PhaseKind.FOCUS, phase.kind)
        assertEquals(minutes(25), phase.remainingMillis)
    }

    @Test fun `overnight schedule belongs to the day it starts`() {
        val friday = FocusSchedule("1", "Bed", 22 * 60, 7 * 60, setOf(DayOfWeek.FRIDAY))
        val day = LocalDateTime.of(2026, 1, 9, 0, 0) // A Friday
        assertFalse(friday.isActiveAt(day.withHour(6)))
        assertTrue(friday.isActiveAt(day.withHour(22)))
        assertTrue(friday.isActiveAt(day.plusDays(1).withHour(6)))
        assertFalse(friday.isActiveAt(day.plusDays(1).withHour(7)))
        assertFalse(friday.isActiveAt(day.plusDays(1).withHour(22)))
        assertFalse(friday.copy(enabled = false).isActiveAt(day.withHour(22)))
    }

    @Test fun `schedules and records survive being saved`() {
        val schedule = FocusSchedule("id", "Work | deep", 540, 1020, setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY), false)
        assertEquals(schedule, FocusSchedule.decode(schedule.encode()))
        assertNull(FocusSchedule.decode("nonsense"))
        val record = DailyRecord(LocalDate.of(2026, 1, 1), 90, 12, null)
        assertEquals(record, DailyRecord.decode(record.encode()))
        assertEquals(record.copy(limitMinutes = 60), DailyRecord.decode(record.copy(limitMinutes = 60).encode()))
    }

    @Test fun `streak counts finished days and stops at a miss or a gap`() {
        val today = LocalDate.of(2026, 1, 10)
        fun day(ago: Long, used: Int, limit: Int? = 60) = DailyRecord(today.minusDays(ago), used, 0, limit)

        val history = listOf(day(5, 10), day(4, 10), day(3, 60), day(2, 10), day(1, 10), day(0, 5))
        assertEquals(2, currentStreak(history, today))
        assertEquals(0, currentStreak(history.dropLast(1) + day(0, 60), today))
        assertEquals(0, currentStreak(listOf(day(2, 10)), today))
        assertEquals(0, currentStreak(listOf(day(1, 10, limit = null)), today))
        assertEquals(3, bestStreak(listOf(day(9, 1), day(8, 1), day(7, 1), day(5, 1), day(1, 1)), today))
    }

    @Test fun `pause pass lapses after five minutes away`() {
        var now = 0L
        val passes = PausePasses { now }
        assertFalse(passes.isValid("a"))
        passes.grant("a")
        now += minutes(4)
        passes.touch("a")
        now += minutes(4)
        assertTrue(passes.isValid("a"))
        now += minutes(2)
        passes.touch("a")
        assertFalse(passes.isValid("a"))
    }

    @Test fun `countdown rounds up`() {
        assertEquals("25:00", formatCountdown(minutes(25)))
        assertEquals("00:01", formatCountdown(1L))
        assertEquals("60:00", formatCountdown(minutes(60)))
    }

    @Test fun `a daytime schedule includes its first minute and not its last`() {
        val work = FocusSchedule("1", "Work", 540, 1_020, setOf(DayOfWeek.FRIDAY))
        val friday = LocalDateTime.of(2026, 1, 9, 0, 0)
        assertFalse(work.isActiveAt(friday.withHour(8).withMinute(59)))
        assertTrue(work.isActiveAt(friday.withHour(9)))
        assertTrue(work.isActiveAt(friday.withHour(16).withMinute(59)))
        assertFalse(work.isActiveAt(friday.withHour(17)))
        assertFalse(work.isActiveAt(friday.plusDays(1).withHour(9)))
    }

    @Test fun `a Sunday night schedule runs into Monday morning`() {
        val sunday = FocusSchedule("1", "Bed", 1_320, 420, setOf(DayOfWeek.SUNDAY))
        assertTrue(sunday.isActiveAt(LocalDateTime.of(2026, 1, 12, 6, 0))) // A Monday
    }

    @Test fun `damaged records are skipped instead of crashing`() {
        listOf("", "2026-01-01", "2026-13-01,1,1,", "2026-01-01,x,1,", "2026-01-01,1,1").forEach { assertNull(it, DailyRecord.decode(it)) }
        listOf("", "id|1|2", "id|a|2|1|true|n", "id|1|2|9|true|n", "id|1|2|1|true").forEach { assertNull(it, FocusSchedule.decode(it)) }
    }

    @Test fun `a line break in a schedule name becomes a space`() {
        val saved = FocusSchedule("1", "Deep\nwork", 1, 2, emptySet()).encode()
        assertEquals("Deep work", FocusSchedule.decode(saved)?.name)
        assertEquals(emptySet<DayOfWeek>(), FocusSchedule.decode(saved)?.days)
    }

    @Test fun `reaching the limit exactly is not within it`() {
        val day = DailyRecord(LocalDate.of(2026, 1, 1), 60, 0, 60)
        assertFalse(day.withinLimit)
        assertTrue(day.copy(minutes = 59).withinLimit)
        assertFalse(day.copy(limitMinutes = null).withinLimit)
    }

    @Test fun `no history means no streaks`() {
        val today = LocalDate.of(2026, 1, 10)
        assertEquals(0, currentStreak(emptyList(), today))
        assertEquals(0, bestStreak(emptyList(), today))
    }

    @Test fun `a session of no length does not crash before it starts`() = knownBug("AUDIT-24", ArithmeticException::class.java) {
        FocusSession(1_000L, focusMinutes = 0, breakMinutes = 0, rounds = 1).phaseAt(0L)
    }

    @Test fun `a saved schedule with an impossible time is skipped`() = knownBug("AUDIT-25") {
        assertNull(FocusSchedule.decode("id|1500|60|1|true|Bad"))
    }
}
