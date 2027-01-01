package com.example.blocking

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import com.example.data.AppBlockRule
import com.example.data.FocusMode
import com.example.data.LockInCatalog
import com.example.data.TimerKind
import com.example.data.UsageStatsHelper
import org.json.JSONArray
import org.json.JSONObject

data class LocalBlockRule(
    val packageName: String,
    val appName: String,
    val category: String,
    val dailyLimitMinutes: Int,
    val enabled: Boolean,
    val blockInStrict: Boolean,
    val blockInModerate: Boolean,
    val blockInFlexible: Boolean,
) {
    fun effectiveCategory(): String =
        if (packageName == "com.google.android.youtube" || appName.equals("YouTube", ignoreCase = true)) {
            "Social"
        } else {
            category
        }

    fun isSocialOrGame(): Boolean {
        val cat = effectiveCategory()
        return cat.equals("Social", ignoreCase = true) || cat.equals("Gaming", ignoreCase = true)
    }

    fun isYouTube(): Boolean =
        packageName == "com.google.android.youtube" || appName.equals("YouTube", ignoreCase = true)

    fun effectiveDailyCapFor(mode: FocusMode): Int {
        if (!enabled) return dailyLimitMinutes
        return when (mode) {
            FocusMode.STRICT -> 0
            FocusMode.MODERATE -> minOf(dailyLimitMinutes, 30)
            FocusMode.FLEXIBLE -> 1440
        }
    }
}

data class BlockDecision(
    val blocked: Boolean,
    val packageName: String = "",
    val appName: String = "",
    val modeName: String = FocusMode.STRICT.displayName,
    val reason: String = "",
    val usedMinutes: Int = 0,
    val capMinutes: Int = 0,
    val sessionActive: Boolean = false,
)

data class PersistedTimerSnapshot(
    val running: Boolean = false,
    val paused: Boolean = false,
    val timerKind: TimerKind = TimerKind.COUNTDOWN,
    val plannedMinutes: Int = 50,
    val subject: String = "Deep Study",
    val mode: FocusMode = FocusMode.STRICT,
    val targetEndEpochMs: Long = 0L,
    val startEpochMs: Long = 0L,
    val remainingSeconds: Int = 50 * 60,
    val elapsedStopwatchSeconds: Int = 0,
    val roundsTarget: Int = 1,
    val currentRound: Int = 1,
    val breakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val isBreakPhase: Boolean = false,
    val pendingCompletion: Boolean = false,
    val pendingCompletedMinutes: Int = 0,
    val pendingSubject: String = "Deep Study",
    val pendingMode: FocusMode = FocusMode.STRICT,
    val sessionToken: String = "",
)

object BlockConfigStore {
    private const val PREFS_NAME = "lockin_blocker_prefs"
    private const val KEY_PROTECTION_ENABLED = "protection_enabled"
    private const val KEY_AUTO_BLOCK_SOCIAL_GAMES = "auto_block_social_games"
    private const val KEY_BLOCK_REELS_SHORTS = "block_reels_shorts"
    private const val KEY_BLOCK_SOCIAL_NOTIFICATIONS = "block_social_notifications"
    private const val KEY_YOUTUBE_STUDY_MODE = "youtube_study_mode"
    private const val KEY_BROWSER_STUDY_MODE = "browser_study_mode"
    private const val KEY_WEBSITE_BLOCKER = "website_blocker"
    private const val KEY_GOOGLE_SAFE_SEARCH = "google_safe_search_enabled"
    private const val KEY_SPLIT_SCREEN_BLOCK = "split_screen_block"
    private const val KEY_STUDY_CHANNELS = "study_channels_json"
    private const val KEY_STUDY_CHANNEL_ENTRIES = "study_channel_entries_json"
    private const val KEY_ALLOWED_DOMAINS = "allowed_domains_json"
    private const val KEY_BLOCKED_DOMAINS = "blocked_domains_json"
    private const val KEY_ACTIVE_MODE = "active_mode"
    private const val KEY_SESSION_ACTIVE = "session_active"
    private const val KEY_SESSION_END_EPOCH = "session_end_epoch"
    private const val KEY_RULES_JSON = "rules_json"
    private const val KEY_TIMER_JSON = "timer_snapshot_json"
    private const val KEY_WIDGET_STREAK = "widget_streak_days"
    private const val KEY_THEME_PRESET = "theme_preset"
    private const val KEY_NAME_CONFIRMED_PREFIX = "display_name_confirmed_"

