package com.example.minimalphone.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.minimalphone.domain.model.InstalledApp
import com.example.minimalphone.domain.usecase.SiteRules
import com.example.minimalphone.ui.components.AppRow
import com.example.minimalphone.ui.components.SearchField
import com.example.minimalphone.ui.components.SubScreen
import com.example.minimalphone.ui.state.AppUiState
import com.example.minimalphone.util.formatMinutes
import com.example.minimalphone.util.todayStamp

/** Sets a daily limit per app. [onSetLimit] gets null minutes when a limit is removed. */
@Composable
fun AppLimitsScreen(state: AppUiState, onSetLimit: (String, Int?) -> Unit, onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<InstalledApp?>(null) }

    val settings = state.settings
    val today = todayStamp()
    val matching = state.blockableApps.filter { it.label.contains(query.trim(), ignoreCase = true) }
    // A locked app stays listed here even if its limit has gone.
    val (limited, others) = matching.partition {
        it.packageName in settings.appLimits || settings.isLockedOn(today, it.packageName)
    }

    // The list would otherwise hold its place and hide the top group when an app joins it.
    val listState = rememberLazyListState()
    LaunchedEffect(limited.size) { listState.scrollToItem(0) }

    SubScreen("App limits", onBack) {
        SearchField(query, { query = it }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        if (!state.setup.usageAccess) {
            Text(
                text = "Limits need usage access. Allow it from the Today tab.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        LazyColumn(state = listState) {
            if (limited.isNotEmpty()) item(key = "limited") { ListHeading("With a limit") }
            items(limited, key = { it.packageName }) { app ->
                val locked = settings.isLockedOn(today, app.packageName)
                val used = state.usage?.minutesFor(app.packageName) ?: 0
                AppRow(
                    packageName = app.packageName,
                    label = app.label,
                    subtitle = if (locked) {
                        "Locked until midnight"
                    } else {
                        "${formatMinutes(used)} used of ${formatMinutes(settings.appLimits[app.packageName] ?: 0)}"
                    },
                    // No way out: a locked app cannot be edited until tomorrow.
                    modifier = Modifier.clickable(enabled = !locked, onClickLabel = "Change limit") { editing = app },
                )
            }
            item(key = "others") { ListHeading("No limit") }
            items(others, key = { it.packageName }) { app ->
                AppRow(
                    packageName = app.packageName,
                    label = app.label,
                    modifier = Modifier.clickable(onClickLabel = "Set limit") { editing = app },
                )
            }
        }
    }

    editing?.let { app ->
        LimitDialog(
            app = app,
            currentLimit = settings.appLimits[app.packageName],
            usedToday = state.usage?.minutesFor(app.packageName) ?: 0,
            protectLocks = settings.protectLocks,
            onSave = { onSetLimit(app.packageName, it) },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun ListHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
    )
}

@Composable
private fun LimitDialog(
    app: InstalledApp,
    currentLimit: Int?,
    usedToday: Int,
    protectLocks: Boolean,
    onSave: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    var minutes by remember { mutableIntStateOf(currentLimit ?: 30) }
    val locksNow = usedToday >= minutes

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(app.label) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${formatMinutes(minutes)} a day",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                MinuteSlider(minutes, { minutes = it }, step = 5, max = 180, label = "Limit", Modifier.fillMaxWidth())
                Text(
                    if (locksNow) {
                        "You've already used ${formatMinutes(usedToday)} today, so ${app.label} will lock " +
                            "right now until midnight. You can't undo this."
                    } else {
                        "When the time runs out, ${app.label} locks until midnight. You can't unlock it early."
                    },
                )
                val alsoBlocked = listOfNotNull(
                    "its website is blocked too".takeIf { SiteRules.hasWebsite(app.packageName) },
                    "it and FocusLite can't be uninstalled".takeIf { protectLocks },
                )
                if (alsoBlocked.isNotEmpty()) Text("Until then, ${alsoBlocked.joinToString(", and ")}.")
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(minutes)
                onDismiss()
            }) { Text(if (locksNow) "Lock for today" else "Set limit") }
        },
        dismissButton = {
            if (currentLimit != null) {
                TextButton(onClick = {
                    onSave(null)
                    onDismiss()
                }) { Text("Remove limit") }
            }
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
