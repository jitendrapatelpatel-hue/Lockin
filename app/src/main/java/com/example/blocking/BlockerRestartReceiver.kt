package com.example.blocking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BlockerRestartReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == ACTION_RESTART_BLOCKER
        ) {
            if (BlockConfigStore.isProtectionEnabled(context)) {
                AppBlockerService.start(context)
            }
        }
    }

    companion object {
        const val ACTION_RESTART_BLOCKER = "com.example.ACTION_RESTART_BLOCKER"
    }
}
