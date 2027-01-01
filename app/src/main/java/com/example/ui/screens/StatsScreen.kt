package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AchievementsCatalog
import com.example.data.DailyStudyActivity
import com.example.data.DateKeys
import com.example.data.FocusMode
import com.example.data.FocusSession
import com.example.data.UserProfile
import com.example.data.formatClock
import com.example.data.formatDuration
import com.example.ui.TimerState
import com.example.ui.components.StreakHeatmap28
import com.example.ui.components.SubjectDonutChart
import com.example.ui.components.WeeklyBarChart
import com.example.ui.components.modeAccentColor
import com.example.ui.components.modeContainerColor
import com.example.ui.theme.NumericFontFamily
import com.example.ui.theme.LocalLockInColors
import androidx.compose.material3.TextButton

@Composable
fun StatsScreen(
    profile: UserProfile?,
    sessions: List<FocusSession>,
    timer: TimerState,
    studyActivity: DailyStudyActivity,
    hasUsageAccess: Boolean,
    scheduledCount: Int = 0,
    blockedAppsCount: Int = 0,
    onEnableUsageAccess: () -> Unit,
    onDeleteSession: (String) -> Unit,
) {
    val extras = LocalLockInColors.current
    val todayKey = remember { DateKeys.todayKey() }
    val last7 = remember { DateKeys.lastNDays(7) }
    val last28 = remember { DateKeys.lastNDays(28) }
    var selectedDateKey by remember { mutableStateOf<String?>(todayKey) }

    // Live active timer seconds (for smooth ticking inside today's display)
    val liveActive = timer.activeSession && !timer.isBreakPhase
    val liveElapsedSeconds = if (liveActive) {
        when (timer.timerKind) {
            com.example.data.TimerKind.STOPWATCH -> timer.elapsedStopwatchSeconds
            else -> (timer.totalSeconds - timer.remainingSeconds).coerceAtLeast(0)
        }
    } else 0

    // Persistent study minutes per day: maxOf(saved Firestore completed sessions, locally flushed elapsed study seconds) + today's study app usage
    // This guarantees stopping/pausing/exiting a timer NEVER resets analytics!
    val minutesByDay = remember(sessions, studyActivity, todayKey, liveActive, liveElapsedSeconds) {
        val firestoreByDay = sessions.groupBy { it.dateKey }
            .mapValues { (_, list) -> list.sumOf { it.actualMinutes } }
        val allDays = (firestoreByDay.keys + studyActivity.trackedTimerSecondsByDay.keys + todayKey)
        val merged = mutableMapOf<String, Long>()
        for (day in allDays) {
            val fsMin = firestoreByDay[day] ?: 0L
            val localMin = (studyActivity.trackedTimerSecondsByDay[day] ?: 0L) / 60L
            var total = maxOf(fsMin, localMin)
            if (day == todayKey) {
                total += studyActivity.studyAppMinutesToday
            }
            merged[day] = total
        }
        merged
    }
    val todayTrackedSeconds = (studyActivity.trackedTimerSecondsByDay[todayKey] ?: 0L)
        .let { persisted -> if (liveActive && liveElapsedSeconds > 0) maxOf(persisted, liveElapsedSeconds.toLong()) else persisted }
    val todayStudyTotalMinutes = (minutesByDay[todayKey] ?: 0L)
    val todayDisplayValue = when {
        todayStudyTotalMinutes >= 60L -> formatDuration(todayStudyTotalMinutes)
        todayStudyTotalMinutes > 0L -> "${todayStudyTotalMinutes}m"
        todayTrackedSeconds > 0L -> formatClock(todayTrackedSeconds.toInt())
        else -> "0m"
    }

    val weeklyBars = remember(last7, minutesByDay) {
        last7.map { (key, label) -> Triple(key, label, minutesByDay[key] ?: 0L) }
    }
    val goalMinutes = (profile?.dailyGoalMinutes ?: 120L).coerceAtLeast(10L)

    val totalMinutes = remember(minutesByDay) { minutesByDay.values.sum() }
    val weekTotalMinutes = remember(weeklyBars) { weeklyBars.sumOf { it.third } }
    val totalSessionCount = maxOf(sessions.size, studyActivity.totalSessionsLogged)
    val avgMinutes = remember(totalMinutes, totalSessionCount) {
        if (totalSessionCount == 0) 0L else totalMinutes / totalSessionCount
    }
    val completionRate = remember(sessions) {
        if (sessions.isEmpty()) 0 else (sessions.count { it.completed } * 100) / sessions.size
    }

    val palette = listOf(
        MaterialTheme.colorScheme.primary,
        extras.moderateAccent,
        extras.streakAmber,
        extras.flexibleAccent,
        extras.strictAccent,
    )
    val subjectSlices = remember(sessions, studyActivity, palette) {
        val fsGrouped = sessions.groupBy { it.subject }
            .mapValues { (_, list) -> list.sumOf { it.actualMinutes } }
        val localGrouped = studyActivity.trackedSecondsBySubject
            .mapValues { (_, sec) -> (sec / 60L).coerceAtLeast(if (sec > 0L) 1L else 0L) }
        val keys = fsGrouped.keys + localGrouped.keys
        val merged = keys.associateWith { k -> maxOf(fsGrouped[k] ?: 0L, localGrouped[k] ?: 0L) }
            .toMutableMap()
        if (studyActivity.studyAppMinutesToday > 0L) {
            merged["Study Apps"] = (merged["Study Apps"] ?: 0L) + studyActivity.studyAppMinutesToday
        }
        merged.entries
            .filter { it.value > 0L }
            .sortedByDescending { it.value }
            .take(5)
            .mapIndexed { idx, (subject, mins) -> Triple(subject, mins, palette[idx % palette.size]) }
    }
    val subjectTotal = subjectSlices.sumOf { it.second }.coerceAtLeast(1L)

    val modeTotals = remember(sessions, studyActivity) {
        FocusMode.entries.associateWith { mode ->
            val fs = sessions.filter { it.mode == mode.name }.sumOf { it.actualMinutes }
            val local = (studyActivity.trackedSecondsByMode[mode.name] ?: 0L) / 60L
            maxOf(fs, local)
        }
    }
    val modeTotalSum = modeTotals.values.sum().coerceAtLeast(1L)

    val studyVsDistractTotal = (todayStudyTotalMinutes + studyActivity.distractedAppMinutesToday).coerceAtLeast(1L)
    val studyRatio = (todayStudyTotalMinutes.toFloat() / studyVsDistractTotal.toFloat()).coerceIn(0f, 1f)

    val achievements = remember(profile, sessions, studyActivity, totalMinutes, scheduledCount, blockedAppsCount) {
        AchievementsCatalog.compute(
            profile = profile,
            sessions = sessions,
            studyActivity = studyActivity,
            totalTrackedMinutes = totalMinutes,
            scheduledCount = scheduledCount,
            blockedAppsCount = blockedAppsCount,
        )
    }
    val unlockedCount = remember(achievements) { achievements.count { it.unlocked } }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { Spacer(Modifier.height(4.dp)) }

            // How You're Studying Today (persistent — never resets when timer stops!)
            item {
                val accent = MaterialTheme.colorScheme.primary
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(22.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (liveActive && timer.running) "STUDYING NOW · PERSISTENT" else "HOW YOU'RE STUDYING TODAY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                )
                                Text(
                                    text = todayDisplayValue,
                                    style = MaterialTheme.typography.displayMedium.copy(fontFamily = NumericFontFamily),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Counts real study time & study apps · Never resets when timer stops",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (liveActive) {
                                Surface(shape = CircleShape, color = modeContainerColor(timer.mode)) {
                                    Text(
                                        text = formatClock(liveElapsedSeconds),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = NumericFontFamily),
                                        color = modeAccentColor(timer.mode),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }

                        // Study vs Distracted ratio bar
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Study ${(studyRatio * 100).toInt()}% (${formatDuration(todayStudyTotalMinutes)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                )
                                Text(
                                    text = "Distracted ${((1f - studyRatio) * 100).toInt()}% (${formatDuration(studyActivity.distractedAppMinutesToday)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.strictAccent,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { studyRatio },
                                color = accent,
                                trackColor = if (studyActivity.distractedAppMinutesToday > 0L) {
                                    extras.strictAccent.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(CircleShape),
                            )
                        }

                        if (!hasUsageAccess) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Enable Usage Access to include real study & distraction apps automatically.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = onEnableUsageAccess) {
                                    Text("Enable", maxLines = 1)
                                }
                            }
                        } else if (studyActivity.studyAppBreakdown.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                studyActivity.studyAppBreakdown.take(3).forEach { (appName, mins) ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Text(
                                                text = appName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                            )
                                            Text(
                                                text = "${mins}m",
                                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = NumericFontFamily),
                                                color = accent,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Daily Streak Hero Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, extras.streakAmber.copy(alpha = 0.35f), RoundedCornerShape(22.dp)),
                ) {
                    Column(
                        modifier = Modifier
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        extras.streakContainer.copy(alpha = 0.65f),
                                        MaterialTheme.colorScheme.surfaceContainer,
                                    )
                                )
                            )
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(extras.streakAmber.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.LocalFireDepartment,
                                        contentDescription = "Streak flame",
                                        tint = extras.streakAmber,
                                        modifier = Modifier.size(30.dp),
                                    )
                                }
                                Column {
                                    Text(
                                        text = "${profile?.currentStreakDays ?: 0} Day Streak",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Best: ${profile?.longestStreakDays ?: 0} days · ${profile?.xpPoints ?: 0} XP",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        Text(
                            text = "28-DAY CONSISTENCY HEATMAP",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        StreakHeatmap28(
                            days = last28,
                            minutesByDay = minutesByDay,
                            goalMinutes = goalMinutes,
                        )
                    }
                }
            }

            // 2x2 KPI Tiles
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        KpiTile(
                            label = "Last 7 Days",
                            value = formatDuration(weekTotalMinutes),
                            icon = Icons.Rounded.Timer,
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        KpiTile(
                            label = "Study Sessions",
                            value = "$totalSessionCount",
                            icon = Icons.Rounded.AutoGraph,
                            accent = extras.moderateAccent,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        KpiTile(
                            label = "Avg Session",
                            value = "${avgMinutes}m",
                            icon = Icons.Rounded.Schedule,
                            accent = extras.flexibleAccent,
                            modifier = Modifier.weight(1f),
                        )
                        KpiTile(
                            label = "Completion",
                            value = "$completionRate%",
                            icon = Icons.Rounded.CheckCircle,
                            accent = extras.streakAmber,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // 7-Day Trend Bar Chart
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        val selectedMinutes = selectedDateKey?.let { minutesByDay[it] ?: 0L } ?: 0L
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Weekly Focus Trend", style = MaterialTheme.typography.titleLarge)
                            selectedDateKey?.let { key ->
                                Text(
                                    text = "${DateKeys.shortLabelFor(key)}: ${selectedMinutes}m",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Dashed line shows your ${formatDuration(goalMinutes)} daily goal",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(14.dp))
                        WeeklyBarChart(
                            dayData = weeklyBars,
                            goalMinutes = goalMinutes,
                            selectedDateKey = selectedDateKey,
                            onSelectDate = { selectedDateKey = it },
                        )
                    }
                }
            }

            // Subject Breakdown Donut Chart
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Subject Breakdown", style = MaterialTheme.typography.titleLarge)
                        if (subjectSlices.isEmpty()) {
                            Text(
                                text = "Complete a focus session to reveal your study breakdown by subject.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                SubjectDonutChart(
                                    slices = subjectSlices,
                                    modifier = Modifier.size(130.dp),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    subjectSlices.forEach { (subject, mins, color) ->
                                        val pct = (mins * 100 / subjectTotal)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .clip(CircleShape)
                                                        .background(color),
                                                )
                                                Text(
                                                    text = subject,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 1,
                                                )
                                            }
                                            Text(
                                                text = "$pct%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Mode Mix Breakdown
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Blocking Mode Distribution", style = MaterialTheme.typography.titleLarge)
                        FocusMode.entries.forEach { mode ->
                            val mins = modeTotals[mode] ?: 0L
                            val ratio = mins.toFloat() / modeTotalSum.toFloat()
                            val accent = modeAccentColor(mode)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(mode.displayName, style = MaterialTheme.typography.titleSmall, color = accent)
                                    Text(
                                        "${formatDuration(mins)} (${(ratio * 100).toInt()}%)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    color = accent,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                )
                            }
                        }
                    }
                }
            }

            // 10 Achievements Showcase
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, extras.streakAmber.copy(alpha = 0.35f), RoundedCornerShape(20.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Achievements", style = MaterialTheme.typography.titleLarge)
                            Surface(shape = CircleShape, color = extras.streakContainer) {
                                Text(
                                    text = "$unlockedCount / ${achievements.size} Unlocked",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.streakAmber,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }

                        achievements.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                pair.forEach { ach ->
                                    val accent = if (ach.unlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (ach.unlocked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                        else MaterialTheme.colorScheme.surfaceContainerHighest,
                                        modifier = Modifier
                                            .weight(1f)
                                            .border(
                                                1.dp,
                                                if (ach.unlocked) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                                else MaterialTheme.colorScheme.outlineVariant,
                                                RoundedCornerShape(14.dp),
                                            ),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Icon(
                                                    imageVector = ach.icon,
                                                    contentDescription = ach.title,
                                                    tint = accent,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Text(
                                                    text = ach.title,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = if (ach.unlocked) MaterialTheme.colorScheme.onSurface
                                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                )
                                            }
                                            Text(
                                                text = ach.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                            )
                                            LinearProgressIndicator(
                                                progress = { ach.progress },
                                                color = if (ach.unlocked) MaterialTheme.colorScheme.primary else extras.streakAmber,
                                                trackColor = MaterialTheme.colorScheme.surfaceContainer,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(5.dp)
                                                    .clip(CircleShape),
                                            )
                                            Text(
                                                text = if (ach.unlocked) "Unlocked!" else "${ach.current}/${ach.target} ${ach.unit}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (ach.unlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontWeight = if (ach.unlocked) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        }
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Recent Sessions History
            item {
                Text(
                    text = "RECENT SESSIONS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            }

            if (sessions.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("No focus sessions yet", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Start a timer on the Focus tab to track your productivity and build a streak.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(sessions.take(25), key = { it.id.ifBlank { "${it.dateKey}_${it.subject}_${it.xpEarned}" } }) { session ->
                    val mode = FocusMode.fromRaw(session.mode)
                    val accent = modeAccentColor(mode)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(session.subject, style = MaterialTheme.typography.titleSmall)
                                    Surface(shape = RoundedCornerShape(6.dp), color = modeContainerColor(mode)) {
                                        Text(
                                            text = mode.displayName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = accent,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = "${DateKeys.shortLabelFor(session.dateKey)} · ${session.actualMinutes}m · +${session.xpEarned} XP" +
                                        if (!session.completed) " (partial)" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (session.id.isNotBlank()) {
                                IconButton(onClick = { onDeleteSession(session.id) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete session",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun KpiTile(
    label: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium.copy(fontFamily = NumericFontFamily),
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
