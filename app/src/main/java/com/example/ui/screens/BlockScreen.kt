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
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.blocking.BlockConfigStore
import com.example.data.AppBlockRule
import com.example.data.FocusMode
import com.example.data.LockInCatalog
import com.example.data.PresetDistractingApp
import com.example.data.UsageStatsHelper
import com.example.ui.components.HeroBannerCard
import com.example.ui.components.modeAccentColor
import com.example.ui.components.modeContainerColor
import com.example.ui.theme.LocalLockInColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockScreen(
    rules: List<AppBlockRule>,
    hasUsageAccess: Boolean,
    liveUsageByPackage: Map<String, Int>,
    activeMode: FocusMode,
    sessionActive: Boolean,
    alwaysOnEnabled: Boolean,
    autoBlockSocialGames: Boolean,
    accessibilityEnabled: Boolean,
    ignoringBattery: Boolean,
    onToggleAlwaysOn: (Boolean) -> Unit,
    onToggleAutoBlockSocialGames: (Boolean) -> Unit,
    onRefreshUsage: () -> Unit,
    onAddPreset: (PresetDistractingApp) -> Unit,
    onAddPopularPack: (List<PresetDistractingApp>) -> Unit,
    onSaveRule: (
        ruleId: String?,
        appName: String,
        packageName: String,
        category: String,
        dailyLimitMinutes: Int,
        enabled: Boolean,
        blockInStrict: Boolean,
        blockInModerate: Boolean,
        blockInFlexible: Boolean,
        usedTodayMinutes: Int,
    ) -> Unit,
    onToggleRule: (ruleId: String, enabled: Boolean) -> Unit,
    onDeleteRule: (ruleId: String) -> Unit,
) {
    val context = LocalContext.current
    val extras = LocalLockInColors.current
    var notificationsGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }
    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> notificationsGranted = granted },
    )
    var showAddSheet by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<AppBlockRule?>(null) }
    var previewMode by remember(activeMode) { mutableStateOf(activeMode) }
    var selectedCategory by remember { mutableStateOf("All") }

    val enabledCount = remember(rules) { rules.count { it.enabled } }
    val trackedPackages = remember(rules) { rules.map { it.packageName }.toSet() }
    val socialAndGamesPresets = remember {
        LockInCatalog.distractingApps.filter { it.category == "Social" || it.category == "Gaming" }
    }
    val filteredRules = remember(rules, selectedCategory) {
        if (selectedCategory == "All") rules
        else rules.filter { it.effectiveCategory().equals(selectedCategory, ignoreCase = true) }
    }
    val blockedInPreviewCount = remember(rules, previewMode, liveUsageByPackage) {
        rules.count { rule ->
            if (!rule.enabled) return@count false
            val used = (liveUsageByPackage[rule.packageName]?.toLong() ?: rule.usedTodayMinutes)
            val cap = rule.effectiveDailyCapFor(previewMode)
            (previewMode == FocusMode.STRICT && rule.isSocialOrGame()) || used >= cap
        }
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

            item {
                HeroBannerCard(
                    drawableRes = R.drawable.img_blocker_banner,
                    contentDescription = "Frosted emerald distraction shield illustration",
                    eyebrow = if (sessionActive) "SHIELD ACTIVE · ${activeMode.displayName.uppercase()}" else "MODE LIMIT POLICY",
                    title = "$enabledCount Apps Protected",
                    subtitle = when (previewMode) {
                        FocusMode.STRICT -> "Strict: 0m allowed for Social Media & Games"
                        FocusMode.MODERATE -> "Moderate: Max 15m/day allowed for distractions"
                        FocusMode.FLEXIBLE -> "Flexible: Max 30m/day allowed for distractions"
                    },
                    accentColor = modeAccentColor(previewMode),
                )
            }

            // 3-Mode Limit Policy Comparison Strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FocusMode.entries.forEach { mode ->
                        val selected = previewMode == mode
                        val accent = modeAccentColor(mode)
                        val container = modeContainerColor(mode)
                        Surface(
                            onClick = { previewMode = mode },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) container else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .weight(1f)
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(14.dp),
                                )
                                .testTag("blocker_mode_preview_${mode.name.lowercase()}"),
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = mode.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = when (mode) {
                                        FocusMode.STRICT -> "0m Social/Games"
                                        FocusMode.MODERATE -> "≤ 15 min / day"
                                        FocusMode.FLEXIBLE -> "≤ 30 min / day"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // Always-On Background Blocker Control & Permission Setup Card
            item {
                val guardReady = alwaysOnEnabled && accessibilityEnabled
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (guardReady) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                            else extras.streakAmber.copy(alpha = 0.55f),
                            RoundedCornerShape(20.dp),
                        ),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (guardReady) MaterialTheme.colorScheme.primaryContainer
                                            else extras.streakContainer
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (guardReady) Icons.Rounded.CheckCircle else Icons.Rounded.Shield,
                                        contentDescription = null,
                                        tint = if (guardReady) MaterialTheme.colorScheme.primary else extras.streakAmber,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Column {
                                    Text(
                                        text = if (guardReady) "Always-On Blocker Active" else "Enable Background Blocker",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = if (guardReady) "Stays active even if cleared from Recents"
                                        else "Turn on Accessibility below to block apps 24/7",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (guardReady) MaterialTheme.colorScheme.primary else extras.streakAmber,
                                    )
                                }
                            }
                            Switch(
                                checked = alwaysOnEnabled,
                                onCheckedChange = onToggleAlwaysOn,
                                modifier = Modifier.testTag("toggle_always_on_guard"),
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Auto-block Social & Games", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "YouTube, Instagram, TikTok, X, Reddit, Roblox & more",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = autoBlockSocialGames,
                                onCheckedChange = onToggleAutoBlockSocialGames,
                                modifier = Modifier.testTag("toggle_auto_block_social"),
                            )
                        }

                        GuardPermissionRow(
                            title = "1. Accessibility Blocker",
                            subtitle = if (accessibilityEnabled) "Instantly blocks apps even after clearing Recents"
                            else "Required · Find LockIn → Turn ON",
                            granted = accessibilityEnabled,
                            actionLabel = "Enable",
                            testTag = "enable_accessibility_button",
                            onAction = { BlockConfigStore.openAccessibilitySettings(context) },
                        )

                        GuardPermissionRow(
                            title = "2. Usage Access",
                            subtitle = if (hasUsageAccess) "$blockedInPreviewCount app(s) blocked or at ${previewMode.displayName} cap"
                            else "Required for 15m / 30m daily limits",
                            granted = hasUsageAccess,
                            actionLabel = if (hasUsageAccess) "Refresh" else "Enable",
                            testTag = if (hasUsageAccess) "refresh_usage_button" else "enable_usage_access_button",
                            onAction = {
                                if (hasUsageAccess) onRefreshUsage()
                                else UsageStatsHelper.openUsageAccessSettings(context)
                            },
                        )

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            GuardPermissionRow(
                                title = "3. Background Notification",
                                subtitle = if (notificationsGranted) "Shows active LockIn guard status"
                                else "Needed to keep LockIn running when cleared",
                                granted = notificationsGranted,
                                actionLabel = "Allow",
                                testTag = "enable_notifications_button",
                                onAction = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            )
                        }

                        GuardPermissionRow(
                            title = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "4. Unrestricted Battery" else "3. Unrestricted Battery",
                            subtitle = if (ignoringBattery) "Protected from background killing"
                            else "Recommended so OS doesn't stop LockIn",
                            granted = ignoringBattery,
                            actionLabel = "Set",
                            testTag = "enable_battery_button",
                            onAction = { BlockConfigStore.openBatteryOptimizationSettings(context) },
                        )
                    }
                }
            }

            // Action row: Add App + One-Tap Block Social & Games
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { showAddSheet = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("add_app_rule_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add App Rule")
                    }
                    OutlinedButton(
                        onClick = { onAddPopularPack(socialAndGamesPresets) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("block_social_games_button"),
                    ) {
                        Icon(Icons.Rounded.SportsEsports, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Social & Games")
                    }
                }
            }

            // Category Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("All", "Social", "Gaming", "Video", "Entertainment", "Messaging").forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) },
                            modifier = Modifier.testTag("filter_cat_${cat.lowercase()}"),
                        )
                    }
                }
            }

            if (filteredRules.isEmpty()) {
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
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp),
                            )
                            Text(
                                text = if (rules.isEmpty()) "Block Social Media & Games" else "No $selectedCategory apps tracked",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                text = "Tap 'Social & Games' to add Instagram, YouTube, TikTok, X, Reddit, Roblox, Clash Royale, Minecraft & more with automatic mode caps: Strict 0m · Moderate 15m · Flexible 30m.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(filteredRules, key = { it.id.ifBlank { it.packageName } }) { rule ->
                    val used = (liveUsageByPackage[rule.packageName]?.toLong() ?: rule.usedTodayMinutes)
                        .coerceAtLeast(0L)
                    AppRuleCard(
                        rule = rule,
                        usedMinutes = used,
                        activeMode = previewMode,
                        onToggle = { onToggleRule(rule.id, it) },
                        onEdit = { editingRule = rule },
                        onDelete = { onDeleteRule(rule.id) },
                    )
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showAddSheet) {
        AddAppRuleSheet(
            trackedPackages = trackedPackages,
            onDismiss = { showAddSheet = false },
            onSelectPreset = { preset ->
                onAddPreset(preset)
                showAddSheet = false
            },
            onCreateCustom = { name, pkg, cat, limit ->
                onSaveRule(null, name, pkg, cat, limit, true, true, true, true, 0)
                showAddSheet = false
            },
        )
    }

    editingRule?.let { rule ->
        EditAppRuleDialog(
            rule = rule,
            currentUsed = liveUsageByPackage[rule.packageName] ?: rule.usedTodayMinutes.toInt(),
            onDismiss = { editingRule = null },
            onSave = { limit, strict, moderate, flexible, used ->
                onSaveRule(
                    rule.id,
                    rule.appName,
                    rule.packageName,
                    rule.category,
                    limit,
                    rule.enabled,
                    strict,
                    moderate,
                    flexible,
                    used,
                )
                editingRule = null
            },
        )
    }
}

