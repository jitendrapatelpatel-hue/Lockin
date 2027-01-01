package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.blocking.BlockConfigStore

class LockInWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, buildViews(context))
        }
    }

    companion object {
        fun updateAllWidgets(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val comp = ComponentName(context, LockInWidgetProvider::class.java)
            val ids = mgr.getAppWidgetIds(comp)
            if (ids.isNotEmpty()) {
                for (id in ids) {
                    mgr.updateAppWidget(id, buildViews(context))
                }
            }
        }

        private fun buildViews(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_lockin)
            val streak = BlockConfigStore.getWidgetStreak(context)
            val mode = BlockConfigStore.getActiveMode(context)
            val guardOn = BlockConfigStore.isProtectionEnabled(context)
            val snap = BlockConfigStore.loadTimerSnapshot(context)

            views.setTextViewText(R.id.widget_streak, "$streak day streak")
            val status = when {
                snap?.running == true -> "Studying: ${snap.subject} · ${mode.displayName}"
                guardOn -> "${mode.displayName} Mode · Guard ON"
                else -> "${mode.displayName} Mode · Guard Paused"
            }
            views.setTextViewText(R.id.widget_status, status)

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pi = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, pi)
            return views
        }
    }
}
