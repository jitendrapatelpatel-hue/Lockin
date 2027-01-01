package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class FocusMode(
    val displayName: String,
    val shortDescription: String,
    val appLimitSummary: String,
    val maxDistractionMinutes: Int,
    val xpMultiplier: Float,
    val allowPause: Boolean,
    val emergencyPauseMinutes: Int,
) {
    STRICT(
        displayName = "Strict",
        shortDescription = "Your blocked apps · Shorts & 18+ only · 1.25x XP",
        appLimitSummary = "0m Selected · Shorts off",
        maxDistractionMinutes = 0,
        xpMultiplier = 1.25f,
        allowPause = false,
        emergencyPauseMinutes = 0,
    ),
    MODERATE(
        displayName = "Moderate",
        shortDescription = "Max 30m/day distractions · 5m break · 1.0x XP",
        appLimitSummary = "Max 30m / day",
        maxDistractionMinutes = 30,
        xpMultiplier = 1.0f,
        allowPause = true,
        emergencyPauseMinutes = 5,
    ),
    FLEXIBLE(
        displayName = "Flexible",
        shortDescription = "No daily limit · Mindful nudges · 0.85x XP",
        appLimitSummary = "No limit",
        maxDistractionMinutes = 1440,
        xpMultiplier = 0.85f,
        allowPause = true,
        emergencyPauseMinutes = 15,
    );

    val hasDailyLimit: Boolean get() = maxDistractionMinutes < 1440

    companion object {
        fun fromRaw(raw: String?): FocusMode =
            entries.firstOrNull { it.name == raw } ?: MODERATE
    }
}

enum class TimerKind(val label: String) {
    COUNTDOWN("Timer"),
    POMODORO("Pomodoro"),
    STOPWATCH("Stopwatch"),
}

enum class AmbientSound(val label: String, val subtitle: String) {
    OFF("Off", "Silence"),
    TIDE("Tide", "Rolling ocean surf & coastal swell"),
    BRAIN_FM("Brain.fm", "Beta-modulated deep focus waves"),
    FOCUS_AT_WILL("Focus@Will", "Rhythmic upbeat ambient synth pulse"),
    PORTAL("Portal", "Mountain stream & open sky wind"),
    MYNOISE("MyNoise", "Layered Tibetan drone & subtle air"),
    A_SOFT_MURMUR("A Soft Murmur", "Soft thunder, fireplace & night breeze"),
    LOFI_GIRL("Lofi Girl", "Warm Rhodes chords, rain & vinyl crackle"),
    CHILLHOP("Chillhop Music", "Mellow jazzy chords & soft boom-bap"),
}

enum class AppThemePreset(val label: String, val isDark: Boolean) {
    OBSIDIAN("Obsidian", true),
    MIDNIGHT("Midnight", true),
    FOREST("Forest", true),
    AMBER("Amber", true),
    LIGHT("Light Paper", false),
}

enum class LeaderboardSort(val label: String) {
    COMBINED("Focus + Streak"),
    TOTAL_TIME("Total Focus"),
    STREAK("Daily Streaks"),
    WEEKLY("This Week"),
}

enum class ChallengeTargetType(val label: String, val unit: String) {
    MINUTES("Focus Time", "min"),
    STREAK_DAYS("Streak", "days"),
    STRICT_SESSIONS("Strict Sessions", "sessions");

