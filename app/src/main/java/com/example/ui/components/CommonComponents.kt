package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.FocusMode
import com.example.ui.theme.LocalLockInColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun modeAccentColor(mode: FocusMode): Color {
    val extras = LocalLockInColors.current
    return when (mode) {
        FocusMode.STRICT -> extras.strictAccent
        FocusMode.MODERATE -> extras.moderateAccent
        FocusMode.FLEXIBLE -> extras.flexibleAccent
    }
}

@Composable
fun modeContainerColor(mode: FocusMode): Color {
    val extras = LocalLockInColors.current
    return when (mode) {
        FocusMode.STRICT -> extras.strictContainer
        FocusMode.MODERATE -> extras.moderateContainer
        FocusMode.FLEXIBLE -> extras.flexibleContainer
    }
}

fun modeIcon(mode: FocusMode): ImageVector = when (mode) {
    FocusMode.STRICT -> Icons.Rounded.Shield
    FocusMode.MODERATE -> Icons.Rounded.Balance
    FocusMode.FLEXIBLE -> Icons.Rounded.SelfImprovement
}

@Composable
fun HeroBannerCard(
    @DrawableRes drawableRes: Int,
    contentDescription: String,
    eyebrow: String,
    title: String,
    subtitle: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 7.5f)
            .clip(RoundedCornerShape(22.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp)),
    ) {
        val previewPainter = if (LocalInspectionMode.current) painterResource(drawableRes) else null
        AsyncImage(
            model = drawableRes,
            contentDescription = contentDescription,
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xE60B0E13),
                            Color(0x990B0E13),
                            Color(0x260B0E13),
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.Bottom,
        ) {
            Surface(
                shape = CircleShape,
                color = accentColor.copy(alpha = 0.2f),
                modifier = Modifier.border(1.dp, accentColor.copy(alpha = 0.45f), CircleShape),
            ) {
                Text(
                    text = eyebrow,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = Color(0xFFF8FAFC),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFCBD5E1),
            )
        }
    }
}

@Composable
fun StreakMiniBadge(
    streakDays: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = LocalLockInColors.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = extras.streakContainer,
        modifier = modifier.border(1.dp, extras.streakAmber.copy(alpha = 0.4f), CircleShape),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.LocalFireDepartment,
                contentDescription = "Daily study streak",
                tint = extras.streakAmber,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "$streakDays",
                style = MaterialTheme.typography.labelLarge,
                color = extras.streakAmber,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun FocusTimerRing(
    progress: Float,
    accentColor: Color,
    isRunning: Boolean,
    modifier: Modifier = Modifier,
    centerContent: @Composable () -> Unit,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = 220f),
        label = "timerRing",
    )
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val tickColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 14.dp.toPx()
            val inset = strokePx + 14.dp.toPx()
            val diameter = size.minDimension - inset * 2f
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            val arcSize = Size(diameter, diameter)
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = diameter / 2f

            // Subtle ambient glow
            if (isRunning) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentColor.copy(alpha = 0.16f), Color.Transparent),
                        center = center,
                        radius = size.minDimension / 2f,
                    ),
                    radius = size.minDimension / 2f,
                    center = center,
                )
            }

            // Outer clock tick marks (60 ticks)
            val tickOuter = radius + 16.dp.toPx()
            for (i in 0 until 60) {
                val angleRad = (i * 6.0 - 90.0) * PI / 180.0
                val isMajor = i % 5 == 0
                val tickLen = if (isMajor) 8.dp.toPx() else 4.dp.toPx()
                val start = Offset(
                    center.x + (tickOuter - tickLen) * cos(angleRad).toFloat(),
                    center.y + (tickOuter - tickLen) * sin(angleRad).toFloat(),
                )
                val end = Offset(
                    center.x + tickOuter * cos(angleRad).toFloat(),
                    center.y + tickOuter * sin(angleRad).toFloat(),
                )
                drawLine(
                    color = if (isMajor) accentColor.copy(alpha = 0.45f) else tickColor,
                    start = start,
                    end = end,
                    strokeWidth = if (isMajor) 2.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            // Background track ring
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )

            // Active progress arc
            val sweep = animatedProgress * 360f
            if (sweep > 0.5f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colorStops = arrayOf(
                            0.0f to accentColor.copy(alpha = 0.7f),
                            0.5f to accentColor,
                            1.0f to accentColor.copy(alpha = 0.85f),
                        ),
                        center = center,
                    ),
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )

                // Luminous endpoint knob
                val endAngleRad = (sweep - 90f) * PI / 180.0
                val knobCenter = Offset(
                    center.x + radius * cos(endAngleRad).toFloat(),
                    center.y + radius * sin(endAngleRad).toFloat(),
                )
                drawCircle(
                    color = accentColor.copy(alpha = 0.35f),
                    radius = 12.dp.toPx(),
                    center = knobCenter,
                )
                drawCircle(
                    color = Color.White,
                    radius = 5.dp.toPx(),
                    center = knobCenter,
                )
            }
        }
        centerContent()
    }
}