    val YOUTUBE_PACKAGE = "com.google.android.youtube"
    val INSTAGRAM_PACKAGE = "com.instagram.android"
    val SNAPCHAT_PACKAGE = "com.snapchat.android"
    val FACEBOOK_PACKAGE = "com.facebook.katana"

    val BROWSER_PACKAGES = setOf(
        "com.android.chrome",
        "org.mozilla.firefox",
        "com.microsoft.emmx",
        "com.brave.browser",
        "com.sec.android.app.sbrowser",
        "com.opera.browser",
    )

    private val ALWAYS_ALLOWED_PACKAGES = setOf(
        "com.android.systemui",
        "com.android.settings",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.phone",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.incallui",
        "com.android.emergency",
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // --- Toggles ---

    fun isProtectionEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PROTECTION_ENABLED, true)

    fun setProtectionEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_PROTECTION_ENABLED, enabled).apply()
    }

    // Default OFF: user chooses which apps/games to block from their phone's app list
    fun isAutoBlockSocialGames(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_BLOCK_SOCIAL_GAMES, false)

    fun setAutoBlockSocialGames(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_BLOCK_SOCIAL_GAMES, enabled).apply()
    }

    fun isBlockReelsShortsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BLOCK_REELS_SHORTS, true)

    fun setBlockReelsShortsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BLOCK_REELS_SHORTS, enabled).apply()
    }

    fun isBlockSocialNotificationsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BLOCK_SOCIAL_NOTIFICATIONS, false)

    fun setBlockSocialNotificationsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BLOCK_SOCIAL_NOTIFICATIONS, enabled).apply()
    }

    fun isYouTubeStudyModeEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_YOUTUBE_STUDY_MODE, true)

    fun setYouTubeStudyModeEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_YOUTUBE_STUDY_MODE, enabled).apply()
    }

    // Always allow normal websites; only 18+ adult content is blocked
    fun isBrowserStudyModeEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BROWSER_STUDY_MODE, false)

    fun setBrowserStudyModeEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BROWSER_STUDY_MODE, enabled).apply()
    }

    fun isWebsiteBlockerEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_WEBSITE_BLOCKER, true)

    fun setWebsiteBlockerEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_WEBSITE_BLOCKER, enabled).apply()
    }

    fun isGoogleSafeSearchEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_GOOGLE_SAFE_SEARCH, true)

    fun setGoogleSafeSearchEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_GOOGLE_SAFE_SEARCH, enabled).apply()
    }

    fun isSplitScreenBlockEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SPLIT_SCREEN_BLOCK, true)

    fun setSplitScreenBlockEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SPLIT_SCREEN_BLOCK, enabled).apply()
    }

    // --- Theme ---

    fun getThemePresetName(context: Context): String =
        prefs(context).getString(KEY_THEME_PRESET, "OBSIDIAN") ?: "OBSIDIAN"

    fun setThemePresetName(context: Context, name: String) {
        prefs(context).edit().putString(KEY_THEME_PRESET, name).apply()
    }

    // --- Post-Sign-In Display Name Confirmation ---

    fun hasConfirmedDisplayName(context: Context, uid: String): Boolean =
        uid.isNotBlank() && prefs(context).getBoolean("$KEY_NAME_CONFIRMED_PREFIX$uid", false)

    fun setDisplayNameConfirmed(context: Context, uid: String, confirmed: Boolean = true) {
        if (uid.isBlank()) return
        prefs(context).edit().putBoolean("$KEY_NAME_CONFIRMED_PREFIX$uid", confirmed).apply()
    }

    // --- Widget Metadata ---

    fun saveWidgetStreak(context: Context, streakDays: Long) {
        prefs(context).edit().putLong(KEY_WIDGET_STREAK, streakDays).apply()
    }

    fun getWidgetStreak(context: Context): Long =
        prefs(context).getLong(KEY_WIDGET_STREAK, 0L)

    // --- String Lists (YouTube Study Channels, Allowed/Blocked Domains) ---

    private fun readStringList(context: Context, key: String, defaults: List<String>): List<String> {
        val raw = prefs(context).getString(key, null) ?: return defaults
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotEmpty()) add(v)
                }
            }.ifEmpty { defaults }
        }.getOrDefault(defaults)
    }

    private fun writeStringList(context: Context, key: String, list: List<String>) {
        val arr = JSONArray()
        list.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.forEach { arr.put(it) }
        prefs(context).edit().putString(key, arr.toString()).apply()
    }

    fun getStudyChannels(context: Context): List<String> =
        readStringList(context, KEY_STUDY_CHANNELS, LockInCatalog.defaultStudyChannels)

    fun saveStudyChannels(context: Context, channels: List<String>) =
        writeStringList(context, KEY_STUDY_CHANNELS, channels)

    fun getStudyChannelEntries(context: Context): List<StudyChannelEntry> {
        val raw = prefs(context).getString(KEY_STUDY_CHANNEL_ENTRIES, null)
        val stored = if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val name = o.optString("displayName").trim()
                        if (name.isEmpty()) continue
                        val url = o.optString("sourceUrl", "")
                        val aliasArr = o.optJSONArray("aliases")
                        val aliases = buildList {
                            if (aliasArr != null) {
                                for (j in 0 until aliasArr.length()) {
                                    val a = aliasArr.optString(j).trim()
                                    if (a.isNotEmpty()) add(a)
                                }
                            }
                        }
                        add(StudyChannelEntry(name, url, aliases))
                    }
                }
            }.getOrDefault(emptyList())
        }
        val namesFromPlain = getStudyChannels(context)
        val merged = LinkedHashMap<String, StudyChannelEntry>()
        for (entry in stored) {
            merged[entry.displayName.lowercase()] = entry
        }
        for (name in namesFromPlain) {
            val key = name.lowercase()
            if (key !in merged) {
                merged[key] = StudyChannelEntry(
                    displayName = name,
                    aliases = YouTubeChannelResolver.extractSlugOrHandle(name) + name,
                )
            }
        }
        return merged.values.toList()
    }

    fun addStudyChannelEntry(context: Context, entry: StudyChannelEntry): List<String> {
        val existingEntries = getStudyChannelEntries(context)
            .filterNot { it.displayName.equals(entry.displayName, ignoreCase = true) }
        val updatedEntries = listOf(entry) + existingEntries
        val arr = JSONArray()
        updatedEntries.forEach { e ->
            val o = JSONObject().apply {
                put("displayName", e.displayName)
                put("sourceUrl", e.sourceUrl)
                val al = JSONArray()
                e.aliases.forEach { al.put(it) }
                put("aliases", al)
            }
            arr.put(o)
        }
        val plainNames = updatedEntries.map { it.displayName }.distinctBy { it.lowercase() }
        val plainArr = JSONArray().apply { plainNames.forEach { put(it) } }
        prefs(context).edit()
            .putString(KEY_STUDY_CHANNEL_ENTRIES, arr.toString())
            .putString(KEY_STUDY_CHANNELS, plainArr.toString())
            // Automatically ensure YouTube Study Mode is ON so newly added links work immediately
            .putBoolean(KEY_YOUTUBE_STUDY_MODE, true)
            .apply()
        return plainNames
    }

    fun removeStudyChannel(context: Context, displayName: String): List<String> {
        val updatedEntries = getStudyChannelEntries(context)
            .filterNot { it.displayName.equals(displayName, ignoreCase = true) }
        val arr = JSONArray()
        updatedEntries.forEach { e ->
            val o = JSONObject().apply {
                put("displayName", e.displayName)
                put("sourceUrl", e.sourceUrl)
                val al = JSONArray()
                e.aliases.forEach { al.put(it) }
                put("aliases", al)
            }
            arr.put(o)
        }
        val plainNames = updatedEntries.map { it.displayName }
        val plainArr = JSONArray().apply { plainNames.forEach { put(it) } }
        prefs(context).edit()
            .putString(KEY_STUDY_CHANNEL_ENTRIES, arr.toString())
            .putString(KEY_STUDY_CHANNELS, plainArr.toString())
            .apply()
        return plainNames
    }

    /**
     * Checks visible YouTube metadata text against all saved study channel display names,
     * @handles, URL slugs, and stripped alphanumeric equivalents.
     */
    fun matchesAllowedYouTubeChannel(context: Context, visibleText: String): Boolean {
        val lower = visibleText.lowercase()
        val alnum = lower.replace(Regex("[^a-z0-9]"), "")
        if (alnum.length < 3) return false
        val entries = getStudyChannelEntries(context)
        for (entry in entries) {
            for (key in entry.matchKeys()) {
                if (key.length >= 3 && (lower.contains(key) || alnum.contains(key))) {
                    return true
                }
            }
        }
        return false
    }

    fun getAllowedStudyDomains(context: Context): List<String> =
        readStringList(context, KEY_ALLOWED_DOMAINS, LockInCatalog.defaultAllowedStudyDomains)

    fun saveAllowedStudyDomains(context: Context, domains: List<String>) =
        writeStringList(context, KEY_ALLOWED_DOMAINS, domains)

    fun getBlockedWebDomains(context: Context): List<String> =
        readStringList(context, KEY_BLOCKED_DOMAINS, LockInCatalog.defaultBlockedWebDomains)

    fun saveBlockedWebDomains(context: Context, domains: List<String>) =
        writeStringList(context, KEY_BLOCKED_DOMAINS, domains)

    // --- Active Mode & Rules ---

    fun getActiveMode(context: Context): FocusMode =
        FocusMode.fromRaw(prefs(context).getString(KEY_ACTIVE_MODE, FocusMode.STRICT.name))

    fun isSessionActive(context: Context): Boolean {
        val sp = prefs(context)
        if (!sp.getBoolean(KEY_SESSION_ACTIVE, false)) return false
        val endMs = sp.getLong(KEY_SESSION_END_EPOCH, 0L)
        if (endMs > 0L && System.currentTimeMillis() > endMs) {
            sp.edit().putBoolean(KEY_SESSION_ACTIVE, false).apply()
            return false
        }
        return true
    }

    fun syncState(
        context: Context,
        rules: List<AppBlockRule>,
        mode: FocusMode,
        sessionActive: Boolean,
        sessionRemainingSeconds: Int,
    ) {
        val arr = JSONArray()
        for (rule in rules) {
            val obj = JSONObject().apply {
                put("packageName", rule.packageName)
                put("appName", rule.appName)
                put("category", rule.effectiveCategory())
                put("dailyLimitMinutes", rule.dailyLimitMinutes.toInt().coerceIn(0, 1440))
                put("enabled", rule.enabled)
                put("blockInStrict", rule.blockInStrict)
                put("blockInModerate", rule.blockInModerate)
                put("blockInFlexible", rule.blockInFlexible)
            }
            arr.put(obj)
        }
        val endEpoch = if (sessionActive && sessionRemainingSeconds > 0) {
            System.currentTimeMillis() + sessionRemainingSeconds * 1000L
        } else {
            0L
        }
        prefs(context).edit()
            .putString(KEY_ACTIVE_MODE, mode.name)
            .putBoolean(KEY_SESSION_ACTIVE, sessionActive)
            .putLong(KEY_SESSION_END_EPOCH, endEpoch)
            .putString(KEY_RULES_JSON, arr.toString())
            .apply()
    }

    fun getLocalRules(context: Context): List<LocalBlockRule> {
        val raw = prefs(context).getString(KEY_RULES_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        LocalBlockRule(
                            packageName = obj.getString("packageName"),
                            appName = obj.optString("appName", obj.getString("packageName")),
                            category = obj.optString("category", "Other"),
                            dailyLimitMinutes = obj.optInt("dailyLimitMinutes", 30),
                            enabled = obj.optBoolean("enabled", true),
                            blockInStrict = obj.optBoolean("blockInStrict", true),
                            blockInModerate = obj.optBoolean("blockInModerate", true),
                            blockInFlexible = obj.optBoolean("blockInFlexible", false),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    // --- Background Persistent Timer Snapshot ---

    fun saveTimerSnapshot(context: Context, snap: PersistedTimerSnapshot) {
        val obj = JSONObject().apply {
            put("running", snap.running)
            put("paused", snap.paused)
            put("timerKind", snap.timerKind.name)
            put("plannedMinutes", snap.plannedMinutes)
            put("subject", snap.subject)
            put("mode", snap.mode.name)
            put("targetEndEpochMs", snap.targetEndEpochMs)
            put("startEpochMs", snap.startEpochMs)
            put("remainingSeconds", snap.remainingSeconds)
            put("elapsedStopwatchSeconds", snap.elapsedStopwatchSeconds)
            put("roundsTarget", snap.roundsTarget)
            put("currentRound", snap.currentRound)
            put("breakMinutes", snap.breakMinutes)
            put("longBreakMinutes", snap.longBreakMinutes)
            put("isBreakPhase", snap.isBreakPhase)
            put("pendingCompletion", snap.pendingCompletion)
            put("pendingCompletedMinutes", snap.pendingCompletedMinutes)
            put("pendingSubject", snap.pendingSubject)
            put("pendingMode", snap.pendingMode.name)
            put("sessionToken", snap.sessionToken)
        }
        prefs(context).edit()
            .putString(KEY_TIMER_JSON, obj.toString())
            .putBoolean(KEY_SESSION_ACTIVE, (snap.running || snap.paused) && !snap.isBreakPhase)
            .putLong(KEY_SESSION_END_EPOCH, snap.targetEndEpochMs)
            .putString(KEY_ACTIVE_MODE, snap.mode.name)
            .apply()
    }

    fun loadTimerSnapshot(context: Context): PersistedTimerSnapshot? {
        val raw = prefs(context).getString(KEY_TIMER_JSON, null) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            PersistedTimerSnapshot(
                running = o.optBoolean("running", false),
                paused = o.optBoolean("paused", false),
                timerKind = TimerKind.entries.firstOrNull { it.name == o.optString("timerKind") } ?: TimerKind.COUNTDOWN,
                plannedMinutes = o.optInt("plannedMinutes", 50),
                subject = o.optString("subject", "Deep Study"),
                mode = FocusMode.fromRaw(o.optString("mode")),
                targetEndEpochMs = o.optLong("targetEndEpochMs", 0L),
                startEpochMs = o.optLong("startEpochMs", 0L),
                remainingSeconds = o.optInt("remainingSeconds", 50 * 60),
                elapsedStopwatchSeconds = o.optInt("elapsedStopwatchSeconds", 0),
                roundsTarget = o.optInt("roundsTarget", 1),
                currentRound = o.optInt("currentRound", 1),
                breakMinutes = o.optInt("breakMinutes", 5),
                longBreakMinutes = o.optInt("longBreakMinutes", 15),
                isBreakPhase = o.optBoolean("isBreakPhase", false),
                pendingCompletion = o.optBoolean("pendingCompletion", false),
                pendingCompletedMinutes = o.optInt("pendingCompletedMinutes", 0),
                pendingSubject = o.optString("pendingSubject", "Deep Study"),
                pendingMode = FocusMode.fromRaw(o.optString("pendingMode")),
                sessionToken = o.optString("sessionToken", ""),
            )
        }.getOrNull()
    }

    fun clearPendingTimerCompletion(context: Context) {
        val existing = loadTimerSnapshot(context) ?: return
        saveTimerSnapshot(context, existing.copy(pendingCompletion = false, pendingCompletedMinutes = 0))
    }

    fun clearTimerSnapshot(context: Context) {
        prefs(context).edit()
            .remove(KEY_TIMER_JSON)
            .putBoolean(KEY_SESSION_ACTIVE, false)
            .putLong(KEY_SESSION_END_EPOCH, 0L)
            .apply()
    }

    // --- Evaluation Logic (No pre-blocked apps; user selects apps via phone app picker) ---

    private fun getHomeLauncherPackages(context: Context): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val pm = context.packageManager
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return resolved.mapNotNull { it.activityInfo?.packageName }.toSet()
    }

    fun evaluateBlock(context: Context, packageName: String): BlockDecision {
        if (packageName.isBlank()) return BlockDecision(false)
        if (!isProtectionEnabled(context)) return BlockDecision(false)
        if (packageName == context.packageName) return BlockDecision(false)
        if (packageName in ALWAYS_ALLOWED_PACKAGES) return BlockDecision(false)
        if (packageName in getHomeLauncherPackages(context)) return BlockDecision(false)

        // Never auto-block preloaded apps/games; only block apps explicitly selected by the user.
        val userRules = getLocalRules(context)
        val rule = userRules.firstOrNull { it.packageName == packageName }
            ?: return BlockDecision(false)

        if (!rule.enabled) return BlockDecision(false)

        // Never block YouTube app itself — YouTube Shorts are blocked separately in AccessibilityService
        if (rule.isYouTube()) return BlockDecision(false)

        val mode = getActiveMode(context)
        val sessionActive = isSessionActive(context)

        return when (mode) {
            FocusMode.STRICT -> {
                if (rule.isSocialOrGame() || rule.blockInStrict) {
                    BlockDecision(
                        blocked = true,
                        packageName = packageName,
                        appName = rule.appName,
                        modeName = mode.displayName,
                        reason = "Strict Mode blocked ${rule.appName} based on your selected block list.",
                        usedMinutes = 0,
                        capMinutes = 0,
                        sessionActive = sessionActive,
                    )
                } else {
                    BlockDecision(false)
                }
            }

            FocusMode.MODERATE -> {
                // Mode 2: 30 min/day distraction limit
                val cap = rule.effectiveDailyCapFor(FocusMode.MODERATE)
                val used = UsageStatsHelper.queryTodayUsageMinutes(context, listOf(packageName))[packageName] ?: 0
                when {
                    sessionActive && rule.blockInModerate -> BlockDecision(
                        blocked = true,
                        packageName = packageName,
                        appName = rule.appName,
                        modeName = mode.displayName,
                        reason = "Blocked during your active Moderate focus session (30m/day limit).",
                        usedMinutes = used,
                        capMinutes = cap,
                        sessionActive = true,
                    )
                    used >= cap -> BlockDecision(
                        blocked = true,
                        packageName = packageName,
                        appName = rule.appName,
                        modeName = mode.displayName,
                        reason = "Moderate daily limit reached (${used}m / ${cap}m allowed).",
                        usedMinutes = used,
                        capMinutes = cap,
                        sessionActive = sessionActive,
                    )
                    else -> BlockDecision(false)
                }
            }

            FocusMode.FLEXIBLE -> {
                // Mode 3: No limit!
                BlockDecision(false)
            }
        }
    }

    fun evaluateWebsite(context: Context, rawUrl: String): BlockDecision {
        if (!isProtectionEnabled(context)) return BlockDecision(false)
        if (!isWebsiteBlockerEnabled(context)) return BlockDecision(false)

        val trimmed = rawUrl.trim().lowercase()
        val normalized = trimmed.removePrefix("https://").removePrefix("http://").removePrefix("www.")
        val host = normalized.substringBefore('/').substringBefore('?').substringBefore(':')
        if (host.isBlank() || !host.contains('.')) return BlockDecision(false)

        // Never block normal websites or browsers — strictly block 18+ / adult content & unsafe searches
        val adultHit = AdultContentBlocker.matchAdultContent(
            rawUrl = trimmed,
            enforceSafeSearch = isGoogleSafeSearchEnabled(context),
        )
        if (adultHit != null) {
            return BlockDecision(
                blocked = true,
                packageName = host,
                appName = "18+ Website Blocked",
                modeName = getActiveMode(context).displayName,
                reason = "lockd blocked adult content ($adultHit). Normal websites stay open.",
                usedMinutes = 0,
                capMinutes = 0,
                sessionActive = isSessionActive(context),
            )
        }

        // Also honour any extra custom adult/distracting domains explicitly added by the user
        val customBlocked = getBlockedWebDomains(context)
        val matchedCustom = customBlocked.firstOrNull { d ->
            val clean = d.lowercase().removePrefix("www.")
            clean.isNotBlank() && (host == clean || host.endsWith(".$clean"))
        }
        if (matchedCustom != null) {
            return BlockDecision(
                blocked = true,
                packageName = host,
                appName = matchedCustom,
                modeName = getActiveMode(context).displayName,
                reason = "Blocked by your 18+ Website Blocker list.",
                usedMinutes = 0,
                capMinutes = 0,
                sessionActive = isSessionActive(context),
            )
        }

        return BlockDecision(false)
    }

    // --- System Permission Helpers ---

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        val expectedComponent = "${context.packageName}/${AppBlockerAccessibilityService::class.java.name}"
        val expectedShort = "${context.packageName}/.blocking.AppBlockerAccessibilityService"
        if (enabledServices.any {
                val id = it.id
                id.equals(expectedComponent, ignoreCase = true) ||
                    id.equals(expectedShort, ignoreCase = true) ||
                    (it.resolveInfo?.serviceInfo?.packageName == context.packageName &&
                        it.resolveInfo?.serviceInfo?.name == AppBlockerAccessibilityService::class.java.name)
            }
        ) {
            return true
        }
        val flat = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        return flat.split(':').any {
            it.equals(expectedComponent, ignoreCase = true) || it.equals(expectedShort, ignoreCase = true)
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun isDeviceAdminEnabled(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
        val comp = ComponentName(context, LockInDeviceAdminReceiver::class.java)
        return dpm.isAdminActive(comp)
    }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    fun isNotificationListenerEnabled(context: Context): Boolean {
        val flat = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners",
        ) ?: return false
        val expectedComponent = "${context.packageName}/${SocialNotificationListenerService::class.java.name}"
        val expectedShort = "${context.packageName}/.blocking.SocialNotificationListenerService"
        return flat.split(':').any {
            it.equals(expectedComponent, ignoreCase = true) ||
                it.equals(expectedShort, ignoreCase = true) ||
                it.startsWith("${context.packageName}/")
        }
    }

    fun openNotificationListenerSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openDeviceAdminActivation(context: Context) {
        val comp = ComponentName(context, LockInDeviceAdminReceiver::class.java)
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, comp)
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Prevents accidental uninstallation of lockd during strict study sessions. You can disable this anytime.",
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
