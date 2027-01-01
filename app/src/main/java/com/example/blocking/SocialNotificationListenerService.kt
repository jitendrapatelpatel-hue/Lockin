package com.example.blocking

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Cancels distracting notifications from social media apps and any user-blocked apps
 * when the "Block Social Media Notifications" toggle is enabled.
 */
class SocialNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        // Master switch or notification blocker switch off -> allow all notifications
        if (!BlockConfigStore.isProtectionEnabled(this)) return
        if (!BlockConfigStore.isBlockSocialNotificationsEnabled(this)) return

        // Never cancel ongoing calls, alarms, or critical system notifications
        if (sbn.isOngoing) return

        val isKnownSocial = pkg in SOCIAL_NOTIFICATION_PACKAGES
        val isUserBlockedApp = BlockConfigStore.getLocalRules(this)
            .any { it.enabled && it.packageName == pkg }

        if (isKnownSocial || isUserBlockedApp) {
            runCatching { cancelNotification(sbn.key) }
        }
    }

    companion object {
        val SOCIAL_NOTIFICATION_PACKAGES: Set<String> = setOf(
            "com.instagram.android",
            "com.instagram.lite",
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.twitter.android",
            "com.reddit.frontpage",
            "com.snapchat.android",
            "com.facebook.katana",
            "com.facebook.lite",
            "com.facebook.orca",
            "com.discord",
            "com.whatsapp",
            "com.whatsapp.w4b",
            "org.telegram.messenger",
            "com.pinterest",
            "com.tumblr",
            "com.linkedin.android",
            "tv.twitch.android.app",
            "com.threads.android",
            "com.instagram.barcelona",
            "com.sharechat.android",
            "in.mohalla.sharechat",
            "com.eterno.shortvideos",
            "com.josh.app",
            "com.mx.takatak",
        )
    }
}
