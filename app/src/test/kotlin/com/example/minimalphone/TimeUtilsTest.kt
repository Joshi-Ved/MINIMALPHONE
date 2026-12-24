package com.example.minimalphone

import com.example.minimalphone.domain.model.UsageSnapshot
import com.example.minimalphone.util.formatCountdown
import com.example.minimalphone.util.formatDayAndTime
import com.example.minimalphone.util.formatMinuteOfDay
import com.example.minimalphone.util.formatMinutes
import com.example.minimalphone.util.nextMidnightMillis
import com.example.minimalphone.util.startOfDayMillis
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

class TimeUtilsTest {
    private val original = Locale.getDefault()
    @Before fun useEnglish() = Locale.setDefault(Locale.UK)
    @After fun restoreLocale() = Locale.setDefault(original)

    @Test fun `minutes are written as hours and minutes without empty parts`() {
        assertEquals("0m", formatMinutes(0))
        assertEquals("59m", formatMinutes(59))
        assertEquals("1h", formatMinutes(60))
        assertEquals("2h 5m", formatMinutes(125))
    }

    @Test fun `a countdown never goes below zero`() = assertEquals("00:00", formatCountdown(-5_000L))

    @Test fun `time of day follows the 12 or 24 hour choice`() {
        assertEquals("00:05", formatMinuteOfDay(5, use24Hour = true))
        assertEquals("23:59", formatMinuteOfDay(1_439, use24Hour = true))
        assertEquals("12:05 am", formatMinuteOfDay(5, use24Hour = false).lowercase())
        assertEquals("1:00 pm", formatMinuteOfDay(780, use24Hour = false).lowercase())
    }

    @Test fun `a day starts at local midnight, also when the clocks change`() {
        val london = ZoneId.of("Europe/London")
        assertEquals(0L, startOfDayMillis(LocalDate.EPOCH, ZoneOffset.UTC))
        val changeDay = LocalDate.of(2026, 3, 29)
        val hours = (startOfDayMillis(changeDay.plusDays(1), london) - startOfDayMillis(changeDay, london)) / 3_600_000L
        assertEquals("one hour is skipped", 23L, hours)
    }

    @Test fun `the next midnight is at most a day away`() {
        val left = nextMidnightMillis(ZoneOffset.UTC) - System.currentTimeMillis()
        assertTrue("$left", left in 1..86_400_000L)
    }

    @Test fun `nearby days are named and later ones use the weekday`() {
        val utc = ZoneOffset.UTC
        val today = LocalDate.now(utc)
        fun at(date: LocalDate) = formatDayAndTime(startOfDayMillis(date, utc) + 9 * 3_600_000L, use24Hour = true, zoneId = utc)
        assertEquals("today at 09:00", at(today))
        assertEquals("tomorrow at 09:00", at(today.plusDays(1)))
        val later = today.plusDays(3)
        val weekday = later.dayOfWeek.name.lowercase().replaceFirstChar(Char::uppercase)
        assertEquals("$weekday at 09:00", at(later))
    }

    @Test fun `usage minutes are rounded down, and an unknown app has none`() {
        val usage = UsageSnapshot(119_999L, mapOf("a" to 119_999L))
        assertEquals(1, usage.totalForegroundMinutes)
        assertEquals(1, usage.minutesFor("a"))
        assertEquals(0, usage.minutesFor("b"))
    }
}
