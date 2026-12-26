package com.example.minimalphone.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.minimalphone.domain.model.PhaseKind
import com.example.minimalphone.domain.model.UsageSnapshot
import com.example.minimalphone.domain.usecase.currentStreak
import com.example.minimalphone.ui.components.AppIcon
import com.example.minimalphone.ui.components.LinkRow
import com.example.minimalphone.ui.components.ProgressRing
import com.example.minimalphone.ui.components.Section
import com.example.minimalphone.ui.components.SwitchRow
import com.example.minimalphone.ui.components.TabScreen
import com.example.minimalphone.ui.state.AppUiState
import com.example.minimalphone.ui.state.SetupStatus
import com.example.minimalphone.util.formatMinutes
import com.example.minimalphone.util.todayStamp
import com.example.minimalphone.viewmodel.FocusViewModel
import com.example.minimalphone.viewmodel.Screen
import java.time.LocalDate

// ─────────────────────────────────────────────────────────────────────────────
// 📘 BEGINNER CONCEPT: Why is Compose "reactive"?
// ─────────────────────────────────────────────────────────────────────────────
// In traditional Android (XML layouts), you had to MANUALLY find a TextView
// and call textView.text = "new value" every time something changed.
//
// Jetpack Compose works differently:
//   1. You describe WHAT the UI should look like for a given state.
//   2. When the state changes, Compose automatically re-runs ("recomposes")
//      only the parts of the UI that depend on that state.
//
// This is called "declarative UI" — you declare the result, and the
// framework figures out how to get there.
// ─────────────────────────────────────────────────────────────────────────────

// ─────────────────────────────────────────────────────────────────────────────
// 📘 BEGINNER CONCEPT: What happens on recomposition?
// ─────────────────────────────────────────────────────────────────────────────
// "Recomposition" means Compose re-executes a @Composable function because
// some state it reads has changed.
//
// Example flow:
//   1. ViewModel fetches new usage data.
//   2. ViewModel updates MutableStateFlow with the new minutes.
//   3. collectAsStateWithLifecycle() detects the new value.
//   4. Compose sees that `state` changed and re-runs DashboardScreen.
//   5. The Text composables now show the latest real usage.
//
// Important: Compose is SMART — it only recomposes the composables that
// actually read the changed data.  Everything else stays untouched.
// ─────────────────────────────────────────────────────────────────────────────

/** The Today tab: what is left to set up, today's screen time, the limits and the most used apps. */
@Composable
fun DashboardScreen(state: AppUiState, viewModel: FocusViewModel) {
    val editLimit = rememberLimitEditor(state, viewModel::setAppLimit)

    TabScreen("Today") {
        SetupSection(state, viewModel)

        if (state.setup.usageAccess) {
            UsageRing(state)

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val streak = currentStreak(state.history, LocalDate.now())
                StatTile("Unlocks", state.usage?.unlockCount?.toString() ?: "–", Modifier.weight(1f))
                StatTile("Streak under your limit", formatDays(streak), Modifier.weight(1f))
            }
        }

        val session = state.settings.focusSession
        if (session != null && session.phaseAt(System.currentTimeMillis()).kind != PhaseKind.DONE) {
            Section {
                LinkRow("Focus session running", onClick = { viewModel.open(Screen.FOCUS) }, value = "Open")
            }
        }

        Section(title = "Limits") {
            val settings = state.settings
            LinkRow(
                title = "Daily limit",
                value = formatMinutes(settings.dailyLimitMinutes),
                onClick = { viewModel.open(Screen.SET_LIMIT) },
            )
            SwitchRow(
                title = "Lock at the daily limit",
                subtitle = "Blocks only your distracting apps. You can raise the limit at any time.",
                checked = settings.lockModeEnabled,
                onCheckedChange = viewModel::setLockModeEnabled,
            )
            LinkRow(
                title = "App limits",
                subtitle = "Apps lock until midnight when their time is up",
                value = if (settings.appLimits.isEmpty()) "None" else settings.appLimits.size.toString(),
                onClick = { viewModel.open(Screen.APP_LIMITS) },
            )
        }

        state.usage?.let { MostUsed(state, it, editLimit) }
    }
}

