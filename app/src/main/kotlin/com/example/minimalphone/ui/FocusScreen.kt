package com.example.minimalphone.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.minimalphone.domain.model.AppBlockMode
import com.example.minimalphone.domain.model.FocusSession
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.domain.model.PhaseKind
import com.example.minimalphone.ui.clock.rememberCurrentTime
import com.example.minimalphone.ui.components.ChoiceChip
import com.example.minimalphone.ui.components.LinkRow
import com.example.minimalphone.ui.components.ProgressRing
import com.example.minimalphone.ui.components.Section
import com.example.minimalphone.ui.components.SwitchRow
import com.example.minimalphone.ui.components.TabScreen
import com.example.minimalphone.ui.state.AppUiState
import com.example.minimalphone.util.formatCountdown
import com.example.minimalphone.util.formatMinutes
import com.example.minimalphone.viewmodel.Screen
import java.time.ZoneId

/** The Focus tab: plans a session or shows the running one, and sets which apps distract and when they are blocked. */
@Composable
fun FocusScreen(
    state: AppUiState,
    onStart: (focusMinutes: Int, breakMinutes: Int, rounds: Int) -> Unit,
    onEnd: () -> Unit,
    onOpen: (Screen) -> Unit,
    onPauseChange: (Boolean) -> Unit,
    onAlwaysBlockChange: (Boolean) -> Unit,
) {
    val nowMillis = rememberCurrentTime(everySecond = true)
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val session = state.settings.focusSession?.takeIf { it.phaseAt(nowMillis).kind != PhaseKind.DONE }

    TabScreen("Focus") {
        if (session != null) {
            RunningSession(session, nowMillis, onEnd)
        } else {
            SessionSetup(onStart)
        }
        Section(title = "Distracting apps") {
            val settings = state.settings
            LinkRow(
                title = "Choose apps",
                subtitle = when {
                    !settings.hasDistractingApps -> "Nothing is blocked until you choose some"
                    else -> "Blocked in every focus session"
                },
                value = distractingSummary(settings),
                onClick = { onOpen(Screen.BLOCK_LIST) },
            )
            LinkRow(
                title = "Schedules",
                subtitle = "Block them at set times, such as bedtime",
                value = settings.schedules.count { it.enabled }.let { if (it == 0) "Off" else "$it on" },
                onClick = { onOpen(Screen.SCHEDULES) },
            )
            SwitchRow(
                title = "Pause before opening",
                subtitle = "Ten seconds to breathe and reconsider",
                checked = settings.pauseEnabled,
                onCheckedChange = onPauseChange,
            )
            SwitchRow(
                title = "Always block",
                subtitle = "Keeps them blocked all the time",
                checked = settings.premiumEnabled,
                onCheckedChange = onAlwaysBlockChange,
            )
        }
    }
}

/** A few words on which apps count as distracting, for use beside a setting. */
fun distractingSummary(settings: FocusSettings): String = when (settings.blockMode) {
    AppBlockMode.BLOCK_SELECTED ->
        when (val count = settings.blockedPackages.size) {
            0 -> "None chosen"
            1 -> "1 app"
            else -> "$count apps"
        }
    AppBlockMode.ALLOW_ONLY_WHITELIST -> "All except ${settings.allowedPackages.size}"
}

@Composable
private fun RunningSession(session: FocusSession, nowMillis: Long, onEnd: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    val phase = session.phaseAt(nowMillis)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        ProgressRing(progress = 1f - phase.remainingMillis / phase.totalMillis.toFloat(), diameter = 280.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(formatCountdown(phase.remainingMillis), style = MaterialTheme.typography.displayLarge)
                Text(
                    text = if (phase.kind == PhaseKind.BREAK) "Break" else "Focus ${phase.round} of ${session.rounds}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
        OutlinedButton(onClick = { confirming = true }) { Text("End session") }
    }

    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("End this session?") },
            text = { Text("Your distracting apps will open again.") },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    onEnd()
                }) { Text("End session") }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Keep going") } },
        )
    }
}

@Composable
private fun SessionSetup(onStart: (Int, Int, Int) -> Unit) {
    var focusMinutes by rememberSaveable { mutableIntStateOf(25) }
    var breakMinutes by rememberSaveable { mutableIntStateOf(5) }
    var rounds by rememberSaveable { mutableIntStateOf(1) }

    Choice("Focus for", listOf(15, 25, 45, 60), focusMinutes, { focusMinutes = it }) { "$it min" }
    Choice("Rounds", listOf(1, 2, 3, 4), rounds, { rounds = it }) { "$it" }
    if (rounds > 1) {
        Choice("Break between rounds", listOf(5, 10, 15), breakMinutes, { breakMinutes = it }) { "$it min" }
    }

    val total = focusMinutes * rounds + breakMinutes * (rounds - 1)
    Box(Modifier.fillMaxWidth()) {
        Button(onClick = { onStart(focusMinutes, breakMinutes, rounds) }, modifier = Modifier.fillMaxWidth()) {
            Text("Start ${formatMinutes(total)} session")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choice(title: String, options: List<Int>, selected: Int, onSelect: (Int) -> Unit, label: (Int) -> String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                ChoiceChip(label(option), selected = option == selected) { onSelect(option) }
            }
        }
    }
}
