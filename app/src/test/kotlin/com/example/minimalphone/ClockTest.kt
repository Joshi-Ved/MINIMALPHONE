package com.example.minimalphone

import com.example.minimalphone.ui.clock.DotFont
import com.example.minimalphone.ui.clock.clockTextOf
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

class ClockTest {
    @Test fun `twelve-hour time handles midnight and noon`() {
        fun text(hour: Int) = clockTextOf(LocalTime.of(hour, 5), use24Hour = false).let { "${it.hour}:${it.minute} ${it.period}" }
        assertEquals("12:05 AM", text(0))
        assertEquals("12:05 PM", text(12))
        assertEquals("1:05 PM", text(13))
        assertEquals("00", clockTextOf(LocalTime.MIDNIGHT, use24Hour = true).hour)
    }

    @Test fun `every dot-matrix glyph is a full grid`() {
        val rows = DotFont.render("0123456789:")
        assertEquals(DotFont.ROWS, rows.size)
        // Ten 5-wide digits, a 1-wide colon and ten gaps.
        assertEquals(setOf(61), rows.map { it.size }.toSet())
    }
}
