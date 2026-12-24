package com.example.minimalphone.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.minimalphone.ui.components.SubScreen
import com.example.minimalphone.util.formatMinutes
import kotlin.math.roundToInt

/** Sets the daily limit for all apps together. */
@Composable
fun SetLimitScreen(
    currentLimitMinutes: Int,
    onSave: (Int) -> Unit,
    onBack: () -> Unit,
) {
    var minutes by rememberSaveable(currentLimitMinutes) { mutableIntStateOf(currentLimitMinutes) }

    SubScreen("Daily limit", onBack) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Text(formatMinutes(minutes), style = MaterialTheme.typography.displayLarge)
            Text(
                text = "of screen time a day, across all apps",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.secondary,
            )
            MinuteSlider(minutes, { minutes = it }, step = 15, max = 8 * 60, label = "Daily limit")
            Button(onClick = { onSave(minutes) }, modifier = Modifier.fillMaxWidth()) { Text("Save limit") }
        }
    }
}

/** Picks a number of minutes from [step] to [max] in jumps of [step]. */
@Composable
fun MinuteSlider(
    minutes: Int,
    onChange: (Int) -> Unit,
    step: Int,
    max: Int,
    label: String,
    modifier: Modifier = Modifier,
) {
    Slider(
        value = minutes.toFloat(),
        onValueChange = { onChange(((it / step).roundToInt() * step).coerceIn(step, max)) },
        valueRange = step.toFloat()..max.toFloat(),
        modifier = modifier.semantics {
            contentDescription = label
            stateDescription = formatMinutes(minutes)
        },
    )
}
