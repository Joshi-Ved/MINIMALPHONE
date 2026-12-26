package com.example.minimalphone.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.minimalphone.domain.model.ClockStyle
import com.example.minimalphone.domain.model.HomeSettings
import com.example.minimalphone.domain.model.InstalledApp
import com.example.minimalphone.ui.clock.Clock
import com.example.minimalphone.ui.components.AppRow
import com.example.minimalphone.ui.components.LinkRow
import com.example.minimalphone.ui.components.NoMatches
import com.example.minimalphone.ui.components.SearchField
import com.example.minimalphone.ui.components.Section
import com.example.minimalphone.ui.components.SubScreen
import com.example.minimalphone.ui.components.SwitchRow
import com.example.minimalphone.ui.state.AppUiState
import com.example.minimalphone.util.formatDayAndTime
import com.example.minimalphone.viewmodel.FocusViewModel
import com.example.minimalphone.viewmodel.Screen

/** Settings for the home screen: layout, background and gestures. */
@Composable
fun HomeSetupScreen(state: AppUiState, viewModel: FocusViewModel) {
    val home = state.settings.home
    fun appName(packageName: String?) = packageName?.let(state::labelOf) ?: "Nothing"
    var confirmWallpaper by rememberSaveable { mutableStateOf(false) }
    val changeAccessibility = rememberAccessibilityRequest(
        isOn = state.setup.accessibility,
        onOpenSettings = viewModel::openAccessibilitySettings,
        onTurnOff = viewModel::turnOffAccessibility,
    )

    if (confirmWallpaper) {
        AlertDialog(
            onDismissRequest = { confirmWallpaper = false },
            title = { Text("Replace your wallpaper?") },
            text = {
                Text(
                    "Your home screen wallpaper becomes plain black. Your lock screen stays the same. FocusLite " +
                        "can't bring the old picture back, so make sure you still have it.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmWallpaper = false
                    viewModel.usePlainWallpaper()
                }) { Text("Use black") }
            },
            dismissButton = { TextButton(onClick = { confirmWallpaper = false }) { Text("Cancel") } },
        )
    }

    SubScreen("Home screen", viewModel::back) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            if (!state.setup.defaultHome) {
                Section {
                    LinkRow("Use FocusLite as home screen", { viewModel.open(Screen.HOME_SWITCH) })
                }
            }
            Section(title = "Layout") {
                LinkRow("Clock", { viewModel.open(Screen.CLOCK) }, value = home.clockStyle.label)
                LinkRow(
                    title = "Favourite apps",
                    value = (home.favourites ?: state.suggestedFavourites).size.toString(),
                    onClick = { viewModel.open(Screen.FAVOURITES) },
                )
            }
            Section(title = "Background") {
                SwitchRow(
                    title = "Show my wallpaper",
                    subtitle = "The same picture stays in view as you swipe home",
                    checked = home.showWallpaper,
                    onCheckedChange = { on -> viewModel.updateHome { it.copy(showWallpaper = on) } },
                )
                if (home.showWallpaper) {
                    LinkRow(
                        title = "Change wallpaper",
                        subtitle = "Used by FocusLite and your phone's own home screen",
                        onClick = viewModel::chooseWallpaper,
                    )
                } else {
                    LinkRow(
                        title = "Use a plain black wallpaper",
                        subtitle = "Hides the flash of your phone's own home screen when you swipe home",
                        onClick = { confirmWallpaper = true },
                    )
                }
            }
            Section(title = "Gestures") {
                LinkRow("Swipe left", { viewModel.open(Screen.SWIPE_LEFT) }, value = appName(home.swipeLeftPackage))
                LinkRow("Swipe right", { viewModel.open(Screen.SWIPE_RIGHT) }, value = appName(home.swipeRightPackage))
                if (state.setup.accessibility) {
                    SwitchRow(
                        title = "Double-tap to lock",
                        checked = home.doubleTapToLock,
                        onCheckedChange = { on -> viewModel.updateHome { it.copy(doubleTapToLock = on) } },
                    )
                } else {
                    LinkRow(
                        title = "Double-tap to lock",
                        subtitle = "Needs accessibility access",
                        value = "Off",
                        onClick = changeAccessibility,
                    )
                }
            }
            Text(
                text = "On the home screen, swipe up for all apps. Touch and hold an app for its options, or an empty spot for this page.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

/** Switches between FocusLite's home screen and the phone's own. */
@Composable
fun HomeSwitchScreen(state: AppUiState, onOpenHomeSettings: () -> Unit, onBack: () -> Unit) {
    val usingFocusLite = state.setup.defaultHome
    val keptUntil = state.settings.homeKeptUntil()?.takeIf { usingFocusLite }
        ?.let { formatDayAndTime(it, state.settings.home.use24Hour) }

    SubScreen("Switch home screen", onBack) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Section {
                HomeChoice("FocusLite", "Clock, favourites and all apps as plain text", usingFocusLite, true, onOpenHomeSettings)
                HomeChoice(
                    title = "System",
                    subtitle = if (keptUntil != null) "Available $keptUntil" else "Your phone's own home screen",
                    selected = !usingFocusLite,
                    enabled = keptUntil == null,
                    onChoose = onOpenHomeSettings,
                )
            }
            Text(
                text = when {
                    keptUntil != null -> "FocusLite stays your home screen for its first day. After that, switch whenever you like."
                    usingFocusLite -> "Android asks you to confirm: choose your phone's own launcher in the list that opens."
                    else -> "Android asks you to confirm: choose FocusLite in the list that opens. " +
                        "It then stays your home screen for 24 hours. After that, switch whenever you like."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun HomeChoice(title: String, subtitle: String, selected: Boolean, enabled: Boolean, onChoose: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected, enabled = enabled, role = Role.RadioButton) { if (!selected) onChoose() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Column {
            val color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.secondary
            Text(title, style = MaterialTheme.typography.bodyLarge, color = color)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
        }
    }
}

/** Swipes through the clocks, each showing the real time, and sets clock options. */
@Composable
fun ClockPickerScreen(home: HomeSettings, onUpdate: ((HomeSettings) -> HomeSettings) -> Unit, onBack: () -> Unit) {
    val styles = ClockStyle.entries
    val pager = rememberPagerState(initialPage = home.clockStyle.ordinal) { styles.size }
    val shown = styles[pager.currentPage]

    SubScreen("Clock", onBack) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            HorizontalPager(pager, Modifier.fillMaxWidth().height(360.dp)) { page ->
                Box(Modifier.fillMaxWidth().height(360.dp).padding(horizontal = 24.dp), Alignment.Center) {
                    Clock(styles[page], home.use24Hour, home.showSeconds)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                styles.forEach { style ->
                    val color = if (style == shown) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                    Box(Modifier.size(8.dp).background(color, CircleShape))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(shown.label, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = shown.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            val inUse = shown == home.clockStyle
            Button(
                onClick = { onUpdate { it.copy(clockStyle = shown) } },
                enabled = !inUse,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            ) { Text(if (inUse) "In use" else "Use this clock") }

            Section(Modifier.padding(horizontal = 16.dp)) {
                SwitchRow("24-hour time", home.use24Hour, { on -> onUpdate { it.copy(use24Hour = on) } })
                SwitchRow("Show seconds", home.showSeconds, { on -> onUpdate { it.copy(showSeconds = on) } })
                SwitchRow("Show date", home.showDate, { on -> onUpdate { it.copy(showDate = on) } })
            }
        }
    }
}

/** Chooses up to [HomeSettings.MAX_FAVOURITES] apps for the home screen. */
@Composable
fun FavouritesScreen(state: AppUiState, onUpdate: ((HomeSettings) -> HomeSettings) -> Unit, onBack: () -> Unit) {
    val installed = state.apps.map { it.packageName }.toSet()
    val chosen = (state.settings.home.favourites ?: state.suggestedFavourites).filter { it in installed }
    val full = chosen.size >= HomeSettings.MAX_FAVOURITES
    var query by rememberSaveable { mutableStateOf("") }
    // Favourites come first, but only as of opening the list: a row must not move away as it is tapped.
    val firstChosen = remember(state.apps.isEmpty()) { chosen }
    val matching = state.apps.filter { it.label.contains(query.trim(), ignoreCase = true) }
        .sortedByDescending { it.packageName in firstChosen }

    SubScreen("Favourite apps", onBack) {
        Text(
            text = "${chosen.size} of ${HomeSettings.MAX_FAVOURITES}. They appear in the order you tick them.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        SearchField(query, { query = it }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        if (matching.isEmpty() && query.isNotBlank()) NoMatches(query)
        LazyColumn {
            items(matching, key = { it.packageName }) { app ->
                val checked = app.packageName in chosen
                val enabled = checked || !full
                AppRow(
                    packageName = app.packageName,
                    label = app.label,
                    modifier = Modifier.toggleable(checked, enabled, Role.Checkbox) {
                        onUpdate { it.withFavouriteToggled(app.packageName, state.suggestedFavourites, installed) }
                    },
                    trailing = { Checkbox(checked = checked, onCheckedChange = null, enabled = enabled) },
                )
            }
        }
    }
}

/** Chooses the app a swipe opens. [onSelect] gets null for "Nothing". */
@Composable
fun SwipeAppScreen(
    title: String,
    apps: List<InstalledApp>,
    selected: String?,
    onSelect: (String?) -> Unit,
    onBack: () -> Unit,
) {
    fun choose(packageName: String?) {
        onSelect(packageName)
        onBack()
    }

    var query by rememberSaveable { mutableStateOf("") }
    val matching = apps.filter { it.label.contains(query.trim(), ignoreCase = true) }

    SubScreen(title, onBack) {
        SearchField(query, { query = it }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        if (matching.isEmpty() && query.isNotBlank()) NoMatches(query)
        LazyColumn {
            if (query.isBlank()) {
                item(key = "nothing") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected == null, role = Role.RadioButton) { choose(null) }
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Nothing", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        RadioButton(selected = selected == null, onClick = null)
                    }
                }
            }
            items(matching, key = { it.packageName }) { app ->
                val isSelected = app.packageName == selected
                AppRow(
                    packageName = app.packageName,
                    label = app.label,
                    modifier = Modifier.selectable(isSelected, role = Role.RadioButton) { choose(app.packageName) },
                    trailing = { RadioButton(selected = isSelected, onClick = null) },
                )
            }
        }
    }
}