@Composable
fun WeeklyBarChart(
    dayData: List<Triple<String, String, Long>>, // (dateKey, dayLabel, minutes)
    goalMinutes: Long,
    selectedDateKey: String?,
    onSelectDate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val maxVal = maxOf(goalMinutes, dayData.maxOfOrNull { it.third } ?: 0L, 60L).toFloat()
    val barColor = MaterialTheme.colorScheme.primary
    val goalLineColor = LocalLockInColors.current.streakAmber
    val mutedColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val count = dayData.size.coerceAtLeast(1)
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.54f).coerceAtMost(34.dp.toPx())
                val chartHeight = size.height - 8.dp.toPx()

                // Goal dashed line
                val goalY = chartHeight - (goalMinutes / maxVal).coerceIn(0f, 1f) * chartHeight
                drawLine(
                    color = goalLineColor.copy(alpha = 0.7f),
                    start = Offset(0f, goalY),
                    end = Offset(size.width, goalY),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                )

                dayData.forEachIndexed { idx, (key, _, minutes) ->
                    val xCenter = slotWidth * idx + slotWidth / 2f
                    val left = xCenter - barWidth / 2f
                    // Track pill
                    drawRoundRect(
                        color = mutedColor.copy(alpha = 0.4f),
                        topLeft = Offset(left, 4.dp.toPx()),
                        size = Size(barWidth, chartHeight - 4.dp.toPx()),
                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                    )
                    if (minutes > 0L) {
                        val h = ((minutes / maxVal).coerceIn(0.06f, 1f)) * (chartHeight - 4.dp.toPx())
                        val isSelected = selectedDateKey == key
                        drawRoundRect(
                            color = if (minutes >= goalMinutes) barColor else barColor.copy(alpha = if (isSelected) 0.9f else 0.55f),
                            topLeft = Offset(left, chartHeight - h),
                            size = Size(barWidth, h),
                            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                        )
                    }
                }
            }
            // Invisible click slots for accessible 48dp selection
            Row(modifier = Modifier.fillMaxSize()) {
                dayData.forEach { (key, _, _) ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clickable { onSelectDate(key) }
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            dayData.forEach { (key, label, mins) ->
                val isSelected = selectedDateKey == key
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    )
                    Text(
                        text = if (mins > 0) "${mins}m" else "—",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (mins > 0) MaterialTheme.colorScheme.onSurface else LocalLockInColors.current.subtleText,
                    )
                }
            }
        }
    }
}

@Composable
fun SubjectDonutChart(
    slices: List<Triple<String, Long, Color>>,
    modifier: Modifier = Modifier,
) {
    val total = slices.sumOf { it.second }.coerceAtLeast(1L).toFloat()
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 16.dp.toPx()
            val d = size.minDimension - strokePx
            val topLeft = Offset((size.width - d) / 2f, (size.height - d) / 2f)
            val arcSize = Size(d, d)

            if (slices.isEmpty()) {
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx),
                )
            } else {
                var startAngle = -90f
                slices.forEach { (_, mins, color) ->
                    val sweep = (mins / total) * 360f
                    drawArc(
                        color = color,
                        startAngle = startAngle,
                        sweepAngle = (sweep - 3f).coerceAtLeast(1f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                    startAngle += sweep
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${slices.sumOf { it.second }}m",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "total",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun StreakHeatmap28(
    days: List<Pair<String, String>>,
    minutesByDay: Map<String, Long>,
    goalMinutes: Long,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val rows = days.chunked(7)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { week ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                week.forEach { (dateKey, _) ->
                    val mins = minutesByDay[dateKey] ?: 0L
                    val ratio = if (goalMinutes <= 0) 0f else (mins.toFloat() / goalMinutes.toFloat())
                    val color = when {
                        mins <= 0L -> empty
                        ratio < 0.35f -> primary.copy(alpha = 0.28f)
                        ratio < 0.7f -> primary.copy(alpha = 0.56f)
                        ratio < 1.0f -> primary.copy(alpha = 0.80f)
                        else -> primary
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(color),
                    )
                }
                repeat(7 - week.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
