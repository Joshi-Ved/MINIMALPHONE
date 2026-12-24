package com.example.minimalphone.ui.clock

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.example.minimalphone.domain.model.ClockStyle
import com.example.minimalphone.util.formatMinuteOfDay

/** Draws the current time in any [style]. The clock picker previews use this same function. */
@Composable
fun Clock(style: ClockStyle, use24Hour: Boolean, showSeconds: Boolean, modifier: Modifier = Modifier) {
    val time = rememberCurrentTime(everySecond = showSeconds).toLocalTime()
    val text = clockTextOf(time, use24Hour)
    val spokenTime = formatMinuteOfDay(time.hour * 60 + time.minute, use24Hour)

    Box(
        modifier = modifier.clearAndSetSemantics { contentDescription = spokenTime },
        contentAlignment = Alignment.Center,
    ) {
        when (style) {
            ClockStyle.DIGITAL_THIN -> ThinClock(text, showSeconds)
            ClockStyle.DIGITAL_STACKED -> StackedClock(text, showSeconds)
            ClockStyle.DIGITAL_MONO -> MonoClock(text, showSeconds)
            ClockStyle.ANALOG_HANDS -> HandsClock(time, showSeconds)
            ClockStyle.ANALOG_TICKS -> TicksClock(time, showSeconds)
            ClockStyle.ANALOG_SWISS -> SwissClock(time, showSeconds)
            ClockStyle.FLIP -> FlipClock(text, showSeconds)
            ClockStyle.DOT_MATRIX -> DotMatrixClock(text, showSeconds)
        }
    }
}
