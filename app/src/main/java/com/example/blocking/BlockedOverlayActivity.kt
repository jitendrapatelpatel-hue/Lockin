package com.example.blocking

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.MainActivity
import com.example.ui.theme.LocalLockInColors
import com.example.ui.theme.LockInTheme

class BlockedOverlayActivity : ComponentActivity() {

    companion object {
        const val EXTRA_APP_NAME = "extra_app_name"
        const val EXTRA_MODE_NAME = "extra_mode_name"
        const val EXTRA_REASON = "extra_reason"
        const val EXTRA_USED_MIN = "extra_used_min"
        const val EXTRA_CAP_MIN = "extra_cap_min"
        const val EXTRA_SESSION_ACTIVE = "extra_session_active"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        renderIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        renderIntent(intent)
    }

    private fun renderIntent(intent: Intent?) {
        val appName = intent?.getStringExtra(EXTRA_APP_NAME) ?: "This app"
        val modeName = intent?.getStringExtra(EXTRA_MODE_NAME) ?: "Strict"
        val reason = intent?.getStringExtra(EXTRA_REASON) ?: "Blocked by LockIn Always-On Guard."
        val usedMin = intent?.getIntExtra(EXTRA_USED_MIN, 0) ?: 0
        val capMin = intent?.getIntExtra(EXTRA_CAP_MIN, 0) ?: 0
        val sessionActive = intent?.getBooleanExtra(EXTRA_SESSION_ACTIVE, false) ?: false

        setContent {
            LockInTheme(darkTheme = true) {
                BackHandler { goHome() }
                BlockedShieldScreen(
                    appName = appName,
                    modeName = modeName,
                    reason = reason,
                    usedMin = usedMin,
                    capMin = capMin,
                    sessionActive = sessionActive,
                    onGoHome = ::goHome,
                    onOpenLockIn = ::openLockIn,
                )
            }
        }
    }

    private fun goHome() {
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(home)
        finish()
    }

    private fun openLockIn() {
        val appIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(appIntent)
        finish()
    }
}

@Composable
private fun BlockedShieldScreen(
    appName: String,
    modeName: String,
    reason: String,
    usedMin: Int,
    capMin: Int,
    sessionActive: Boolean,
    onGoHome: () -> Unit,
    onOpenLockIn: () -> Unit,
) {
    val extras = LocalLockInColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, extras.strictAccent.copy(alpha = 0.45f), RoundedCornerShape(28.dp))
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(extras.strictContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Block,
                    contentDescription = "App blocked",
                    tint = extras.strictAccent,
                    modifier = Modifier.size(38.dp),
                )
            }

            Surface(shape = CircleShape, color = extras.strictContainer) {
                Text(
                    text = if (sessionActive) "$modeName Mode · Session Active" else "$modeName Mode · Always-On Guard",
                    style = MaterialTheme.typography.labelMedium,
                    color = extras.strictAccent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }

            Text(
                text = "$appName is Blocked",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold,
            )

            Text(
                text = reason,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = if (capMin == 0) "0m allowed today" else "${usedMin}m / ${capMin}m used today",
                        style = MaterialTheme.typography.titleMedium,
                        color = extras.strictAccent,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Protect your focus streak and finish strong.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = onGoHome,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("blocked_go_home_button"),
            ) {
                Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text("Go Back Home")
            }

            OutlinedButton(
                onClick = onOpenLockIn,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("blocked_open_lockin_button"),
            ) {
                Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text("Open LockIn")
            }
        }
    }
}
