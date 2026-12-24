package com.example.minimalphone.service

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.minimalphone.MainActivity
import com.example.minimalphone.R
import com.example.minimalphone.appContainer
import com.example.minimalphone.domain.model.FocusSession
import com.example.minimalphone.domain.model.PhaseKind
import com.example.minimalphone.util.nextMidnightMillis
import com.example.minimalphone.util.todayStamp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Runs all day: records screen time, locks apps over their limit and announces focus session phases. */
class FocusTrackingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val settingsRepository by lazy {
        appContainer.settingsRepository
    }

    private val usageRepository by lazy {
        appContainer.usageRepository
    }

    private var pollingJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var limitNotifiedDay: String? = null
    private var lastPhase: Triple<Long, PhaseKind, Int>? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        startForeground(TRACKING_NOTIFICATION_ID, buildTrackingNotification())
        scheduleMidnightReset()
        startPollingLoop()
        return START_STICKY
    }

    override fun onDestroy() {
        pollingJob?.cancel()
        serviceScope.cancel()
        releaseWakeLock()
        super.onDestroy()
    }

    private fun startPollingLoop() {
        pollingJob?.cancel()
        pollingJob = serviceScope.launch {
            while (isActive) {
                val settings = settingsRepository.observeSettings().first()

                if (usageRepository.hasUsageAccessPermission()) {
                    val usage = usageRepository.queryTodayUsage()
                    appContainer.statsRepository.record(usage, settings.dailyLimitMinutes)
                    appContainer.focusGuard.lockAppsOverLimit(settings, usage)

                    val overLimit = usage.totalForegroundMinutes >= settings.dailyLimitMinutes
                    if (overLimit && settings.lockModeEnabled && limitNotifiedDay != todayStamp()) {
                        limitNotifiedDay = todayStamp()
                        showAlert(
                            LIMIT_NOTIFICATION_ID,
                            getString(R.string.limit_reached_title),
                            getString(R.string.limit_reached_subtitle),
                        )
                    }
                }

                appContainer.homeKeeper.forgetIfLeft()

                val phaseEndsIn = updateSession(settings.focusSession)
                delay(minOf(POLL_INTERVAL_MS, phaseEndsIn ?: POLL_INTERVAL_MS))
            }
        }
    }

    /** Announces phase changes. Returns the time left in the current phase, or null if idle. */
    private suspend fun updateSession(session: FocusSession?): Long? {
        if (session == null) {
            lastPhase = null
            releaseWakeLock()
            return null
        }

        val now = System.currentTimeMillis()
        val phase = session.phaseAt(now)
        val phaseKey = Triple(session.startedAtMillis, phase.kind, phase.round)
        val changed = lastPhase != null && lastPhase != phaseKey
        lastPhase = phaseKey

        if (phase.kind == PhaseKind.DONE) {
            settingsRepository.setFocusSession(null)
            lastPhase = null
            releaseWakeLock()
            showAlert(
                SESSION_NOTIFICATION_ID,
                getString(R.string.session_done_title),
                getString(R.string.session_done_text),
            )
            return null
        }

        if (changed && phase.kind == PhaseKind.BREAK) {
            showAlert(
                SESSION_NOTIFICATION_ID,
                getString(R.string.session_break_title),
                getString(R.string.session_break_text, session.breakMinutes),
            )
        } else if (changed && phase.round > 1) {
            showAlert(
                SESSION_NOTIFICATION_ID,
                getString(R.string.session_focus_title),
                getString(R.string.session_focus_text, phase.round, session.rounds),
            )
        }
        holdWakeLock(session.endsAtMillis - now)
        return phase.remainingMillis
    }

    /** Without this the phone sleeps with its screen off, and the timer would finish late. */
    private fun holdWakeLock(millis: Long) {
        if (wakeLock?.isHeld == true) return
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FocusLite:session").apply {
            setReferenceCounted(false)
            acquire(millis + WAKE_LOCK_MARGIN_MS)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    private fun buildTrackingNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID_TRACKING)
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.tracking_notification_text))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun showAlert(id: Int, title: String, text: String) {
        val openIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .build()

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(id, notification)
    }

    private fun scheduleMidnightReset() {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val resetIntent = Intent(this, MidnightResetReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            RESET_REQUEST_CODE,
            resetIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            nextMidnightMillis(),
            pendingIntent,
        )
    }

    private fun createChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID_TRACKING,
                getString(R.string.channel_tracking_name),
                NotificationManager.IMPORTANCE_LOW,
            )
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID_ALERTS,
                getString(R.string.channel_alert_name),
                NotificationManager.IMPORTANCE_HIGH,
            )
        )
    }

    companion object {
        private const val CHANNEL_ID_TRACKING = "focus_tracking"
        private const val CHANNEL_ID_ALERTS = "focus_alerts"
        private const val TRACKING_NOTIFICATION_ID = 1001
        private const val LIMIT_NOTIFICATION_ID = 1002
        private const val RESET_REQUEST_CODE = 1003
        private const val SESSION_NOTIFICATION_ID = 1004
        private const val POLL_INTERVAL_MS = 15_000L
        private const val WAKE_LOCK_MARGIN_MS = 60_000L

        /** Starts the service, or makes a running one check again now. Safe to call at any time. */
        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, FocusTrackingService::class.java))
            } catch (e: IllegalStateException) {
                // Android 12+ refuses this from the background. The service starts again the next
                // time any FocusLite screen is opened.
                Log.w("FocusTrackingService", "Could not start in the background", e)
            }
        }
    }
}
