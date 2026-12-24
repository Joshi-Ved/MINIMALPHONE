package com.example.minimalphone.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.minimalphone.domain.model.FocusSchedule
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.ui.components.LinkRow
import com.example.minimalphone.ui.components.Section
import com.example.minimalphone.ui.components.SubScreen
import com.example.minimalphone.util.formatMinuteOfDay
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

private val Weekdays = DayOfWeek.entries.take(5).toSet()
private val EveryDay = DayOfWeek.entries.toSet()

private fun newSchedule(name: String, start: Int, end: Int, days: Set<DayOfWeek>) =
    FocusSchedule(UUID.randomUUID().toString(), name, start, end, days)

/** Lists, adds, edits and deletes the weekly blocking times. */
@Composable
fun SchedulesScreen(
    settings: FocusSettings,
    onSave: (FocusSchedule) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit,
) {
    var editing by remember { mutableStateOf<FocusSchedule?>(null) }
    val use24Hour = settings.home.use24Hour

    SubScreen("Schedules", onBack) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            if (settings.schedules.isNotEmpty()) {
                Section {
                    settings.schedules.forEach { schedule ->
                        ScheduleRow(
                            schedule = schedule,
                            use24Hour = use24Hour,
                            onClick = { editing = schedule },
                            onEnabledChange = { onSave(schedule.copy(enabled = it)) },
                        )
                    }
                }
            }
            Section(title = "Add a schedule") {
                LinkRow("Bedtime", { editing = newSchedule("Bedtime", 22 * 60, 7 * 60, EveryDay) }, value = "Every night")
                LinkRow("Work", { editing = newSchedule("Work", 9 * 60, 17 * 60, Weekdays) }, value = "Weekdays")
                LinkRow("Custom", { editing = newSchedule("Focus time", 18 * 60, 20 * 60, EveryDay) })
            }
            Text(
                text = "Your distracting apps are blocked during these hours.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    editing?.let { schedule ->
        val saved = settings.schedules.any { it.id == schedule.id }
        ScheduleDialog(
            initial = schedule,
            use24Hour = use24Hour,
            onSave = onSave,
            onDelete = if (saved) ({ onDelete(schedule.id) }) else null,
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun ScheduleRow(
    schedule: FocusSchedule,
    use24Hour: Boolean,
    onClick: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Edit schedule", onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(schedule.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = "${formatMinuteOfDay(schedule.startMinute, use24Hour)} to " +
                    "${formatMinuteOfDay(schedule.endMinute, use24Hour)}, ${daysText(schedule.days)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        Switch(
            checked = schedule.enabled,
            onCheckedChange = onEnabledChange,
            modifier = Modifier.semantics { contentDescription = schedule.name },
        )
    }
}

private fun daysText(days: Set<DayOfWeek>): String = when (days) {
    EveryDay -> "every day"
    Weekdays -> "weekdays"
    EveryDay - Weekdays -> "weekends"
    else -> days.sorted().joinToString(" ", transform = ::shortName)
}

private fun shortName(day: DayOfWeek) = day.getDisplayName(TextStyle.SHORT, Locale.getDefault())

private enum class TimeField { START, END }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleDialog(
    initial: FocusSchedule,
    use24Hour: Boolean,
    onSave: (FocusSchedule) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(initial) }
    var pickingTime by remember { mutableStateOf<TimeField?>(null) }
    val valid = draft.name.isNotBlank() && draft.days.isNotEmpty() && draft.startMinute != draft.endMinute

    pickingTime?.let { field ->
        TimeDialog(
            title = if (field == TimeField.START) "Starts at" else "Ends at",
            minuteOfDay = if (field == TimeField.START) draft.startMinute else draft.endMinute,
            use24Hour = use24Hour,
            onPick = {
                draft = if (field == TimeField.START) draft.copy(startMinute = it) else draft.copy(endMinute = it)
            },
            onDismiss = { pickingTime = null },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (onDelete == null) "New schedule" else "Edit schedule") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { draft = draft.copy(name = it.take(30)) },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { pickingTime = TimeField.START }) {
                        Text("From ${formatMinuteOfDay(draft.startMinute, use24Hour)}")
                    }
                    TextButton(onClick = { pickingTime = TimeField.END }) {
                        Text("To ${formatMinuteOfDay(draft.endMinute, use24Hour)}")
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DayOfWeek.entries.forEach { day ->
                        val selected = day in draft.days
                        FilterChip(
                            selected = selected,
                            onClick = { draft = draft.copy(days = if (selected) draft.days - day else draft.days + day) },
                            label = { Text(shortName(day)) },
                        )
                    }
                }
                if (draft.startMinute == draft.endMinute) Text("Choose different start and end times.")
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(draft.copy(name = draft.name.trim()))
                    onDismiss()
                },
                enabled = valid,
            ) { Text("Save") }
        },
        dismissButton = {
            if (onDelete != null) {
                TextButton(onClick = {
                    onDelete()
                    onDismiss()
                }) { Text("Delete") }
            }
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(
    title: String,
    minuteOfDay: Int,
    use24Hour: Boolean,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val time = rememberTimePickerState(minuteOfDay / 60, minuteOfDay % 60, use24Hour)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimeInput(time) },
        confirmButton = {
            TextButton(onClick = {
                onPick(time.hour * 60 + time.minute)
                onDismiss()
            }) { Text("Set time") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
