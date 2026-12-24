package com.example.minimalphone.ui.block

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.minimalphone.domain.model.BlockKind
import com.example.minimalphone.domain.model.BlockReason
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.domain.model.PhaseKind
import com.example.minimalphone.ui.clock.rememberCurrentTime
import com.example.minimalphone.ui.components.AppIcon
import com.example.minimalphone.util.formatCountdown
import com.example.minimalphone.util.formatMinuteOfDay
import com.example.minimalphone.util.formatMinutes
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId

private const val PAUSE_SECONDS = 10
private const val BREATH_MILLIS = 5_000

@Composable
private fun CenteredScreen(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/** Says why an app, or the website [host], is blocked. [onNewTab] adds a way out for browsers. */
@Composable
fun BlockedScreen(
    appName: String,
    packageName: String,
    reason: BlockReason,
    settings: FocusSettings,
    onLeave: () -> Unit,
    host: String? = null,
    onNewTab: (() -> Unit)? = null,
) {
    val blocked = host ?: appName
    val now = rememberCurrentTime(everySecond = true)
    val untilMidnight = Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay()).toMinutes().toInt()
    val opensAgain = "Opens again in ${formatMinutes(untilMidnight + 1)}"

    val (title, text, footer) = when (reason.kind) {
        BlockKind.APP_LIMIT -> Triple(
            "$blocked is locked for today",
            if (host == null) {
                "You've used all of today's time for this app. It stays locked until midnight."
            } else {
                "You've used all of today's time for $appName, so its website is locked until midnight too."
            },
            opensAgain,
        )
        BlockKind.DAILY_LIMIT -> Triple(
            "That's your day",
            "You've reached your ${formatMinutes(settings.dailyLimitMinutes)} screen-time limit.",
            opensAgain,
        )
        BlockKind.FOCUS_SESSION -> Triple(
            "You're focusing",
            "$blocked will wait until this round is over.",
            focusFooter(settings, now),
        )
        BlockKind.SCHEDULE -> Triple(
            reason.scheduleName,
            "$blocked is blocked during this schedule.",
            settings.schedules.firstOrNull { it.name == reason.scheduleName && it.isActiveAt(now) }
                ?.let { "Until ${formatMinuteOfDay(it.endMinute, settings.home.use24Hour)}" }
                ?: "This schedule has ended",
        )
        BlockKind.REMOVAL -> Triple(
            "Not until midnight",
            if (packageName == LocalContext.current.packageName) {
                "An app has used up its time today. Until midnight, FocusLite can't be removed or turned off."
            } else {
                "$appName has used up its time today. It can't be uninstalled until midnight."
            },
            "${formatMinutes(untilMidnight + 1)} to go",
        )
        BlockKind.BLOCK_LIST, BlockKind.PAUSE -> Triple(
            "$blocked is blocked",
            "It's on your block list.",
            null,
        )
    }

    CenteredScreen {
        AppIcon(packageName, Modifier.padding(bottom = 12.dp))
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.secondary,
            textAlign = TextAlign.Center,
        )
        if (footer != null) Text(footer, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onLeave, modifier = Modifier.fillMaxWidth()) { Text("Go to home screen") }
        if (onNewTab != null) {
            TextButton(onClick = onNewTab, modifier = Modifier.fillMaxWidth()) { Text("Open a new tab") }
        }
    }
}

private fun focusFooter(settings: FocusSettings, now: LocalDateTime): String {
    val phase = settings.focusSession?.phaseAt(now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
    return if (phase?.kind == PhaseKind.FOCUS) "${formatCountdown(phase.remainingMillis)} left" else "This round is over"
}

/** Asks for ten seconds of patience before [onOpen] can be chosen. */
@Composable
fun PauseScreen(appName: String, onOpen: () -> Unit, onLeave: () -> Unit) {
    var secondsLeft by rememberSaveable { mutableIntStateOf(PAUSE_SECONDS) }
    LaunchedEffect(Unit) {
        while (secondsLeft > 0) {
            delay(1_000L)
            secondsLeft--
        }
    }

    CenteredScreen {
        BreathingCircle()
        Spacer(Modifier.height(12.dp))
        Text("Take a breath", style = MaterialTheme.typography.headlineMedium)
        Text(
            text = "Do you still want to open $appName?",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.secondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onLeave, modifier = Modifier.fillMaxWidth()) { Text("Not now") }
        TextButton(onClick = onOpen, enabled = secondsLeft == 0, modifier = Modifier.fillMaxWidth()) {
            Text(if (secondsLeft > 0) "Open $appName in $secondsLeft" else "Open $appName")
        }
    }
}

@Composable
private fun BreathingCircle() {
    val breath = rememberInfiniteTransition(label = "breath").animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(BREATH_MILLIS, easing = LinearEasing), RepeatMode.Reverse),
        label = "size",
    )
    val ink = MaterialTheme.colorScheme.onBackground
    Canvas(Modifier.size(200.dp)) {
        val full = size.minDimension / 2
        drawCircle(ink.copy(alpha = 0.08f), radius = full)
        drawCircle(ink.copy(alpha = 0.16f), radius = full * breath.value)
        drawCircle(ink, radius = full * 0.35f * breath.value)
    }
}
