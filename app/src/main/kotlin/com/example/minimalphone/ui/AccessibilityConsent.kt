package com.example.minimalphone.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Returns what to do when the user taps "Accessibility". While it is off, this first says what the access
 * is for and what it costs, and opens Android's page only if the user agrees. While it is on, it offers
 * to turn it off.
 */
@Composable
fun rememberAccessibilityRequest(isOn: Boolean, onOpenSettings: () -> Unit, onTurnOff: () -> Unit): () -> Unit {
    var asking by rememberSaveable { mutableStateOf(false) }
    if (asking && isOn) {
        TurnOffDialog(
            onTurnOff = {
                asking = false
                onTurnOff()
            },
            onKeep = { asking = false },
        )
    } else if (asking) {
        AccessibilityConsentDialog(
            onAgree = {
                asking = false
                onOpenSettings()
            },
            onDecline = { asking = false },
        )
    }
    return { asking = true }
}

@Composable
private fun TurnOffDialog(onTurnOff: () -> Unit, onKeep: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text("Turn off accessibility access?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                Text("Payment apps such as Google Pay may refuse to pay while it is on.")
                Text("Your limits, sessions and schedules keep working without it. Website blocking, uninstall protection and double-tap to lock stop.")
                Text("If payments were already refused, restart your phone afterwards.")
            }
        },
        confirmButton = { TextButton(onClick = onTurnOff) { Text("Turn off") } },
        dismissButton = { TextButton(onClick = onKeep) { Text("Keep on") } },
    )
}

@Composable
private fun AccessibilityConsentDialog(onAgree: () -> Unit, onDecline: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDecline,
        title = { Text("Allow accessibility access?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                Text("Payment apps such as Google Pay may refuse to pay while this is on. Blocking apps works without it.")
                Text("With it, FocusLite can also:")
                Text("• see at once which app is open, to block apps you have limited without delay")
                Text("• read the address bar in browsers, to block the websites of those apps")
                Text(
                    "• read settings, app store, launcher and uninstall screens while an app is locked, " +
                        "and close pages that would remove the lock",
                )
                Text("• keep FocusLite as your home screen for its first day, and turn the screen off when you double-tap")
                Text("Nothing it reads is stored or leaves your phone.")
            }
        },
        confirmButton = { TextButton(onClick = onAgree) { Text("Agree") } },
        dismissButton = { TextButton(onClick = onDecline) { Text("Not now") } },
    )
}
