package com.example.ui.components

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.PresetDistractingApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstalledAppEntry(
    val packageName: String,
    val appName: String,
    val category: String,
    val icon: ImageBitmap?,
)

private fun Drawable.toSafeImageBitmap(sizePx: Int = 96): ImageBitmap? = runCatching {
    if (this is BitmapDrawable && bitmap != null && !bitmap.isRecycled) {
        return@runCatching Bitmap.createScaledBitmap(bitmap, sizePx, sizePx, true).asImageBitmap()
    }
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    setBounds(0, 0, canvas.width, canvas.height)
    draw(canvas)
    bmp.asImageBitmap()
}.getOrNull()

private fun guessCategory(pkg: String, label: String): String {
    val combined = "$pkg $label".lowercase()
    return when {
        listOf("game", "roblox", "clash", "pubg", "freefire", "cod", "minecraft", "ludo", "chess", "candy", "subway").any { it in combined } -> "Gaming"
        listOf("instagram", "tiktok", "facebook", "snapchat", "twitter", "reddit", "threads", "sharechat", "josh", "moj", "pinterest", "linkedin").any { it in combined } -> "Social"
        listOf("whatsapp", "telegram", "discord", "messenger", "signal", "viber").any { it in combined } -> "Messaging"
        listOf("netflix", "twitch", "prime", "hotstar", "spotify", "mxplayer", "disney", "video").any { it in combined } -> "Entertainment"
        else -> "Other"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InstalledAppsPickerSheet(
    alreadyTrackedPackages: Set<String>,
    onDismiss: () -> Unit,
    onAddSelected: (List<PresetDistractingApp>) -> Unit,
) {
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var apps by remember { mutableStateOf<List<InstalledAppEntry>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var selectedPackages by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
            val seen = mutableSetOf<String>()
            resolved.mapNotNull { ri ->
                val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                // Exclude lockd itself, YouTube (Shorts are blocked without blocking YouTube), and Settings
                if (pkg == context.packageName ||
                    pkg == "com.google.android.youtube" ||
                    pkg == "com.android.settings" ||
                    !seen.add(pkg)
                ) {
                    return@mapNotNull null
                }
                val label = runCatching { ri.loadLabel(pm).toString().trim() }.getOrDefault(pkg)
                    .ifBlank { pkg }
                val icon = runCatching { ri.loadIcon(pm).toSafeImageBitmap(84) }.getOrNull()
                InstalledAppEntry(
                    packageName = pkg,
                    appName = label,
                    category = guessCategory(pkg, label),
                    icon = icon,
                )
            }.sortedBy { it.appName.lowercase() }
        }
        apps = loaded
        loading = false
    }

    val filtered = remember(apps, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) apps
        else apps.filter { it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Select Apps from Phone", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Pick only the apps or games you want lockd to block.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close app picker")
                }
            }

            OutlinedTextField(
                value = search,
                onValueChange = { if (it.length <= 50) search = it },
                label = { Text("Search installed apps") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("installed_apps_search_input"),
            )

            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "No matching apps found on your device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(filtered, key = { it.packageName }) { entry ->
                        val alreadyAdded = entry.packageName in alreadyTrackedPackages
                        val checked = alreadyAdded || entry.packageName in selectedPackages
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (checked && !alreadyAdded) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    if (checked && !alreadyAdded) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(14.dp),
                                )
                                .clickable(enabled = !alreadyAdded) {
                                    selectedPackages = if (entry.packageName in selectedPackages) {
                                        selectedPackages - entry.packageName
                                    } else {
                                        selectedPackages + entry.packageName
                                    }
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                if (entry.icon != null) {
                                    Image(
                                        bitmap = entry.icon,
                                        contentDescription = entry.appName,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Apps, contentDescription = null, modifier = Modifier.size(20.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.appName, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                    Text(
                                        text = if (alreadyAdded) "Already blocked" else entry.category,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (alreadyAdded) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Checkbox(
                                    checked = checked,
                                    enabled = !alreadyAdded,
                                    onCheckedChange = { isChecked ->
                                        selectedPackages = if (isChecked) selectedPackages + entry.packageName
                                        else selectedPackages - entry.packageName
                                    },
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val chosen = apps.filter { it.packageName in selectedPackages }.map {
                        PresetDistractingApp(
                            id = it.packageName,
                            appName = it.appName,
                            packageName = it.packageName,
                            category = it.category,
                            defaultLimitMinutes = 30,
                        )
                    }
                    onAddSelected(chosen)
                    onDismiss()
                },
                enabled = selectedPackages.isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("confirm_selected_apps_button"),
            ) {
                Text(
                    if (selectedPackages.isEmpty()) "Select apps to block"
                    else "Block ${selectedPackages.size} Selected App(s)",
                )
            }
        }
    }
}
