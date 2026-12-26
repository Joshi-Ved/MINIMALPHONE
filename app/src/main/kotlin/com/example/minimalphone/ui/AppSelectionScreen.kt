package com.example.minimalphone.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.minimalphone.domain.model.AppBlockMode
import com.example.minimalphone.domain.model.FocusSettings
import com.example.minimalphone.domain.model.InstalledApp
import com.example.minimalphone.ui.components.AppRow
import com.example.minimalphone.ui.components.NoMatches
import com.example.minimalphone.ui.components.SearchField
import com.example.minimalphone.ui.components.SubScreen

/** Chooses the distracting apps, as a list to block or a list to allow. */
@Composable
fun AppSelectionScreen(
    apps: List<InstalledApp>,
    settings: FocusSettings,
    onTogglePackage: (String) -> Unit,
    onModeChanged: (AppBlockMode) -> Unit,
    onBack: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val blocking = settings.blockMode == AppBlockMode.BLOCK_SELECTED
    val selected = if (blocking) settings.blockedPackages else settings.allowedPackages

    // Ticked apps come first, but only as of opening the list: a row must not move away as it is tapped.
    val firstSelected = remember(blocking) { selected }
    val matching = apps.filter { it.label.contains(query.trim(), ignoreCase = true) }
        .sortedByDescending { it.packageName in firstSelected }

    SubScreen("Distracting apps", onBack) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            listOf(
                AppBlockMode.BLOCK_SELECTED to "Block ticked",
                AppBlockMode.ALLOW_ONLY_WHITELIST to "Allow only ticked",
            ).forEachIndexed { index, (mode, label) ->
                SegmentedButton(
                    selected = settings.blockMode == mode,
                    onClick = { onModeChanged(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, count = 2),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MaterialTheme.colorScheme.primary,
                        activeContentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) { Text(label) }
            }
        }
        Text(
            text = if (blocking) {
                "Tick the apps that distract you. Calls and system settings always work."
            } else {
                "Tick the apps you need. All others count as distracting, except calls and system settings."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        SearchField(query, { query = it }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        if (matching.isEmpty() && query.isNotBlank()) NoMatches(query)
        LazyColumn {
            items(
                items = matching,
                key = { it.packageName },
            ) { app ->
                val checked = app.packageName in selected
                AppRow(
                    packageName = app.packageName,
                    label = app.label,
                    modifier = Modifier.toggleable(checked, role = Role.Checkbox) { onTogglePackage(app.packageName) },
                    trailing = { Checkbox(checked = checked, onCheckedChange = null) },
                )
            }
        }
    }
}
