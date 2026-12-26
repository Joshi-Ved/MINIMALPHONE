package com.example.minimalphone.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.minimalphone.domain.model.DailyRecord
import com.example.minimalphone.domain.usecase.bestStreak
import com.example.minimalphone.domain.usecase.currentStreak
import com.example.minimalphone.ui.components.LinkRow
import com.example.minimalphone.ui.components.Section
import com.example.minimalphone.ui.components.TabScreen
import com.example.minimalphone.ui.state.AppUiState
import com.example.minimalphone.util.formatMinutes
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** The Stats tab: the last seven days, streaks and the most used apps. Calls [onLoadWeek] once a day. */
@Composable
fun StatsScreen(
    state: AppUiState,
    onLoadWeek: suspend () -> Unit,
    onSetLimit: (String, Int?) -> Unit,
    onOpenUsageAccess: () -> Unit,
) {
    val editLimit = rememberLimitEditor(state, onSetLimit)
    val today = LocalDate.now()
    val hasAccess = state.setup.usageAccess
    LaunchedEffect(today, hasAccess) { if (hasAccess) onLoadWeek() }

    TabScreen("Stats") {
        if (!hasAccess) {
            Section {
                LinkRow(
                    title = "Allow usage access",
                    subtitle = "Stats appear here once FocusLite can measure screen time",
                    onClick = onOpenUsageAccess,
                )
            }
        }

        WeekChart(state.history, today, state.settings.dailyLimitMinutes)

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile("Current streak", formatDays(currentStreak(state.history, today)), Modifier.weight(1f))
                StatTile("Best streak", formatDays(bestStreak(state.history, today)), Modifier.weight(1f))
            }
            Text(
                text = "A streak counts finished days in a row under your daily limit.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(start = 4.dp),
            )
        }

        val top = state.weekByPackage.orEmpty().entries
            .filter { it.value >= 60_000L }
            .sortedByDescending { it.value }
            .take(8)
        if (top.isNotEmpty()) {
            Section(title = "Most used, last 7 days") {
                top.forEach { (packageName, millis) ->
                    UsageBarRow(
                        packageName = packageName,
                        label = state.labelOf(packageName),
                        minutes = (millis / 60_000L).toInt(),
                        fraction = millis / top.first().value.toFloat(),
                        onClick = { editLimit(packageName) }.takeIf { state.canLimit(packageName) },
                    )
                }
            }
        }
    }
}

/** Seven days of screen time. Tapping a day shows its numbers above the chart. */
@Composable
private fun WeekChart(history: List<DailyRecord>, today: LocalDate, limitMinutes: Int) {
    var selectedDay by remember(today) { mutableStateOf(today) }
    val byDate = history.associateBy { it.date }
    val days = (6L downTo 0L).map(today::minusDays)
    val recorded = days.mapNotNull(byDate::get)
    val top = maxOf(recorded.maxOfOrNull { it.minutes } ?: 0, limitMinutes) * 1.1f

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val selected = byDate[selectedDay]
        Column(Modifier.padding(start = 4.dp)) {
            Text(
                text = selected?.let { formatMinutes(it.minutes) } ?: "No data",
                style = MaterialTheme.typography.displayLarge,
            )
            val dayName = if (selectedDay == today) "Today" else {
                selectedDay.format(DateTimeFormatter.ofPattern("EEEE, d MMMM"))
            }
            Text(
                text = listOfNotNull(dayName, selected?.let { unlocksText(it.unlocks) }).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
        }

        Box(Modifier.fillMaxWidth().height(180.dp)) {
            Row(Modifier.fillMaxSize()) {
                days.forEach { day ->
                    val minutes = byDate[day]?.minutes
                    val isSelected = day == selectedDay
                    val spoken = "${day.format(DateTimeFormatter.ofPattern("EEEE"))}, " +
                        (minutes?.let(::formatMinutes) ?: "no data")
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .selectable(selected = isSelected) { selectedDay = day }
                            .semantics { contentDescription = spoken },
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        if (minutes != null && minutes > 0) {
                            Box(
                                Modifier
                                    .width(20.dp)
                                    .fillMaxHeight((minutes / top).coerceIn(0.01f, 1f))
                                    .background(
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outline
                                        },
                                        shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                                    ),
                            )
                        }
                    }
                }
            }
            val line = MaterialTheme.colorScheme.secondary
            Canvas(Modifier.fillMaxSize()) {
                val y = size.height * (1f - limitMinutes / top)
                drawLine(
                    color = line,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                )
            }
        }

        Row(Modifier.fillMaxWidth()) {
            days.forEach { day ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        text = day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (day == selectedDay) FontWeight.Bold else FontWeight.Normal,
                        ),
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
        }

        val average = if (recorded.isEmpty()) null else recorded.sumOf { it.minutes } / recorded.size
        Text(
            text = listOfNotNull(
                "Dashed line: ${formatMinutes(limitMinutes)} limit",
                average?.let { "Average ${formatMinutes(it)}" },
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

private fun unlocksText(count: Int) = if (count == 1) "1 unlock" else "$count unlocks"
