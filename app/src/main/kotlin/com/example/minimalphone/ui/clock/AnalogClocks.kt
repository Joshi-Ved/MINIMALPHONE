package com.example.minimalphone.ui.clock

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val DialSize = 250.dp

private fun hourAngle(time: LocalTime) = (time.hour % 12 + time.minute / 60f) * 30f
private fun minuteAngle(time: LocalTime) = time.minute * 6f
private fun secondAngle(time: LocalTime) = time.second * 6f

/** An analog clock with nothing but its hands. */
@Composable
fun HandsClock(time: LocalTime, showSeconds: Boolean) {
    val ink = MaterialTheme.colorScheme.onBackground
    val quiet = MaterialTheme.colorScheme.secondary
    Canvas(Modifier.size(DialSize)) {
        hand(hourAngle(time), length = 0.52f, width = 0.05f, color = ink)
        hand(minuteAngle(time), length = 0.88f, width = 0.05f, color = quiet)
        if (showSeconds) hand(secondAngle(time), length = 0.92f, width = 0.012f, color = ink)
        drawCircle(ink, radius = size.minDimension * 0.035f)
    }
}

/** An analog clock with minute marks and slim hands. */
@Composable
fun TicksClock(time: LocalTime, showSeconds: Boolean) {
    val ink = MaterialTheme.colorScheme.onBackground
    val quiet = MaterialTheme.colorScheme.secondary
    Canvas(Modifier.size(DialSize)) {
        for (i in 0 until 60) {
            val isHour = i % 5 == 0
            mark(i * 6f, from = if (isHour) 0.88f else 0.94f, to = 1f, width = 0.008f, color = if (isHour) ink else quiet)
        }
        hand(hourAngle(time), length = 0.5f, width = 0.022f, color = ink)
        hand(minuteAngle(time), length = 0.8f, width = 0.014f, color = ink)
        if (showSeconds) hand(secondAngle(time), length = 0.86f, width = 0.007f, color = quiet, tail = 0.15f)
        drawCircle(ink, radius = size.minDimension * 0.018f)
    }
}

/** An analog station clock. Its second hand sweeps, redrawing every frame while it is visible. */
@Composable
fun SwissClock(time: LocalTime, showSeconds: Boolean) {
    val ink = MaterialTheme.colorScheme.onBackground
    val paper = MaterialTheme.colorScheme.background
    val sweep = remember { mutableFloatStateOf(secondAngle(time)) }
    if (showSeconds) {
        // Frames stop when the screen is not visible, so this costs nothing in the background.
        LaunchedEffect(Unit) {
            while (true) {
                withFrameMillis {
                    val now = LocalTime.now()
                    sweep.floatValue = (now.second + now.nano / 1_000_000_000f) * 6f
                }
            }
        }
    }

    Canvas(Modifier.size(DialSize)) {
        for (i in 0 until 60) {
            val isHour = i % 5 == 0
            mark(i * 6f, from = if (isHour) 0.76f else 0.92f, to = 1f, width = if (isHour) 0.05f else 0.018f, color = ink)
        }
        hand(hourAngle(time), length = 0.6f, width = 0.075f, color = ink, tail = 0.2f, cap = StrokeCap.Butt)
        hand(minuteAngle(time), length = 0.92f, width = 0.055f, color = ink, tail = 0.2f, cap = StrokeCap.Butt)
        if (showSeconds) {
            // Outlined in the background colour, so it stays visible while crossing the other hands.
            hand(sweep.floatValue, length = 0.66f, width = 0.04f, color = paper, tail = 0.26f)
            hand(sweep.floatValue, length = 0.66f, width = 0.018f, color = ink, tail = 0.26f)
            val tip = pointAt(sweep.floatValue, 0.66f)
            drawCircle(paper, radius = size.minDimension * 0.05f, center = tip)
            drawCircle(ink, radius = size.minDimension * 0.038f, center = tip)
        }
    }
}

/** [fraction] is the distance from the centre, where 1 is the edge of the dial. */
private fun DrawScope.pointAt(degrees: Float, fraction: Float): Offset {
    val radians = (degrees - 90f) * PI.toFloat() / 180f
    val radius = size.minDimension / 2 * fraction
    return center + Offset(cos(radians) * radius, sin(radians) * radius)
}

private fun DrawScope.mark(degrees: Float, from: Float, to: Float, width: Float, color: Color) =
    drawLine(color, pointAt(degrees, from), pointAt(degrees, to), strokeWidth = size.minDimension * width)

private fun DrawScope.hand(
    degrees: Float,
    length: Float,
    width: Float,
    color: Color,
    tail: Float = 0f,
    cap: StrokeCap = StrokeCap.Round,
) = drawLine(
    color = color,
    start = pointAt(degrees + 180f, tail),
    end = pointAt(degrees, length),
    strokeWidth = size.minDimension * width,
    cap = cap,
)
