package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.FocusMode
import com.example.data.LockInCatalog
import com.example.data.OnboardingCatalog
import com.example.data.OnboardingStore
import com.example.data.ScheduleStartStatus
import com.example.data.ScheduleStore
import com.example.data.StudyScheduleItem
import com.example.ui.components.modeAccentColor
import com.example.ui.components.modeContainerColor
import com.example.ui.theme.LocalLockInColors
import kotlinx.coroutines.delay
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlannerScreen(
    streakDays: Long,
    currentUserId: String = "",
    onStartScheduledSession: (minutes: Int, subject: String, mode: FocusMode) -> Unit,
) {
    val context = LocalContext.current
    val extras = LocalLockInColors.current
    var items by remember { mutableStateOf(ScheduleStore.load(context)) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            nowMs = System.currentTimeMillis()
        }
    }
    val todayDayIdx = remember(nowMs) {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        (cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)
    }
    var selectedDay by remember { mutableIntStateOf(todayDayIdx) }
    var showAddSheet by remember { mutableStateOf(false) }

    val savedProfile = remember(currentUserId) { OnboardingStore.loadProfile(context, currentUserId) }
    var studyTimeSlot by remember(currentUserId) { mutableStateOf(savedProfile.preferredStudyTime) }
    var studyDaysPattern by remember(currentUserId) { mutableStateOf(savedProfile.studyDaysPattern) }
    val suggestions = remember(studyTimeSlot, studyDaysPattern, savedProfile) {
        OnboardingStore.suggestedSchedules(
            preferredStudyTime = studyTimeSlot,
            dayPatternLabel = studyDaysPattern,
            examLabel = savedProfile.effectiveExamLabel(),
        )
    }

    val dayLabels = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    val dayItems = remember(items, selectedDay) {
        items.filter { selectedDay in it.repeatDays }
    }

    fun persist(next: List<StudyScheduleItem>) {
        val sorted = next.sortedWith(compareBy({ it.startHour }, { it.startMinute }))
        items = sorted
        ScheduleStore.save(context, sorted)
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Spacer(Modifier.height(4.dp)) }

            // Header Streak & Add Button Card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Weekly Study Schedule", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "Keep your $streakDays-day streak going with repeating sessions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FilledTonalButton(
                            onClick = { showAddSheet = true },
                            modifier = Modifier.testTag("add_schedule_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Plan")
                        }
                    }
                }
            }

            // Ask for Study Time & Smart Schedule Suggestions
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(20.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "SUGGESTED FOR YOUR STUDY TIME",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            OnboardingCatalog.studyTimeSlots.forEach { slot ->
                                FilterChip(
                                    selected = studyTimeSlot == slot,
                                    onClick = {
                                        studyTimeSlot = slot
                                        if (currentUserId.isNotBlank()) {
                                            OnboardingStore.saveProfile(
                                                context,
                                                currentUserId,
                                                savedProfile.copy(preferredStudyTime = slot, studyDaysPattern = studyDaysPattern),
                                            )
                                        }
                                    },
                                    label = { Text(slot, maxLines = 1) },
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OnboardingCatalog.dayPatterns.forEach { (label, _) ->
                                FilterChip(
                                    selected = studyDaysPattern == label,
                                    onClick = {
                                        studyDaysPattern = label
                                        if (currentUserId.isNotBlank()) {
                                            OnboardingStore.saveProfile(
                                                context,
                                                currentUserId,
                                                savedProfile.copy(preferredStudyTime = studyTimeSlot, studyDaysPattern = label),
                                            )
                                        }
                                    },
                                    label = { Text(label, maxLines = 1) },
                                )
                            }
                        }
                        suggestions.forEach { sug ->
                            val alreadyAdded = items.any {
                                it.startHour == sug.startHour && it.startMinute == sug.startMinute && it.durationMinutes == sug.durationMinutes
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sug.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                    Text(
                                        text = "${sug.timeLabel} · ${sug.dayLabel} · ${sug.mode.displayName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        if (!alreadyAdded) {
                                            persist(items + sug.toScheduleItem())
                                        }
                                    },
                                    enabled = !alreadyAdded,
                                    modifier = Modifier.testTag("add_suggested_${sug.id}"),
                                ) {
                                    Text(if (alreadyAdded) "Added" else "Add")
                                }
                            }
                        }
                    }
                }
            }

            // 7-day Weekly Calendar Strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    dayLabels.forEachIndexed { idx, label ->
                        val selected = selectedDay == idx
                        val isToday = idx == todayDayIdx
                        val count = items.count { idx in it.repeatDays && it.enabled }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    when {
                                        selected -> MaterialTheme.colorScheme.primaryContainer
                                        else -> MaterialTheme.colorScheme.surfaceContainer
                                    }
                                )
                                .border(
                                    1.dp,
                                    when {
                                        selected -> MaterialTheme.colorScheme.primary
                                        isToday -> extras.streakAmber.copy(alpha = 0.6f)
                                        else -> MaterialTheme.colorScheme.outlineVariant
                                    },
                                    RoundedCornerShape(14.dp),
                                )
                                .clickable { selectedDay = idx }
                                .padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (count > 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                        else MaterialTheme.colorScheme.surfaceContainerHighest
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "$count",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (count > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }

            if (dayItems.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp),
                            )
                            Text("No sessions planned for ${dayLabels[selectedDay]}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Tap 'Plan' to schedule a daily or weekly focus block.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(dayItems, key = { it.id }) { item ->
                    val accent = modeAccentColor(item.mode)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${item.formattedTime()} · ${item.durationMinutes}m · ${item.subject}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (selectedDay == todayDayIdx && item.startStatus(nowMs) == ScheduleStartStatus.UPCOMING) {
                                        Text(
                                            text = "Locked until ${item.formattedTime()}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                Switch(
                                    checked = item.enabled,
                                    onCheckedChange = { enabled ->
                                        persist(items.map { if (it.id == item.id) it.copy(enabled = enabled) else it })
                                    },
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Surface(shape = CircleShape, color = modeContainerColor(item.mode)) {
                                        Text(
                                            text = item.mode.displayName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = accent,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                    Text(
                                        text = item.repeatSummary(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val status = if (selectedDay != todayDayIdx) {
                                        if (!item.enabled) ScheduleStartStatus.DISABLED else ScheduleStartStatus.WRONG_DAY
                                    } else {
                                        item.startStatus(nowMs)
                                    }
                                    val canStartNow = status == ScheduleStartStatus.READY
                                    val btnLabel = if (selectedDay != todayDayIdx && item.enabled) {
                                        dayLabels[selectedDay]
                                    } else {
                                        item.lockedStatusLabel(nowMs)
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            if (canStartNow) {
                                                onStartScheduledSession(item.durationMinutes, item.subject, item.mode)
                                            }
                                        },
                                        enabled = canStartNow,
                                        modifier = Modifier.testTag("start_schedule_${item.id}"),
                                    ) {
                                        Icon(
                                            imageVector = if (canStartNow) Icons.Rounded.PlayArrow else Icons.Rounded.Lock,
                                            contentDescription = if (canStartNow) "Start scheduled session" else "Locked until scheduled time",
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(btnLabel)
                                    }
                                    IconButton(onClick = { persist(items.filterNot { it.id == item.id }) }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete scheduled session",
                                            tint = extras.strictAccent,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showAddSheet) {
        AddScheduleSheet(
            initialDay = selectedDay,
            onDismiss = { showAddSheet = false },
            onSave = { newItem ->
                persist(items + newItem)
                showAddSheet = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddScheduleSheet(
    initialDay: Int,
    onDismiss: () -> Unit,
    onSave: (StudyScheduleItem) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("Deep Study") }
    var hour by remember { mutableFloatStateOf(9f) }
    var minute by remember { mutableFloatStateOf(0f) }
    var duration by remember { mutableFloatStateOf(50f) }
    var mode by remember { mutableStateOf(FocusMode.STRICT) }
    var selectedDays by remember { mutableStateOf(setOf(initialDay)) }
    val dayLabels = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Schedule Study Session", style = MaterialTheme.typography.headlineMedium)
            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 40) title = it },
                label = { Text("Session Title (e.g. Morning Math)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Subject", style = MaterialTheme.typography.titleSmall)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LockInCatalog.subjects.forEach { subj ->
                    FilterChip(selected = subject == subj, onClick = { subject = subj }, label = { Text(subj) })
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Start Time", style = MaterialTheme.typography.titleSmall)
                Text(
                    "%02d:%02d".format(hour.toInt(), minute.toInt()),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
            Slider(value = hour, onValueChange = { hour = it }, valueRange = 0f..23f, steps = 22)
            Slider(value = minute, onValueChange = { minute = it }, valueRange = 0f..45f, steps = 2)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Duration", style = MaterialTheme.typography.titleSmall)
                Text("${duration.toInt()} min", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Slider(value = duration, onValueChange = { duration = it }, valueRange = 15f..180f, steps = 10)

            Text("Blocking Mode", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FocusMode.entries.forEach { m ->
                    FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.displayName) })
                }
            }

            Text("Repeat Days", style = MaterialTheme.typography.titleSmall)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                dayLabels.forEachIndexed { idx, lbl ->
                    val on = idx in selectedDays
                    FilterChip(
                        selected = on,
                        onClick = {
                            selectedDays = if (on && selectedDays.size > 1) selectedDays - idx else selectedDays + idx
                        },
                        label = { Text(lbl) },
                    )
                }
            }

            Button(
                onClick = {
                    onSave(
                        StudyScheduleItem(
                            title = title.trim().ifBlank { "$subject Session" },
                            subject = subject,
                            startHour = hour.toInt(),
                            startMinute = minute.toInt(),
                            durationMinutes = duration.toInt(),
                            mode = mode,
                            repeatDays = selectedDays,
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Text("Save to Schedule")
            }
        }
    }
}
