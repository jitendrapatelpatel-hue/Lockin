package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppBlockRule
import com.example.data.DateKeys
import com.example.data.FocusMode
import com.example.data.FocusSession
import com.example.data.LockInCatalog
import com.example.data.UserProfile
import com.example.data.formatClock
import com.example.data.formatDuration
import com.example.ui.TimerState
import com.example.ui.components.FocusTimerRing
import com.example.ui.components.modeAccentColor
import com.example.ui.components.modeContainerColor
import com.example.ui.components.modeIcon
import com.example.ui.theme.NumericFontFamily
import com.example.ui.theme.LocalLockInColors
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusScreen(
    timer: TimerState,
    profile: UserProfile?,
    sessions: List<FocusSession>,
    appRules: List<AppBlockRule>,
    onSelectMode: (FocusMode) -> Unit,
    onSelectPreset: (Int) -> Unit,
    onSelectSubject: (String) -> Unit,
    onConfigureCustom: (minutes: Int, subject: String, rounds: Int, breakMinutes: Int) -> Unit,
    onStart: () -> Unit,
    onPauseOrBreak: () -> Unit,
    onCompleteOrEnd: (completed: Boolean) -> Unit,
    onQuickLog: (minutes: Int, subject: String, mode: FocusMode) -> Unit,
    onDismissBanner: () -> Unit,
    onOpenBlocker: () -> Unit,
) {
    var showCustomSheet by remember { mutableStateOf(false) }
    var showQuickLogDialog by remember { mutableStateOf(false) }
    var showStrictExitDialog by remember { mutableStateOf(false) }

    val accent = modeAccentColor(timer.mode)
    val extras = LocalLockInColors.current

    val todayKey = remember { DateKeys.todayKey() }
    val todayMinutes = remember(sessions, todayKey) {
        sessions.filter { it.dateKey == todayKey }.sumOf { it.actualMinutes }
    }
    val goalMinutes = (profile?.dailyGoalMinutes ?: 120L).coerceAtLeast(10L)
    val goalProgress = (todayMinutes.toFloat() / goalMinutes.toFloat()).coerceIn(0f, 1f)

    val protectedCount = remember(appRules, timer.mode) {
        appRules.count { rule ->
            rule.enabled && when (timer.mode) {
                FocusMode.STRICT -> rule.blockInStrict
                FocusMode.MODERATE -> rule.blockInModerate
                FocusMode.FLEXIBLE -> rule.blockInFlexible
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Today's Daily Goal Progress Strip
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "Today's Focus Goal",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${formatDuration(todayMinutes)} of ${formatDuration(goalMinutes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = "${(goalProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = NumericFontFamily),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { goalProgress },
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // 3 Blocking Modes Selector: Strict | Moderate | Flexible
            Text(
                text = "BLOCKING MODE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp, start = 4.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FocusMode.entries.forEach { mode ->
                    val selected = timer.mode == mode
                    val mAccent = modeAccentColor(mode)
                    val mContainer = modeContainerColor(mode)
                    Surface(
                        onClick = { onSelectMode(mode) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) mContainer else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .weight(1f)
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) mAccent else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(16.dp),
                            )
                            .testTag("mode_chip_${mode.name.lowercase()}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = modeIcon(mode),
                                contentDescription = "${mode.displayName} mode",
                                tint = if (selected) mAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = mode.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) mAccent else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            Text(
                                text = when (mode) {
                                    FocusMode.STRICT -> "0m Social/Games"
                                    FocusMode.MODERATE -> "Max 15m / day"
                                    FocusMode.FLEXIBLE -> "Max 30m / day"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) mAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = timer.mode.shortDescription,
                style = MaterialTheme.typography.bodySmall,
                color = accent,
                textAlign = TextAlign.Center,
            )

            // Completion Celebration Banner
            AnimatedVisibility(
                visible = timer.completedBannerXp != null,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                timer.completedBannerXp?.let { earned ->
                    Surface(
                        onClick = onDismissBanner,
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = "Session completed",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Session saved! +$earned XP",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    text = "Daily streak & weekly leaderboard updated.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Radial Live Focus Timer
            FocusTimerRing(
                progress = timer.progress,
                accentColor = accent,
                isRunning = timer.running,
                modifier = Modifier.size(268.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = CircleShape,
                        color = modeContainerColor(timer.mode),
                    ) {
                        Text(
                            text = timer.subject,
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (timer.paused && timer.breakRemainingSeconds > 0) {
                            formatClock(timer.breakRemainingSeconds)
                        } else {
                            formatClock(timer.remainingSeconds)
                        },
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontFamily = NumericFontFamily,
                            fontSize = 46.sp,
                            letterSpacing = (-1.5).sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = when {
                            timer.paused && timer.breakRemainingSeconds > 0 -> "Emergency break"
                            timer.paused -> "Paused · Flexible nudge"
                            timer.running && timer.roundsTarget > 1 -> "Round ${timer.currentRound} of ${timer.roundsTarget}"
                            timer.running -> "${timer.mode.displayName} shield active"
                            else -> "Ready · ${timer.plannedMinutes} min session"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Primary Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!timer.activeSession) {
                    Button(
                        onClick = onStart,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = MaterialTheme.colorScheme.background,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("start_focus_button"),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Start ${timer.mode.displayName} Focus",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    FilledTonalButton(
                        onClick = { showCustomSheet = true },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("custom_timer_button"),
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Customize focus timer")
                    }
                } else {
                    if (timer.paused) {
                        Button(
                            onClick = onStart,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .testTag("resume_focus_button"),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Resume", style = MaterialTheme.typography.titleMedium)
                        }
                    } else if (timer.mode != FocusMode.STRICT) {
                        FilledTonalButton(
                            onClick = onPauseOrBreak,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .testTag("pause_focus_button"),
                        ) {
                            Icon(
                                if (timer.mode == FocusMode.MODERATE) Icons.Rounded.Coffee else Icons.Rounded.Pause,
                                contentDescription = null,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (timer.mode == FocusMode.MODERATE) {
                                    if (timer.breakUsedThisSession) "Break Used" else "5m Break"
                                } else "Pause",
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                    }

                    Button(
                        onClick = { onCompleteOrEnd(true) },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("complete_session_button"),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Finish & Save", style = MaterialTheme.typography.titleSmall)
                    }

                    OutlinedButton(
                        onClick = {
                            if (timer.mode == FocusMode.STRICT) showStrictExitDialog = true
                            else onCompleteOrEnd(false)
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("end_early_button"),
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = "End session early", tint = extras.strictAccent)
                    }
                }
            }

            if (timer.flexibleNudgeShown && timer.paused) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = extras.flexibleContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                ) {
                    Text(
                        text = "Take 3 slow breaths. Ready to return to ${timer.subject}?",
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.flexibleAccent,
                        modifier = Modifier.padding(12.dp),
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // Quick Timer Presets
            if (!timer.activeSession) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "TIMER PRESETS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = { showQuickLogDialog = true },
                        modifier = Modifier.testTag("quick_log_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Quick Log")
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LockInCatalog.timerPresetsMinutes.forEach { preset ->
                        val selected = timer.plannedMinutes == preset
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectPreset(preset) },
                            label = {
                                Text(
                                    text = "${preset}m",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = NumericFontFamily),
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.testTag("preset_${preset}m"),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Subject Tags
                Text(
                    text = "STUDY SUBJECT",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp, start = 4.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LockInCatalog.subjects.forEach { subject ->
                        FilterChip(
                            selected = timer.subject == subject,
                            onClick = { onSelectSubject(subject) },
                            label = { Text(subject) },
                            modifier = Modifier.testTag("subject_chip_${subject.lowercase().replace(" ", "_")}"),
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Protected Apps Shield Summary Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenBlocker)
                    .testTag("protected_apps_card"),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(modeContainerColor(timer.mode)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "App block shield",
                            tint = accent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (protectedCount == 0) "Social & Games Auto-Guard (${timer.mode.displayName} Mode)" else "$protectedCount apps guarded in ${timer.mode.displayName} Mode",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (protectedCount == 0) "Tap to turn on Accessibility Blocker & keep guard active 24/7" else "Tap to check Always-On status and adjust daily limits",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showCustomSheet) {
        CustomTimerSheet(
            initialMinutes = timer.plannedMinutes,
            initialSubject = timer.subject,
            initialRounds = timer.roundsTarget,
            initialBreak = timer.breakMinutes,
            onDismiss = { showCustomSheet = false },
            onApply = { min, subj, rounds, brk ->
                onConfigureCustom(min, subj, rounds, brk)
                showCustomSheet = false
            },
        )
    }

    if (showQuickLogDialog) {
        QuickLogDialog(
            defaultSubject = timer.subject,
            defaultMode = timer.mode,
            onDismiss = { showQuickLogDialog = false },
            onLog = { min, subj, mode ->
                onQuickLog(min, subj, mode)
                showQuickLogDialog = false
            },
        )
    }

    if (showStrictExitDialog) {
        StrictReflectionExitDialog(
            onStayFocused = { showStrictExitDialog = false },
            onConfirmExit = {
                showStrictExitDialog = false
                onCompleteOrEnd(false)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomTimerSheet(
    initialMinutes: Int,
    initialSubject: String,
    initialRounds: Int,
    initialBreak: Int,
    onDismiss: () -> Unit,
    onApply: (Int, String, Int, Int) -> Unit,
) {
    var minutes by remember { mutableFloatStateOf(initialMinutes.toFloat().coerceIn(5f, 180f)) }
    var subject by remember { mutableStateOf(initialSubject) }
    var rounds by remember { mutableIntStateOf(initialRounds) }
    var breakMin by remember { mutableFloatStateOf(initialBreak.toFloat().coerceIn(5f, 30f)) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Custom Focus Timer", style = MaterialTheme.typography.headlineMedium)

            OutlinedTextField(
                value = subject,
                onValueChange = { if (it.length <= 40) subject = it },
                label = { Text("Study subject / goal") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Focus duration", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${minutes.toInt()} min",
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = NumericFontFamily),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = minutes,
                    onValueChange = { minutes = it },
                    valueRange = 5f..180f,
                    steps = 34,
                )
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Break between rounds", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${breakMin.toInt()} min",
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = NumericFontFamily),
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
                Slider(
                    value = breakMin,
                    onValueChange = { breakMin = it },
                    valueRange = 5f..30f,
                    steps = 4,
                )
            }

            Text("Rounds", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..4).forEach { r ->
                    FilterChip(
                        selected = rounds == r,
                        onClick = { rounds = r },
                        label = { Text("$r×") },
                    )
                }
            }

            Button(
                onClick = { onApply(minutes.toInt(), subject, rounds, breakMin.toInt()) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("apply_custom_timer_button"),
            ) {
                Text("Apply Timer", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun QuickLogDialog(
    defaultSubject: String,
    defaultMode: FocusMode,
    onDismiss: () -> Unit,
    onLog: (Int, String, FocusMode) -> Unit,
) {
    var minutes by remember { mutableFloatStateOf(30f) }
    var subject by remember { mutableStateOf(defaultSubject) }
    var mode by remember { mutableStateOf(defaultMode) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick Log Study Session") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Log an offline study block toward your streak, analytics, and weekly challenges.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { if (it.length <= 40) subject = it },
                    label = { Text("Subject") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Duration", style = MaterialTheme.typography.titleSmall)
                    Text("${minutes.toInt()} min", color = MaterialTheme.colorScheme.primary)
                }
                Slider(value = minutes, onValueChange = { minutes = it }, valueRange = 5f..180f, steps = 34)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FocusMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = { mode = m },
                            label = { Text(m.displayName, maxLines = 1) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onLog(minutes.toInt(), subject, mode) }) {
                Text("Save Session")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun StrictReflectionExitDialog(
    onStayFocused: () -> Unit,
    onConfirmExit: () -> Unit,
) {
    var countdown by remember { mutableIntStateOf(10) }
    LaunchedEffect(Unit) {
        while (countdown > 0) {
            delay(1000L)
            countdown -= 1
        }
    }

    AlertDialog(
        onDismissRequest = onStayFocused,
        icon = {
            Icon(
                Icons.Rounded.Shield,
                contentDescription = null,
                tint = LocalLockInColors.current.strictAccent,
            )
        },
        title = { Text("Strict Mode Lock Active") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Take a breath before breaking your focus streak. Exiting early awards 50% XP and does not count as a completed Strict session.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (countdown > 0) {
                    Text(
                        text = "Reflection hold: ${countdown}s remaining",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalLockInColors.current.strictAccent,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onStayFocused) {
                Text("Stay Locked In")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onConfirmExit,
                enabled = countdown == 0,
            ) {
                Text(if (countdown > 0) "Exit (${countdown}s)" else "End Early")
            }
        },
    )
}
