package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AppThemePreset
import com.example.data.DateKeys
import com.example.data.FocusMode
import com.example.data.UserProfile
import com.example.data.formatDuration
import com.example.ui.theme.NumericFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSettingsSheet(
    userId: String,
    profile: UserProfile?,
    themePreset: AppThemePreset,
    onSelectTheme: (AppThemePreset) -> Unit,
    onSave: (displayName: String, dailyGoalMinutes: Int, preferredMode: FocusMode) -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
    onReplayIntro: (() -> Unit)? = null,
) {
    var displayName by remember { mutableStateOf(profile?.displayName ?: "Scholar") }
    var goal by remember { mutableFloatStateOf((profile?.dailyGoalMinutes ?: 120L).toFloat().coerceIn(15f, 480f)) }
    var mode by remember { mutableStateOf(FocusMode.fromRaw(profile?.preferredMode)) }
    val friendCode = remember(profile, userId) {
        profile?.friendCode?.ifBlank { DateKeys.deriveFriendCode(userId) } ?: DateKeys.deriveFriendCode(userId)
    }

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
            Text("Profile & Settings", style = MaterialTheme.typography.headlineMedium)

            Text(
                text = "Friend Code: $friendCode",
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = NumericFontFamily),
                color = MaterialTheme.colorScheme.primary,
            )

            OutlinedTextField(
                value = displayName,
                onValueChange = { if (it.length <= 40) displayName = it },
                label = { Text("Display Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Daily Focus Goal", style = MaterialTheme.typography.titleSmall)
                    Text(
                        formatDuration(goal.toLong()),
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = NumericFontFamily),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(value = goal, onValueChange = { goal = it }, valueRange = 15f..480f, steps = 30)
            }

            Text("Default Blocking Mode", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FocusMode.entries.forEach { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { mode = m },
                        label = { Text(m.displayName) },
                    )
                }
            }

            Text("App Theme", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppThemePreset.entries.forEach { preset ->
                    FilterChip(
                        selected = themePreset == preset,
                        onClick = { onSelectTheme(preset) },
                        label = { Text(preset.label, maxLines = 1) },
                        modifier = Modifier.testTag("theme_${preset.name.lowercase()}"),
                    )
                }
            }

            Button(
                onClick = {
                    onSave(displayName, goal.toInt(), mode)
                    onDismiss()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_settings_button"),
            ) {
                Text("Save Settings")
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (onReplayIntro != null) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onReplayIntro()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("replay_intro_button"),
                ) {
                    Text("Replay Intro & Study Quiz")
                }
            }

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onSignOut()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("sign_out_button"),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Sign Out")
            }
        }
    }
}