    companion object {
        fun fromRaw(raw: String?): ChallengeTargetType =
            entries.firstOrNull { it.name == raw } ?: MINUTES
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Scholar",
    val friendCode: String = "",
    val dailyGoalMinutes: Long = 120L,
    val preferredMode: String = FocusMode.STRICT.name,
    val currentStreakDays: Long = 0L,
    val longestStreakDays: Long = 0L,
    val lastStudyDate: String = "",
    val totalMinutes: Long = 0L,
    val weeklyMinutes: Long = 0L,
    val weeklySessions: Long = 0L,
    val strictSessions: Long = 0L,
    val xpPoints: Long = 0L,
    val currentWeekKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FocusSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subject: String = "Deep Study",
    val mode: String = FocusMode.STRICT.name,
    val plannedMinutes: Long = 50L,
    val actualMinutes: Long = 50L,
    val completed: Boolean = true,
    val dateKey: String = "",
    val weekKey: String = "",
    val xpEarned: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AppBlockRule(
    @DocumentId val id: String = "",
    val userId: String = "",
    val appName: String = "",
    val packageName: String = "",
    val category: String = "Social",
    val dailyLimitMinutes: Long = 30L,
    val enabled: Boolean = true,
    val blockInStrict: Boolean = true,
    val blockInModerate: Boolean = true,
    val blockInFlexible: Boolean = true,
    val usedTodayMinutes: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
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

    fun effectiveDailyCapFor(mode: FocusMode): Long {
        if (!enabled) return dailyLimitMinutes
        return when (mode) {
            FocusMode.STRICT -> 0L
            FocusMode.MODERATE -> minOf(dailyLimitMinutes, 30L)
            FocusMode.FLEXIBLE -> 1440L
        }
    }
}

@Keep
@IgnoreExtraProperties
data class FriendEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val friendUid: String = "",
    val friendName: String = "",
    val friendCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class LeaderboardEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Scholar",
    val friendCode: String = "",
    val preferredMode: String = FocusMode.STRICT.name,
    val currentStreakDays: Long = 0L,
    val longestStreakDays: Long = 0L,
    val totalMinutes: Long = 0L,
    val weeklyMinutes: Long = 0L,
    val weeklySessions: Long = 0L,
    val strictSessions: Long = 0L,
    val xpPoints: Long = 0L,
    val currentWeekKey: String = "",
    val visible: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class WeeklyChallenge(
    @DocumentId val id: String = "",
    val creatorId: String = "",
    val title: String = "",
    val description: String = "",
    val weekKey: String = "",
    val targetType: String = ChallengeTargetType.MINUTES.name,
    val targetValue: Long = 300L,
    val xpReward: Long = 250L,
    val participantCount: Long = 0L,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChallengeProgress(
    @DocumentId val id: String = "",
    val userId: String = "",
    val challengeId: String = "",
    val title: String = "",
    val weekKey: String = "",
    val targetType: String = ChallengeTargetType.MINUTES.name,
    val targetValue: Long = 300L,
    val currentValue: Long = 0L,
    val xpReward: Long = 250L,
    val completed: Boolean = false,
    @ServerTimestamp val joinedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChallengeMember(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Scholar",
    val challengeId: String = "",
    val currentValue: Long = 0L,
    val completed: Boolean = false,
    @ServerTimestamp val joinedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class PresetDistractingApp(
    val id: String,
    val appName: String,
    val packageName: String,
    val category: String,
    val defaultLimitMinutes: Int,
)

data class ChallengeTemplate(
    val id: String,
    val title: String,
    val description: String,
    val targetType: ChallengeTargetType,
    val targetValue: Int,
    val xpReward: Int,
)

object LockInCatalog {
    val subjects = listOf(
        "Deep Study",
        "Mathematics",
        "Computer Science",
        "Reading",
        "Writing",
        "Exam Prep",
        "Science",
        "Languages",
    )

    val categories = listOf("Social", "Video", "Entertainment", "Messaging", "Gaming", "Other")

    val timerPresetsMinutes = listOf(15, 25, 50, 90, 120)

    val defaultStudyChannels = listOf(
        "Khan Academy",
        "3Blue1Brown",
        "MIT OpenCourseWare",
        "freeCodeCamp",
        "CrashCourse",
        "Physics Wallah",
        "Organic Chemistry Tutor",
        "Fireship",
        "Harvard",
        "Stanford",
        "TED-Ed",
        "Veritasium",
    )

    val defaultAllowedStudyDomains = listOf(
        "wikipedia.org",
        "khanacademy.org",
        "coursera.org",
        "edx.org",
        "github.com",
        "stackoverflow.com",
        "scholar.google.com",
        "docs.google.com",
        "drive.google.com",
        "notion.so",
        "developer.android.com",
        "brilliant.org",
    )

    val defaultBlockedWebDomains = listOf(
        "pornhub.com",
        "xvideos.com",
        "xnxx.com",
        "xhamster.com",
        "redtube.com",
        "youporn.com",
        "spankbang.com",
        "chaturbate.com",
        "stripchat.com",
        "onlyfans.com",
        "eporner.com",
        "rule34.xxx",
    )

    val distractingApps = listOf(
        PresetDistractingApp("instagram", "Instagram", "com.instagram.android", "Social", 30),
        PresetDistractingApp("tiktok", "TikTok", "com.zhiliaoapp.musically", "Social", 30),
        PresetDistractingApp("x_twitter", "X (Twitter)", "com.twitter.android", "Social", 30),
        PresetDistractingApp("reddit", "Reddit", "com.reddit.frontpage", "Social", 30),
        PresetDistractingApp("snapchat", "Snapchat", "com.snapchat.android", "Social", 30),
        PresetDistractingApp("facebook", "Facebook", "com.facebook.katana", "Social", 30),
        PresetDistractingApp("youtube", "YouTube", "com.google.android.youtube", "Social", 30),
        PresetDistractingApp("netflix", "Netflix", "com.netflix.mediaclient", "Entertainment", 30),
        PresetDistractingApp("discord", "Discord", "com.discord", "Messaging", 30),
        PresetDistractingApp("twitch", "Twitch", "tv.twitch.android.app", "Entertainment", 30),
        PresetDistractingApp("roblox", "Roblox", "com.roblox.client", "Gaming", 30),
        PresetDistractingApp("clash_royale", "Clash Royale", "com.supercell.clashroyale", "Gaming", 30),
        PresetDistractingApp("cod_mobile", "Call of Duty Mobile", "com.activision.callofduty.shooter", "Gaming", 30),
        PresetDistractingApp("subway_surfers", "Subway Surfers", "com.kiloo.subwaysurf", "Gaming", 30),
        PresetDistractingApp("minecraft", "Minecraft", "com.mojang.minecraftpe", "Gaming", 30),
    )

    val challengeTemplates = listOf(
        ChallengeTemplate(
            id = "tpl_10h_week",
            title = "10-Hour Group Study Week",
            description = "Compete with friends to log 600 focused minutes this week.",
            targetType = ChallengeTargetType.MINUTES,
            targetValue = 600,
            xpReward = 400,
        ),
        ChallengeTemplate(
            id = "tpl_strict_5",
            title = "No Social & Games Sprint",
            description = "Finish 5 unpaused Strict Mode sessions (0m social/games).",
            targetType = ChallengeTargetType.STRICT_SESSIONS,
            targetValue = 5,
            xpReward = 350,
        ),
        ChallengeTemplate(
            id = "tpl_streak_7",
            title = "7-Day Study Streak Club",
            description = "Keep a daily focus streak alive with your group all week.",
            targetType = ChallengeTargetType.STREAK_DAYS,
            targetValue = 7,
            xpReward = 500,
        ),
        ChallengeTemplate(
            id = "tpl_20h_finals",
            title = "20-Hour Finals Marathon",
            description = "Push for 1,200 focused minutes together for bonus XP.",
            targetType = ChallengeTargetType.MINUTES,
            targetValue = 1200,
            xpReward = 800,
        ),
    )
}

object DateKeys {
    private fun dateFormatter() = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private fun dayLabelFormatter() = SimpleDateFormat("EEE", Locale.US)
    private fun shortDateFormatter() = SimpleDateFormat("MMM d", Locale.US)

    fun todayKey(nowMs: Long = System.currentTimeMillis()): String =
        dateFormatter().format(Date(nowMs))

    fun yesterdayKey(nowMs: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = nowMs
        cal.add(Calendar.DAY_OF_YEAR, -1)
        return dateFormatter().format(cal.time)
    }

    fun currentWeekKey(nowMs: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance(Locale.US)
        cal.minimalDaysInFirstWeek = 4
        cal.firstDayOfWeek = Calendar.MONDAY
        cal.timeInMillis = nowMs
        val year = cal.get(Calendar.YEAR)
        val week = cal.get(Calendar.WEEK_OF_YEAR)
        return String.format(Locale.US, "%04d-W%02d", year, week)
    }

    fun lastNDays(days: Int, nowMs: Long = System.currentTimeMillis()): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        val df = dateFormatter()
        val label = dayLabelFormatter()
        for (i in days - 1 downTo 0) {
            val cal = Calendar.getInstance()
            cal.timeInMillis = nowMs
            cal.add(Calendar.DAY_OF_YEAR, -i)
            result.add(df.format(cal.time) to label.format(cal.time).take(2))
        }
        return result
    }

    fun shortLabelFor(dateKey: String): String = try {
        val parsed = dateFormatter().parse(dateKey)
        if (parsed != null) shortDateFormatter().format(parsed) else dateKey
    } catch (_: Exception) {
        dateKey
    }

    fun deriveFriendCode(uid: String): String {
        val cleaned = uid.uppercase(Locale.US).filter { it.isLetterOrDigit() }
        val base = if (cleaned.length >= 8) cleaned.take(8) else cleaned.padEnd(6, 'X')
        return base
    }
}

fun formatDuration(totalMinutes: Long): String {
    if (totalMinutes < 60) return "${totalMinutes}m"
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return if (m == 0L) "${h}h" else "${h}h ${m}m"
}

fun formatClock(secondsRemaining: Int): String {
    val safe = secondsRemaining.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
