package com.example.blocking

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

class LockInDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) = Unit
    override fun onDisabled(context: Context, intent: Intent) = Unit
}
