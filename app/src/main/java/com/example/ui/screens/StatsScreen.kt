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
import com.example.data.DateKeys
import com.example.data.FocusMode
import com.example.data.FocusSession
import com.example.data.UserProfile
import com.example.data.formatDuration
import com.example.ui.components.StreakHeatmap28
import com.example.ui.components.SubjectDonutChart
import com.example.ui.components.WeeklyBarChart
import com.example.ui.components.modeAccentColor
import com.example.ui.components.modeContainerColor
import com.example.ui.theme.NumericFontFamily
import com.example.ui.theme.LocalLockInColors

@Composable
fun StatsScreen(
    profile: UserProfile?,
    sessions: List<FocusSession>,
    onDeleteSession: (String) -> Unit,
) {
    val extras = LocalLockInColors.current
    val todayKey = remember { DateKeys.todayKey() }
    val last7 = remember { DateKeys.lastNDays(7) }
    val last28 = remember { DateKeys.lastNDays(28) }
    var selectedDateKey by remember { mutableStateOf<String?>(todayKey) }

    val minutesByDay = remember(sessions) {
        sessions.groupBy { it.dateKey }.mapValues { (_, list) -> list.sumOf { it.actualMinutes } }
    }
    val weeklyBars = remember(last7, minutesByDay) {
        last7.map { (key, label) -> Triple(key, label, minutesByDay[key] ?: 0L) }
    }
    val goalMinutes = (profile?.dailyGoalMinutes ?: 120L).coerceAtLeast(10L)

    val totalMinutes = remember(sessions) { sessions.sumOf { it.actualMinutes } }
    val weekTotalMinutes = remember(weeklyBars) { weeklyBars.sumOf { it.third } }
    val avgMinutes = remember(sessions) { if (sessions.isEmpty()) 0L else totalMinutes / sessions.size }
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
    val subjectSlices = remember(sessions, palette) {
        sessions.groupBy { it.subject }
            .entries
            .map { (subject, list) -> subject to list.sumOf { it.actualMinutes } }
            .sortedByDescending { it.second }
            .take(5)
            .mapIndexed { idx, (subject, mins) -> Triple(subject, mins, palette[idx % palette.size]) }
    }

    val modeTotals = remember(sessions) {
        FocusMode.entries.associateWith { mode ->
            sessions.filter { it.mode == mode.name }.sumOf { it.actualMinutes }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { Spacer(Modifier.height(4.dp)) }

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
                            label = "Sessions",
                            value = "${sessions.size}",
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
                                        val pct = if (totalMinutes > 0) (mins * 100 / totalMinutes) else 0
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
                            val ratio = if (totalMinutes > 0) mins.toFloat() / totalMinutes.toFloat() else 0f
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
