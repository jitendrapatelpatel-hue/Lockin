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
import com.example.data.UsageStatsHelper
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

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!BlockConfigStore.isProtectionEnabled(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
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

        startMonitoringLoop()
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // Re-schedule service start immediately when user swipes LockIn from Recents
        if (BlockConfigStore.isProtectionEnabled(this)) {
            scheduleRestart(this, delayMs = 1_500L)
        }
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        if (BlockConfigStore.isProtectionEnabled(this)) {
            scheduleRestart(this, delayMs = 2_000L)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startMonitoringLoop() {
        if (monitorJob?.isActive == true) return
        monitorJob = serviceScope.launch {
            while (isActive) {
                if (!BlockConfigStore.isProtectionEnabled(this@AppBlockerService)) {
                    stopSelf()
                    break
                }
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                val screenOn = pm?.isInteractive ?: true
                if (screenOn && UsageStatsHelper.hasUsageStatsPermission(this@AppBlockerService)) {
                    val fgPkg = UsageStatsHelper.queryCurrentForegroundPackage(this@AppBlockerService)
                    if (!fgPkg.isNullOrBlank() && fgPkg != packageName) {
                        val decision = BlockConfigStore.evaluateBlock(this@AppBlockerService, fgPkg)
                        if (decision.blocked) {
                            val now = SystemClock.elapsedRealtime()
                            if (fgPkg != lastBlockedPkg || now - lastBlockedAtMs >= BLOCK_COOLDOWN_MS) {
                                lastBlockedPkg = fgPkg
                                lastBlockedAtMs = now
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

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "LockIn Always-On Guard",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Keeps social media and game blocking active in the background."
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val mode = BlockConfigStore.getActiveMode(this)
        val sessionActive = BlockConfigStore.isSessionActive(this)
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val statusText = when {
            mode.name == "STRICT" -> "Strict Mode · Social & Games blocked (0m)"
            sessionActive -> "${mode.displayName} session active · Blocking distractions"
            else -> "${mode.displayName} Mode · Max ${mode.maxDistractionMinutes}m/day"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("LockIn Guard Active")
            .setContentText(statusText)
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
        private const val NOTIFICATION_ID = 4001
        private const val POLL_INTERVAL_MS = 1_200L
        private const val IDLE_POLL_INTERVAL_MS = 4_000L
        private const val BLOCK_COOLDOWN_MS = 2_000L

        fun start(context: Context) {
            if (!BlockConfigStore.isProtectionEnabled(context)) return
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