@Composable
private fun AppRuleCard(
    rule: AppBlockRule,
    usedMinutes: Long,
    activeMode: FocusMode,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val extras = LocalLockInColors.current
    val effectiveCap = rule.effectiveDailyCapFor(activeMode)
    val zeroAllowedStrict = rule.enabled && activeMode == FocusMode.STRICT && (rule.isSocialOrGame() || rule.blockInStrict)
    val overLimit = rule.enabled && (zeroAllowedStrict || usedMinutes >= effectiveCap)
    val ratio = when {
        zeroAllowedStrict -> 1f
        effectiveCap <= 0L -> 1f
        else -> (usedMinutes.toFloat() / effectiveCap.toFloat()).coerceIn(0f, 1f)
    }
    val modeAccent = modeAccentColor(activeMode)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                when {
                    zeroAllowedStrict -> extras.strictAccent.copy(alpha = 0.65f)
                    overLimit -> extras.streakAmber.copy(alpha = 0.55f)
                    else -> MaterialTheme.colorScheme.outlineVariant
                },
                RoundedCornerShape(18.dp),
            ),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            when {
                                zeroAllowedStrict -> extras.strictContainer
                                rule.enabled -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surfaceContainerHighest
                            }
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (zeroAllowedStrict) {
                        Icon(
                            Icons.Rounded.Block,
                            contentDescription = "Blocked in Strict Mode",
                            tint = extras.strictAccent,
                            modifier = Modifier.size(20.dp),
                        )
                    } else if (rule.category.equals("Gaming", ignoreCase = true)) {
                        Icon(
                            Icons.Rounded.SportsEsports,
                            contentDescription = "Gaming app",
                            tint = if (rule.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Text(
                            text = rule.appName.take(1).uppercase(),
                            style = MaterialTheme.typography.titleLarge,
                            color = if (rule.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(rule.appName, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        if (zeroAllowedStrict) {
                            Surface(shape = CircleShape, color = extras.strictContainer) {
                                Text(
                                    text = "0m ALLOWED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.strictAccent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        } else if (overLimit) {
                            Surface(shape = CircleShape, color = extras.streakContainer) {
                                Text(
                                    text = "LIMIT HIT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.streakAmber,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = when {
                            !rule.enabled -> "${rule.effectiveCategory()} · Paused"
                            zeroAllowedStrict -> "${rule.effectiveCategory()} · Blocked completely in Strict Mode"
                            else -> "${rule.effectiveCategory()} · ${usedMinutes}m / ${effectiveCap}m (${activeMode.displayName} cap)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            zeroAllowedStrict -> extras.strictAccent
                            overLimit -> extras.streakAmber
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                Switch(
                    checked = rule.enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("toggle_rule_${rule.appName.lowercase().replace(" ", "_")}"),
                )
            }

            LinearProgressIndicator(
                progress = { ratio },
                color = when {
                    !rule.enabled -> MaterialTheme.colorScheme.outline
                    zeroAllowedStrict -> extras.strictAccent
                    overLimit -> extras.streakAmber
                    ratio >= 0.8f -> extras.streakAmber
                    else -> modeAccent
                },
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ModeCapPill("Strict 0m", extras.strictAccent, extras.strictContainer)
                    ModeCapPill("Mod ≤15m", extras.moderateAccent, extras.moderateContainer)
                    ModeCapPill("Flex ≤30m", extras.flexibleAccent, extras.flexibleContainer)
                }
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = "Edit ${rule.appName} limit",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete ${rule.appName} rule",
                            tint = extras.strictAccent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeCapPill(label: String, fg: androidx.compose.ui.graphics.Color, bg: androidx.compose.ui.graphics.Color) {
    Surface(shape = RoundedCornerShape(6.dp), color = bg) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddAppRuleSheet(
    trackedPackages: Set<String>,
    onDismiss: () -> Unit,
    onSelectPreset: (PresetDistractingApp) -> Unit,
    onCreateCustom: (name: String, pkg: String, category: String, limit: Int) -> Unit,
) {
    var customName by remember { mutableStateOf("") }
    var customPkg by remember { mutableStateOf("") }
    var customCat by remember { mutableStateOf("Social") }
    var customLimit by remember { mutableFloatStateOf(15f) }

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
            Text("Add Social, Game or Distracting App", style = MaterialTheme.typography.headlineMedium)

            Text(
                "SOCIAL MEDIA & GAMES",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LockInCatalog.distractingApps.chunked(2).forEach { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { preset ->
                            val already = preset.packageName in trackedPackages
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (already) MaterialTheme.colorScheme.surfaceContainerHighest
                                else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                    .clickable(enabled = !already) { onSelectPreset(preset) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(preset.appName, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                        Text(
                                            if (already) "Added" else "${preset.category} · 0/15/30m",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (!already) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            Text(
                "OR ADD CUSTOM APP",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = customName,
                onValueChange = { if (it.length <= 40) customName = it },
                label = { Text("App name (e.g. PUBG Mobile)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = customPkg,
                onValueChange = { if (it.length <= 120) customPkg = it },
                label = { Text("Package (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LockInCatalog.categories.forEach { cat ->
                    FilterChip(
                        selected = customCat == cat,
                        onClick = { customCat = cat },
                        label = { Text(cat) },
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Base limit (capped by mode)", style = MaterialTheme.typography.titleSmall)
                Text("${customLimit.toInt()}m", color = MaterialTheme.colorScheme.primary)
            }
            Slider(value = customLimit, onValueChange = { customLimit = it }, valueRange = 5f..30f, steps = 4)
            Button(
                onClick = {
                    val pkg = customPkg.trim().ifBlank {
                        "custom.${customName.trim().lowercase().replace(Regex("[^a-z0-9]"), "_")}"
                    }
                    onCreateCustom(customName.trim(), pkg, customCat, customLimit.toInt())
                },
                enabled = customName.trim().isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Text("Add Custom Rule")
            }
        }
    }
}

@Composable
private fun EditAppRuleDialog(
    rule: AppBlockRule,
    currentUsed: Int,
    onDismiss: () -> Unit,
    onSave: (limit: Int, strict: Boolean, moderate: Boolean, flexible: Boolean, used: Int) -> Unit,
) {
    var limit by remember { mutableFloatStateOf(rule.dailyLimitMinutes.toFloat().coerceIn(5f, 30f)) }
    var strict by remember { mutableStateOf(if (rule.isSocialOrGame()) true else rule.blockInStrict) }
    var moderate by remember { mutableStateOf(rule.blockInModerate) }
    var flexible by remember { mutableStateOf(rule.blockInFlexible) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit ${rule.appName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Mode policy enforced automatically: Strict = 0m allowed, Moderate ≤ 15m/day, Flexible ≤ 30m/day.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Custom daily cap", style = MaterialTheme.typography.titleSmall)
                    Text("${limit.toInt()} min", color = MaterialTheme.colorScheme.primary)
                }
                Slider(value = limit, onValueChange = { limit = it }, valueRange = 5f..30f, steps = 4)
                Text("Active modes", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = strict, onClick = { if (!rule.isSocialOrGame()) strict = !strict }, label = { Text("Strict 0m") })
                    FilterChip(selected = moderate, onClick = { moderate = !moderate }, label = { Text("Mod 15m") })
                    FilterChip(selected = flexible, onClick = { flexible = !flexible }, label = { Text("Flex 30m") })
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(limit.toInt(), if (rule.isSocialOrGame()) true else strict, moderate, flexible, currentUsed) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun GuardPermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    testTag: String,
    onAction: () -> Unit,
) {
    val extras = LocalLockInColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (granted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.surfaceContainerHighest
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.LockOpen,
            contentDescription = null,
            tint = if (granted) MaterialTheme.colorScheme.primary else extras.moderateAccent,
            modifier = Modifier.size(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (granted && actionLabel == "Refresh") {
            IconButton(onClick = onAction, modifier = Modifier.testTag(testTag)) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh app usage")
            }
        } else if (granted) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)) {
                Text(
                    text = "ACTIVE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        } else {
            FilledTonalButton(
                onClick = onAction,
                modifier = Modifier.testTag(testTag),
            ) {
                Text(actionLabel, maxLines = 1)
            }
        }
    }
}
