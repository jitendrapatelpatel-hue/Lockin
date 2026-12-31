package com.example.blocking

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent

class AppBlockerAccessibilityService : AccessibilityService() {

    private var lastBlockedPkg: String = ""
    private var lastBlockedAtMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (BlockConfigStore.isProtectionEnabled(this)) {
            AppBlockerService.start(this)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return

        val decision = BlockConfigStore.evaluateBlock(this, pkg)
        if (!decision.blocked) return

        val now = SystemClock.elapsedRealtime()
        if (pkg == lastBlockedPkg && now - lastBlockedAtMs < BLOCK_COOLDOWN_MS) return
        lastBlockedPkg = pkg
        lastBlockedAtMs = now

        // Bounce user out immediately and show the LockIn shield screen
        performGlobalAction(GLOBAL_ACTION_HOME)

        val shieldIntent = Intent(this, BlockedOverlayActivity::class.java).apply {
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
        runCatching { startActivity(shieldIntent) }
    }

    override fun onInterrupt() = Unit

    companion object {
        private const val BLOCK_COOLDOWN_MS = 1_500L
    }
}
