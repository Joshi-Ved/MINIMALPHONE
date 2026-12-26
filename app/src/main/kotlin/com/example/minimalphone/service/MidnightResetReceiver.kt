package com.example.minimalphone.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.minimalphone.appContainer
import com.example.minimalphone.util.todayStamp
import com.example.minimalphone.util.trySaving
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Runs just after midnight, and starts tracking again in case it had stopped. */
class MidnightResetReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val appContext = context.applicationContext

        // Keeps the process alive until the write is finished.
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                trySaving("save the day stamp") {
                    appContext.appContainer.settingsRepository.setDailyResetStamp(todayStamp())
                }
            } finally {
                pendingResult.finish()
            }
        }

        FocusTrackingService.start(appContext)
    }
}
