package com.example.blocking

import android.accessibilityservice.AccessibilityServiceInfo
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

    fun effectiveDailyCapFor(mode: FocusMode): Int {
        if (!enabled) return dailyLimitMinutes
        return minOf(dailyLimitMinutes, mode.maxDistractionMinutes)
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

object BlockConfigStore {
    private const val PREFS_NAME = "lockin_blocker_prefs"
    private const val KEY_PROTECTION_ENABLED = "protection_enabled"
    private const val KEY_AUTO_BLOCK_SOCIAL_GAMES = "auto_block_social_games"
    private const val KEY_ACTIVE_MODE = "active_mode"
    private const val KEY_SESSION_ACTIVE = "session_active"
    private const val KEY_SESSION_END_EPOCH = "session_end_epoch"
    private const val KEY_RULES_JSON = "rules_json"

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

    fun isProtectionEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PROTECTION_ENABLED, true)

    fun setProtectionEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_PROTECTION_ENABLED, enabled).apply()
    }

    fun isAutoBlockSocialGames(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_BLOCK_SOCIAL_GAMES, true)

    fun setAutoBlockSocialGames(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_BLOCK_SOCIAL_GAMES, enabled).apply()
    }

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

    fun getSessionEndEpochMs(context: Context): Long =
        prefs(context).getLong(KEY_SESSION_END_EPOCH, 0L)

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
                            dailyLimitMinutes = obj.optInt("dailyLimitMinutes", 15),
                            enabled = obj.optBoolean("enabled", true),
                            blockInStrict = obj.optBoolean("blockInStrict", true),
                            blockInModerate = obj.optBoolean("blockInModerate", true),
                            blockInFlexible = obj.optBoolean("blockInFlexible", true),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun defaultSocialAndGameRules(): List<LocalBlockRule> =
        LockInCatalog.distractingApps
            .filter { it.category == "Social" || it.category == "Gaming" }
            .map {
                LocalBlockRule(
                    packageName = it.packageName,
                    appName = it.appName,
                    category = it.category,
                    dailyLimitMinutes = it.defaultLimitMinutes,
                    enabled = true,
                    blockInStrict = true,
                    blockInModerate = true,
                    blockInFlexible = true,
                )
            }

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

        val userRules = getLocalRules(context)
        val ruleByPackage = userRules.associateBy { it.packageName }

        // User-defined rule takes priority; if none and auto-block Social & Games is ON, enforce built-in Social & Games list
        val rule = ruleByPackage[packageName]
            ?: if (isAutoBlockSocialGames(context)) {
                defaultSocialAndGameRules().firstOrNull { it.packageName == packageName }
            } else {
                null
            }
            ?: return BlockDecision(false)

        if (!rule.enabled) return BlockDecision(false)

        val mode = getActiveMode(context)
        val sessionActive = isSessionActive(context)

        // Check mode-specific enforcement rules
        return when (mode) {
            FocusMode.STRICT -> {
                if (rule.isSocialOrGame() || rule.blockInStrict) {
                    val reason = if (rule.isSocialOrGame()) {
                        "Strict Mode blocks all Social Media & Games (0m allowed)."
                    } else {
                        "Strict Mode block is active for ${rule.appName}."
                    }
                    BlockDecision(
                        blocked = true,
                        packageName = packageName,
                        appName = rule.appName,
                        modeName = mode.displayName,
                        reason = reason,
                        usedMinutes = 0,
                        capMinutes = 0,
                        sessionActive = sessionActive,
                    )
                } else {
                    BlockDecision(false)
                }
            }

            FocusMode.MODERATE -> {
                val cap = rule.effectiveDailyCapFor(FocusMode.MODERATE)
                val used = UsageStatsHelper.queryTodayUsageMinutes(context, listOf(packageName))[packageName] ?: 0
                when {
                    sessionActive && rule.blockInModerate -> BlockDecision(
                        blocked = true,
                        packageName = packageName,
                        appName = rule.appName,
                        modeName = mode.displayName,
                        reason = "Blocked during your active Moderate focus session (daily cap: ${cap}m).",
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
                val cap = rule.effectiveDailyCapFor(FocusMode.FLEXIBLE)
                val used = UsageStatsHelper.queryTodayUsageMinutes(context, listOf(packageName))[packageName] ?: 0
                if (used >= cap) {
                    BlockDecision(
                        blocked = true,
                        packageName = packageName,
                        appName = rule.appName,
                        modeName = mode.displayName,
                        reason = "Flexible daily limit reached (${used}m / ${cap}m allowed).",
                        usedMinutes = used,
                        capMinutes = cap,
                        sessionActive = sessionActive,
                    )
                } else {
                    BlockDecision(false)
                }
            }
        }
    }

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
}
