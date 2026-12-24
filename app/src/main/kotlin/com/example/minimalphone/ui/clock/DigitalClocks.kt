package com.example.minimalphone.ui.clock

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A digital clock in large, light digits on one line. */
@Composable
fun ThinClock(text: ClockText, showSeconds: Boolean) =
    LineClock(text, showSeconds, FontFamily.SansSerif, FontWeight.Thin)

/** A digital clock in evenly spaced digits on one line. */
@Composable
fun MonoClock(text: ClockText, showSeconds: Boolean) =
    LineClock(text, showSeconds, FontFamily.Monospace, FontWeight.Normal)

@Composable
private fun LineClock(text: ClockText, showSeconds: Boolean, family: FontFamily, weight: FontWeight) {
    BoxWithConstraints(Modifier.widthIn(max = 380.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
        val time = if (showSeconds) "${text.hour}:${text.minute}:${text.second}" else "${text.hour}:${text.minute}"
        // Sized from the space available, so it always fits on one line.
        val size = minOf(maxWidth / (time.length * 0.62f), 112.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(time, style = clockStyle(size, family, weight), maxLines = 1, softWrap = false)
            Period(text, family)
        }
    }
}

/** A digital clock with bold hours above light minutes. */
@Composable
fun StackedClock(text: ClockText, showSeconds: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text.paddedHour, style = clockStyle(112.dp, FontFamily.SansSerif, FontWeight.Black))
        Text(text.minute, style = clockStyle(112.dp, FontFamily.SansSerif, FontWeight.Light))
        if (showSeconds) Text(text.second, style = clockStyle(36.dp, FontFamily.SansSerif, FontWeight.Light))
        Period(text, FontFamily.SansSerif)
    }
}

/** A digital clock drawn as a grid of lit and unlit dots, using [DotFont]. */
@Composable
fun DotMatrixClock(text: ClockText, showSeconds: Boolean) {
    val lit = MaterialTheme.colorScheme.onBackground
    val unlit = lit.copy(alpha = 0.1f)
    val time = if (showSeconds) {
        "${text.paddedHour}:${text.minute}:${text.second}"
    } else {
        "${text.paddedHour}:${text.minute}"
    }
    val rows = DotFont.render(time)
    val columns = rows.first().size

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier
                .widthIn(max = 340.dp)
                .fillMaxWidth()
                .aspectRatio(columns / rows.size.toFloat()),
        ) {
            val cell = size.width / columns
            rows.forEachIndexed { y, row ->
                row.forEachIndexed { x, on ->
                    drawCircle(
                        color = if (on) lit else unlit,
                        radius = cell * 0.4f,
                        center = Offset((x + 0.5f) * cell, (y + 0.5f) * cell),
                    )
                }
            }
        }
        Box(Modifier.padding(top = 12.dp)) { Period(text, FontFamily.Monospace) }
    }
}

@Composable
internal fun Period(text: ClockText, family: FontFamily) {
    if (text.period != null) {
        Text(
            text = text.period,
            style = MaterialTheme.typography.titleLarge.copy(fontFamily = family),
            color = MaterialTheme.colorScheme.secondary,
        )
    }
}

/** [size] is in dp, so a large system font cannot push the clock off the screen. */
@Composable
internal fun clockStyle(size: Dp, family: FontFamily, weight: FontWeight): TextStyle {
    val fontSize = with(LocalDensity.current) { size.toSp() }
    return TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontSize = fontSize,
        lineHeight = fontSize,
        // Drops the font's spare space above and below, so stacked lines sit close together.
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        // Equal-width digits, so the clock does not wobble as they change.
        fontFeatureSettings = "tnum",
        color = MaterialTheme.colorScheme.onBackground,
    )
}