@Composable
private fun UsageRing(state: AppUiState) {
    val limit = state.settings.dailyLimitMinutes
    val used = state.usage?.totalForegroundMinutes
    val left = limit - (used ?: 0)

    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        ProgressRing(progress = (used ?: 0) / limit.toFloat()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = used?.let(::formatMinutes) ?: "–",
                    style = MaterialTheme.typography.displayLarge,
                )
                Text(
                    text = when {
                        used == null -> "Reading usage"
                        left > 0 -> "${formatMinutes(left)} left of ${formatMinutes(limit)}"
                        else -> "Limit of ${formatMinutes(limit)} reached"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}

/** "1 day" or "3 days". */
fun formatDays(days: Int): String = if (days == 1) "1 day" else "$days days"

/** A number with a label under it. */
@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(16.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
        }
    }
}

@Composable
private fun MostUsed(state: AppUiState, usage: UsageSnapshot, onEditLimit: (String) -> Unit) {
    val top = usage.usageByPackage.entries
        .filter { it.value >= 60_000L }
        .sortedByDescending { it.value }
        .take(5)
    if (top.isEmpty()) return

    Section(title = "Most used. Tap an app to limit it.") {
        top.forEach { (packageName, millis) ->
            UsageBarRow(
                packageName = packageName,
                label = state.labelOf(packageName),
                minutes = (millis / 60_000L).toInt(),
                fraction = millis / top.first().value.toFloat(),
                locked = state.settings.isLockedOn(todayStamp(), packageName),
                onClick = { onEditLimit(packageName) }.takeIf { state.canLimit(packageName) },
            )
        }
    }
}

/** An app with its time, and a bar showing that time next to the most-used app. [onClick] opens its limit. */
@Composable
fun UsageBarRow(
    packageName: String,
    label: String,
    minutes: Int,
    fraction: Float,
    locked: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = onClick != null, onClickLabel = "Set limit") { onClick?.invoke() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AppIcon(packageName)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, modifier = Modifier.weight(1f))
                Text(
                    text = if (locked) "Locked · ${formatMinutes(minutes)}" else formatMinutes(minutes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                    .height(4.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
            )
        }
    }
}

/** Lists only what is still missing, and disappears once blocking can work. */
@Composable
private fun SetupSection(state: AppUiState, viewModel: FocusViewModel) {
    val setup = state.setup
    // Waits for the first reading, so it does not flash up before the settings have loaded.
    val nothingChosen = state.usage != null && !state.settings.hasDistractingApps && state.settings.appLimits.isEmpty()
    // Accessibility is left out on purpose: it is optional, and stops payment apps from working. The home screen
    // is optional too, so on its own it does not keep this list open. Settings still offers it.
    val allowed = setup.copy(accessibility = true, defaultHome = true) == SetupStatus()
    if (allowed && !nothingChosen) return

    val askForNotifications = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        // Android stops showing the question after two refusals, so offer the settings page.
        if (!granted) viewModel.openNotificationSettings()
    }

    Section(title = "Finish setting up") {
        if (!setup.usageAccess) {
            LinkRow(
                title = "Allow usage access",
                subtitle = "Needed to measure screen time and block apps",
                onClick = viewModel::openUsageAccessSettings,
            )
        }
        if (!setup.coverApps) {
            LinkRow(
                title = "Allow covering blocked apps",
                subtitle = "Turn on \"Display over other apps\", so the block screen can open. Without it you only get a notification.",
                onClick = viewModel::openCoverAppsSettings,
            )
        }
        if (!setup.notifications) {
            LinkRow(
                title = "Allow notifications",
                subtitle = "For limits and focus sessions",
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        askForNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        viewModel.openNotificationSettings()
                    }
                },
            )
        }
        if (nothingChosen) {
            LinkRow(
                title = "Choose distracting apps",
                subtitle = "The ones to block while you focus. Nothing is blocked yet.",
                onClick = { viewModel.open(Screen.BLOCK_LIST) },
            )
        }
        if (!setup.defaultHome) {
            LinkRow(
                title = "Use as home screen",
                subtitle = "Optional. Replaces your current launcher.",
                onClick = { viewModel.open(Screen.HOME_SWITCH) },
            )
        }
    }
}
