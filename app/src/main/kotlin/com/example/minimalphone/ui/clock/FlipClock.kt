package com.example.minimalphone.ui.clock

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val FLIP_MILLIS = 450

/** A digital clock on split cards that turn over as digits change. */
@Composable
fun FlipClock(text: ClockText, showSeconds: Boolean) {
    BoxWithConstraints(Modifier.widthIn(max = 360.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
        val pairs = listOfNotNull(text.paddedHour, text.minute, text.second.takeIf { showSeconds })
        val groupGap = 14.dp
        val cardWidth = minOf(
            (maxWidth - groupGap * (pairs.size - 1) - CardGap * pairs.size) / (pairs.size * 2),
            76.dp,
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(groupGap)) {
                pairs.forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(CardGap)) {
                        pair.forEach { FlipCard(it, cardWidth) }
                    }
                }
            }
            if (text.period != null) {
                Box(Modifier.padding(top = 12.dp)) { Period(text, FontFamily.SansSerif) }
            }
        }
    }
}

private val CardGap = 4.dp

/**
 * One digit. The new digit's top half waits behind a flap showing the old top half. The flap
 * falls to the middle, then the new bottom half swings down to cover the old one.
 */
@Composable
private fun FlipCard(digit: Char, width: Dp) {
    var shown by remember { mutableStateOf(digit) }
    var next by remember { mutableStateOf(digit) }
    val fall = remember { Animatable(0f) }

    LaunchedEffect(digit) {
        if (digit != shown) {
            next = digit
            fall.snapTo(0f)
            fall.animateTo(1f, tween(FLIP_MILLIS, easing = FastOutSlowInEasing))
            shown = digit
            fall.snapTo(0f)
        }
    }

    val height = width * 1.5f
    Box(Modifier.size(width, height)) {
        val progress = fall.value
        Half(next, width, top = true)
        Half(shown, width, top = false)
        if (progress < 0.5f) {
            Half(shown, width, top = true, rotation = -180f * progress)
        } else {
            Half(next, width, top = false, rotation = 180f * (1f - progress))
        }
        // The hinge.
        Box(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(2.dp)
                .background(MaterialTheme.colorScheme.background),
        )
    }
}

@Composable
private fun Half(digit: Char, width: Dp, top: Boolean, rotation: Float = 0f) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                rotationX = rotation
                cameraDistance = 12f * density
            }
            .drawWithContent {
                val middle = size.height / 2
                clipRect(top = if (top) 0f else middle, bottom = if (top) middle else size.height) {
                    this@drawWithContent.drawContent()
                }
            }
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(digit.toString(), style = clockStyle(width * 1.1f, FontFamily.SansSerif, FontWeight.Bold))
    }
}
