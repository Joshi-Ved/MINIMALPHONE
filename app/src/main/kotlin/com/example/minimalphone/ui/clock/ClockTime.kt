package com.example.minimalphone.ui.clock

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale

/** The current time, refreshed on each new minute or second, and only while on screen. */
@Composable
fun rememberCurrentTime(everySecond: Boolean): LocalDateTime {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var time by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(everySecond, lifecycle) {
        val period = if (everySecond) 1_000L else 60_000L
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                time = LocalDateTime.now()
                delay(period - System.currentTimeMillis() % period)
            }
        }
    }
    return time
}

/** The time as text to draw. [period] is AM or PM, and null for 24-hour time. */
data class ClockText(val hour: String, val minute: String, val second: String, val period: String?) {
    /** Always two digits, for styles that draw a fixed number of cells. */
    val paddedHour: String get() = hour.padStart(2, '0')
}

/** Splits [time] into the parts a digital clock draws. */
fun clockTextOf(time: LocalTime, use24Hour: Boolean): ClockText {
    fun twoDigits(value: Int) = "%02d".format(Locale.ROOT, value)
    return ClockText(
        hour = if (use24Hour) twoDigits(time.hour) else ((time.hour + 11) % 12 + 1).toString(),
        minute = twoDigits(time.minute),
        second = twoDigits(time.second),
        period = if (use24Hour) null else if (time.hour < 12) "AM" else "PM",
    )
}
