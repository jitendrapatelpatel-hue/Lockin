package com.example.data

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.ui.graphics.vector.ImageVector

data class LockdAchievement(
    val id: String,
    val title: String,
    val description: String,
    val current: Long,
    val target: Long,
    val unit: String,
    val icon: ImageVector,
) {
    val unlocked: Boolean get() = current >= target
    val progress: Float get() = if (target <= 0L) 1f else (current.toFloat() / target.toFloat()).coerceIn(0f, 1f)
}

object AchievementsCatalog {

    fun compute(
        profile: UserProfile?,
        sessions: List<FocusSession>,
        studyActivity: DailyStudyActivity,
        totalTrackedMinutes: Long,
        scheduledCount: Int,
        blockedAppsCount: Int,
    ): List<LockdAchievement> {
        val totalSessions = maxOf(sessions.size, studyActivity.totalSessionsLogged).toLong()
        val bestStreak = maxOf(profile?.currentStreakDays ?: 0L, profile?.longestStreakDays ?: 0L)
        val strictCount = maxOf(
            profile?.strictSessions ?: 0L,
            sessions.count { it.mode == FocusMode.STRICT.name }.toLong(),
        )
        val xp = profile?.xpPoints ?: 0L
        val totalHours = totalTrackedMinutes / 60L
        val distinctSubjects = maxOf(
            sessions.map { it.subject }.distinct().size,
            studyActivity.trackedSecondsBySubject.keys.size,
        ).toLong()

        return listOf(
            LockdAchievement(
                id = "first_step",
                title = "First Step",
                description = "Complete your first focus session",
                current = totalSessions.coerceAtMost(1L),
                target = 1L,
                unit = "session",
                icon = Icons.Rounded.Bolt,
            ),
            LockdAchievement(
                id = "focused_hour",
                title = "Focused Hour",
                description = "Study for 60 total minutes",
                current = totalTrackedMinutes.coerceAtMost(60L),
                target = 60L,
                unit = "min",
                icon = Icons.Rounded.Timer,
            ),
            LockdAchievement(
                id = "streak_3",
                title = "3-Day Spark",
                description = "Keep a 3-day study streak alive",
                current = bestStreak.coerceAtMost(3L),
                target = 3L,
                unit = "days",
                icon = Icons.Rounded.LocalFireDepartment,
            ),
            LockdAchievement(
                id = "streak_7",
                title = "Unstoppable Week",
                description = "Reach a 7-day daily streak",
                current = bestStreak.coerceAtMost(7L),
                target = 7L,
                unit = "days",
                icon = Icons.Rounded.EmojiEvents,
            ),
            LockdAchievement(
                id = "strict_5",
                title = "Iron Will",
                description = "Finish 5 Strict Mode sessions",
                current = strictCount.coerceAtMost(5L),
                target = 5L,
                unit = "strict",
                icon = Icons.Rounded.Shield,
            ),
            LockdAchievement(
                id = "hours_10",
                title = "Scholar Rising",
                description = "Accumulate 10 hours of deep study",
                current = totalHours.coerceAtMost(10L),
                target = 10L,
                unit = "hrs",
                icon = Icons.Rounded.Psychology,
            ),
            LockdAchievement(
                id = "xp_500",
                title = "XP Collector",
                description = "Earn 500 focus XP from completed timers",
                current = xp.coerceAtMost(500L),
                target = 500L,
                unit = "XP",
                icon = Icons.Rounded.AutoAwesome,
            ),
            LockdAchievement(
                id = "subjects_3",
                title = "Polymath",
                description = "Study across 3 different subjects",
                current = distinctSubjects.coerceAtMost(3L),
                target = 3L,
                unit = "subjects",
                icon = Icons.Rounded.MilitaryTech,
            ),
            LockdAchievement(
                id = "shield_builder",
                title = "Guard Master",
                description = "Pick 3+ apps to block from your phone",
                current = blockedAppsCount.toLong().coerceAtMost(3L),
                target = 3L,
                unit = "apps",
                icon = Icons.Rounded.WorkspacePremium,
            ),
            LockdAchievement(
                id = "planner_pro",
                title = "Routine Builder",
                description = "Schedule 2+ recurring study blocks",
                current = scheduledCount.toLong().coerceAtMost(2L),
                target = 2L,
                unit = "blocks",
                icon = Icons.Rounded.CalendarMonth,
            ),
        )
    }
}
