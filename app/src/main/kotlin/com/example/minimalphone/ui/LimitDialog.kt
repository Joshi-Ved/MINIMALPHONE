package com.example.minimalphone.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.minimalphone.domain.model.InstalledApp
import com.example.minimalphone.domain.usecase.SiteRules
import com.example.minimalphone.ui.state.AppUiState
import com.example.minimalphone.util.formatMinutes

/** Returns a function that opens [LimitDialog] for an app. [onSetLimit] gets null minutes when a limit is removed. */
@Composable
fun rememberLimitEditor(state: AppUiState, onSetLimit: (String, Int?) -> Unit): (String) -> Unit {
    var editing by remember { mutableStateOf<String?>(null) }
    editing?.let { packageName ->
        LimitDialog(
            app = InstalledApp(packageName, state.labelOf(packageName)),
            currentLimit = state.settings.appLimits[packageName],
            usedToday = state.usage?.minutesFor(packageName) ?: 0,
            accessibility = state.setup.accessibility,
            protectLocks = state.settings.protectLocks,
            onSave = { onSetLimit(packageName, it) },
            onDismiss = { editing = null },
        )
    }
    return { editing = it }
}

/**
 * Sets, changes or removes one app's daily limit. Without [accessibility], websites and uninstalling cannot be
 * blocked, so nothing is promised about them.
 */
@Composable
fun LimitDialog(
    app: InstalledApp,
    currentLimit: Int?,
    usedToday: Int,
    accessibility: Boolean,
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
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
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
                    "its website is blocked too".takeIf { accessibility && SiteRules.hasWebsite(app.packageName) },
                    "it and FocusLite can't be uninstalled".takeIf { accessibility && protectLocks },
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
