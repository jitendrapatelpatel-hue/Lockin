package com.example.blocking

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.StudyAnalyticsStore
import com.example.data.TimerKind
import com.example.data.UsageStatsHelper
import com.example.widget.LockInWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AppBlockerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null
    private var lastBlockedPkg: String = ""
    private var lastBlockedAtMs: Long = 0L
    private var lastNotifUpdateMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val snap = BlockConfigStore.loadTimerSnapshot(this)
        val hasRunningTimer = snap?.running == true
        if (!BlockConfigStore.isProtectionEnabled(this) && !hasRunningTimer) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildGuardNotification(snap)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to enter foreground: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }

        LockInWidgetProvider.updateAllWidgets(this)
        startMonitoringLoop()
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val hasRunningTimer = BlockConfigStore.loadTimerSnapshot(this)?.running == true
        if (BlockConfigStore.isProtectionEnabled(this) || hasRunningTimer) {
            scheduleRestart(this, delayMs = 1_500L)
        }
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        val hasRunningTimer = BlockConfigStore.loadTimerSnapshot(this)?.running == true
        if (BlockConfigStore.isProtectionEnabled(this) || hasRunningTimer) {
            scheduleRestart(this, delayMs = 2_000L)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startMonitoringLoop() {
        if (monitorJob?.isActive == true) return
        monitorJob = serviceScope.launch {
            while (isActive) {
                val snap = BlockConfigStore.loadTimerSnapshot(this@AppBlockerService)
                val nowEpoch = System.currentTimeMillis()

                // 1. Persist live elapsed study time AND check background completion
                if (snap != null && snap.running && !snap.isBreakPhase && snap.sessionToken.isNotBlank()) {
                    val elapsedSec = if (snap.timerKind == TimerKind.STOPWATCH) {
                        ((nowEpoch - snap.startEpochMs) / 1000L).toInt().coerceAtLeast(snap.elapsedStopwatchSeconds)
                    } else {
                        val remSec = ((snap.targetEndEpochMs - nowEpoch + 999L) / 1000L).toInt().coerceAtLeast(0)
                        ((snap.plannedMinutes * 60) - remSec).coerceAtLeast(0)
                    }
                    if (elapsedSec > 0) {
                        StudyAnalyticsStore.flushSessionProgress(
                            context = this@AppBlockerService,
                            sessionToken = snap.sessionToken,
                            elapsedSeconds = elapsedSec,
                            subject = snap.subject,
                            mode = snap.mode,
                        )
                    }
                }
                if (snap != null && snap.running && !snap.isBreakPhase && snap.timerKind != TimerKind.STOPWATCH) {
                    if (snap.targetEndEpochMs in 1..nowEpoch) {
                        BlockConfigStore.saveTimerSnapshot(
                            this@AppBlockerService,
                            snap.copy(
                                running = false,
                                paused = false,
                                remainingSeconds = 0,
                                pendingCompletion = true,
                                pendingCompletedMinutes = snap.plannedMinutes,
                                pendingSubject = snap.subject,
                                pendingMode = snap.mode,
                            )
                        )
                        postCompletionNotification(snap.subject, snap.plannedMinutes, snap.mode.displayName)
                        LockInWidgetProvider.updateAllWidgets(this@AppBlockerService)
                    }
                }

                // Update persistent notification roughly every 5 seconds when timer is running
                val nowRealtime = SystemClock.elapsedRealtime()
                if (nowRealtime - lastNotifUpdateMs >= if (snap?.running == true) 5_000L else 30_000L) {
                    lastNotifUpdateMs = nowRealtime
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    nm?.notify(NOTIFICATION_ID, buildGuardNotification(BlockConfigStore.loadTimerSnapshot(this@AppBlockerService)))
                }

                val activeTimerNow = BlockConfigStore.loadTimerSnapshot(this@AppBlockerService)?.running == true
                if (!BlockConfigStore.isProtectionEnabled(this@AppBlockerService) && !activeTimerNow) {
                    stopSelf()
                    break
                }

                // 2. Fallback foreground usage check (for devices where Usage Access is enabled)
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                val screenOn = pm?.isInteractive ?: true
                if (screenOn && BlockConfigStore.isProtectionEnabled(this@AppBlockerService) &&
                    UsageStatsHelper.hasUsageStatsPermission(this@AppBlockerService)
                ) {
                    val fgPkg = UsageStatsHelper.queryCurrentForegroundPackage(this@AppBlockerService)
                    if (!fgPkg.isNullOrBlank() && fgPkg != packageName) {
                        val decision = BlockConfigStore.evaluateBlock(this@AppBlockerService, fgPkg)
                        if (decision.blocked) {
                            if (fgPkg != lastBlockedPkg || nowRealtime - lastBlockedAtMs >= BLOCK_COOLDOWN_MS) {
                                lastBlockedPkg = fgPkg
                                lastBlockedAtMs = nowRealtime
                                launchBlockedShield(decision)
                            }
                        }
                    }
                }
                delay(if (screenOn) POLL_INTERVAL_MS else IDLE_POLL_INTERVAL_MS)
            }
        }
    }

    private fun launchBlockedShield(decision: BlockDecision) {
        val intent = Intent(this, BlockedOverlayActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(BlockedOverlayActivity.EXTRA_APP_NAME, decision.appName)
            putExtra(BlockedOverlayActivity.EXTRA_MODE_NAME, decision.modeName)
            putExtra(BlockedOverlayActivity.EXTRA_REASON, decision.reason)
            putExtra(BlockedOverlayActivity.EXTRA_USED_MIN, decision.usedMinutes)
            putExtra(BlockedOverlayActivity.EXTRA_CAP_MIN, decision.capMinutes)
            putExtra(BlockedOverlayActivity.EXTRA_SESSION_ACTIVE, decision.sessionActive)
        }
        runCatching { startActivity(intent) }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "lockd Always-On Guard", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shows background focus timer and app blocking status."
                    setShowBadge(false)
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(ALERT_CHANNEL_ID, "lockd Focus Alerts", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Notifies you when a focus session or Pomodoro cycle completes."
                }
            )
        }
    }

    private fun postCompletionNotification(subject: String, minutes: Int, modeName: String) {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            1,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Focus session complete!")
            .setContentText("Finished ${minutes}m of $subject ($modeName). Open lockd to claim your XP!")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(COMPLETE_NOTIFICATION_ID, notif)
    }

    private fun formatRemaining(seconds: Int): String {
        val s = seconds.coerceAtLeast(0)
        val m = s / 60
        val sec = s % 60
        return "%02d:%02d".format(m, sec)
    }

    private fun buildGuardNotification(snap: PersistedTimerSnapshot?): Notification {
        val mode = BlockConfigStore.getActiveMode(this)
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val nowEpoch = System.currentTimeMillis()
        val title: String
        val body: String
        if (snap != null && snap.running) {
            if (snap.timerKind == TimerKind.STOPWATCH) {
                val elapsedSec = ((nowEpoch - snap.startEpochMs) / 1000L).toInt().coerceAtLeast(snap.elapsedStopwatchSeconds)
                title = "Stopwatch · ${formatRemaining(elapsedSec)} (${snap.subject})"
                body = "${snap.mode.displayName} Mode active · XP unlocks after 5m"
            } else {
                val remSec = ((snap.targetEndEpochMs - nowEpoch + 999L) / 1000L).toInt().coerceAtLeast(0)
                val phase = if (snap.isBreakPhase) "Break" else snap.subject
                title = "${snap.timerKind.label} · ${formatRemaining(remSec)} left ($phase)"
                body = "Complete the full timer to earn your XP · Guard active"
            }
        } else {
            title = "lockd Guard Active"
            body = when (mode.name) {
                "STRICT" -> "Strict · Selected apps, Shorts & 18+ blocked"
                "MODERATE" -> "Moderate · Max 30m/day distractions"
                else -> "Flexible · Shorts & 18+ guard active"
            }
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(pi)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        private const val TAG = "AppBlockerService"
        private const val CHANNEL_ID = "lockin_guard_channel"
        private const val ALERT_CHANNEL_ID = "lockin_alert_channel"
        private const val NOTIFICATION_ID = 4001
        private const val COMPLETE_NOTIFICATION_ID = 4002
        private const val POLL_INTERVAL_MS = 1_200L
        private const val IDLE_POLL_INTERVAL_MS = 4_000L
        private const val BLOCK_COOLDOWN_MS = 2_000L

        fun start(context: Context) {
            val snap = BlockConfigStore.loadTimerSnapshot(context)
            if (!BlockConfigStore.isProtectionEnabled(context) && snap?.running != true) return
            val intent = Intent(context.applicationContext, AppBlockerService::class.java)
            runCatching {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            }.onFailure { err ->
                Log.w(TAG, "Failed to start foreground service: ${err.message}")
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context.applicationContext, AppBlockerService::class.java)
            runCatching { context.applicationContext.stopService(intent) }
        }

        fun scheduleRestart(context: Context, delayMs: Long) {
            val appCtx = context.applicationContext
            val alarm = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val restartIntent = Intent(appCtx, BlockerRestartReceiver::class.java).apply {
                action = BlockerRestartReceiver.ACTION_RESTART_BLOCKER
            }
            val pendingIntent = PendingIntent.getBroadcast(
                appCtx,
                9011,
                restartIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val triggerAt = SystemClock.elapsedRealtime() + delayMs
            runCatching {
                alarm.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pendingIntent)
            }
        }
    }
}
