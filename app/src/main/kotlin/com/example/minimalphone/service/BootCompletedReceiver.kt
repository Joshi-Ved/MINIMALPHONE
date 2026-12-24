package com.example.minimalphone.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Starts tracking again after a restart, and after an app update, which stops everything. */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED || intent?.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            FocusTrackingService.start(context)
        }
    }
}
