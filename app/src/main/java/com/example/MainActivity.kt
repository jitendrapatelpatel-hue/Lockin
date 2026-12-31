package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.blocking.AppBlockerService
import com.example.blocking.BlockConfigStore
import com.example.data.LockInRepository
import com.example.ui.LockInViewModel
import com.example.ui.UiState
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.components.ProfileSettingsSheet
import com.example.ui.components.StreakMiniBadge
import com.example.ui.screens.BlockScreen
import com.example.ui.screens.FocusScreen
import com.example.ui.screens.SocialScreen
import com.example.ui.screens.StatsScreen
import com.example.ui.theme.LockInTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

enum class LockInTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val title: String,
) {
    FOCUS("Focus", Icons.Rounded.Timer, Icons.Outlined.Timer, "LockIn"),
    BLOCK("Block", Icons.Rounded.Shield, Icons.Outlined.Shield, "App Blocker"),
    STATS("Stats", Icons.Rounded.BarChart, Icons.Outlined.BarChart, "Analytics & Streaks"),
    SOCIAL("Social", Icons.Rounded.EmojiEvents, Icons.Outlined.EmojiEvents, "Leaderboard"),
}

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (BlockConfigStore.isProtectionEnabled(this)) {
            AppBlockerService.start(this)
        }
        setContent {
            LockInRoot()
        }
    }
}

@Composable
fun LockInRoot(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        LockInTheme(darkTheme = true) {
            AuthScreen(onAuthSuccess = {})
        }
    } else {
        key(user.uid) {
            val vm: LockInViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        LockInViewModel(
                            repository = LockInRepository(db),
                            currentUserId = user.uid,
                            initialDisplayName = user.displayName ?: user.email?.substringBefore("@") ?: "Scholar",
                        )
                    }
                }
            )
            val darkTheme by vm.darkTheme.collectAsStateWithLifecycle()
            LockInTheme(darkTheme = darkTheme) {
                LockInMainShell(viewModel = vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockInMainShell(viewModel: LockInViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    var currentTab by rememberSaveable { mutableStateOf(LockInTab.FOCUS) }
    var showSettings by remember { mutableStateOf(false) }

    val timer by viewModel.timer.collectAsStateWithLifecycle()
    val darkTheme by viewModel.darkTheme.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val hasUsageAccess by viewModel.hasUsageAccess.collectAsStateWithLifecycle()
    val liveUsage by viewModel.liveUsageByPackage.collectAsStateWithLifecycle()

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val sessionsState by viewModel.sessionsState.collectAsStateWithLifecycle()
    val appRulesState by viewModel.appRulesState.collectAsStateWithLifecycle()
    val leaderboardState by viewModel.leaderboardState.collectAsStateWithLifecycle()
    val friendsState by viewModel.friendsState.collectAsStateWithLifecycle()
    val challengesState by viewModel.challengesState.collectAsStateWithLifecycle()
    val progressState by viewModel.challengeProgressState.collectAsStateWithLifecycle()
    val selectedChallengeMembers by viewModel.selectedChallengeMembers.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val sessions = (sessionsState as? UiState.Success)?.data.orEmpty()
    val appRules = (appRulesState as? UiState.Success)?.data.orEmpty()
    val leaderboard = (leaderboardState as? UiState.Success)?.data.orEmpty()
    val friends = (friendsState as? UiState.Success)?.data.orEmpty()
    val challenges = (challengesState as? UiState.Success)?.data.orEmpty()
    val challengeProgress = (progressState as? UiState.Success)?.data.orEmpty()

    var alwaysOnEnabled by remember { mutableStateOf(BlockConfigStore.isProtectionEnabled(context)) }
    var autoBlockSocialGames by remember { mutableStateOf(BlockConfigStore.isAutoBlockSocialGames(context)) }
    var accessibilityEnabled by remember { mutableStateOf(BlockConfigStore.isAccessibilityServiceEnabled(context)) }
    var ignoringBattery by remember { mutableStateOf(BlockConfigStore.isIgnoringBatteryOptimizations(context)) }

    // Keep local blocking store synchronized for background AccessibilityService + ForegroundService
    LaunchedEffect(appRules, timer.mode, timer.activeSession, timer.remainingSeconds) {
        BlockConfigStore.syncState(
            context = context,
            rules = appRules,
            mode = timer.mode,
            sessionActive = timer.activeSession,
            sessionRemainingSeconds = timer.remainingSeconds,
        )
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearToast()
    }

    // Re-check permissions and ensure Always-On Guard service stays alive on resume
    val lifecycleOwner = LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner, appRules) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshUsageStats(context, appRules)
                alwaysOnEnabled = BlockConfigStore.isProtectionEnabled(context)
                autoBlockSocialGames = BlockConfigStore.isAutoBlockSocialGames(context)
                accessibilityEnabled = BlockConfigStore.isAccessibilityServiceEnabled(context)
                ignoringBattery = BlockConfigStore.isIgnoringBatteryOptimizations(context)
                if (alwaysOnEnabled) {
                    AppBlockerService.start(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    LockInTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { currentTab = tab },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label,
                                )
                            },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    CenterAlignedTopAppBar(
                        title = {
                            Text(
                                text = currentTab.title,
                                style = MaterialTheme.typography.headlineMedium,
                            )
                        },
                        navigationIcon = {
                            StreakMiniBadge(
                                streakDays = profile?.currentStreakDays ?: 0L,
                                onClick = { currentTab = LockInTab.STATS },
                                modifier = Modifier
                                    .padding(start = 12.dp)
                                    .testTag("streak_badge_button"),
                            )
                        },
                        actions = {
                            IconButton(
                                onClick = { showSettings = true },
                                modifier = Modifier.testTag("open_settings_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = "Profile and settings",
                                )
                            }
                        },
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            titleContentColor = MaterialTheme.colorScheme.onBackground,
                        ),
                    )
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                        ) {
                            LockInTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    when (currentTab) {
                        LockInTab.FOCUS -> FocusScreen(
                            timer = timer,
                            profile = profile,
                            sessions = sessions,
                            appRules = appRules,
                            onSelectMode = viewModel::selectMode,
                            onSelectPreset = viewModel::selectPreset,
                            onSelectSubject = viewModel::selectSubject,
                            onConfigureCustom = viewModel::configureCustomTimer,
                            onStart = viewModel::startTimer,
                            onPauseOrBreak = viewModel::pauseOrBreakTimer,
                            onCompleteOrEnd = viewModel::completeNowOrEndEarly,
                            onQuickLog = viewModel::quickLogStudy,
                            onDismissBanner = viewModel::clearCompletedBanner,
                            onOpenBlocker = { currentTab = LockInTab.BLOCK },
                        )

                        LockInTab.BLOCK -> BlockScreen(
                            rules = appRules,
                            hasUsageAccess = hasUsageAccess,
                            liveUsageByPackage = liveUsage,
                            activeMode = timer.mode,
                            sessionActive = timer.activeSession,
                            alwaysOnEnabled = alwaysOnEnabled,
                            autoBlockSocialGames = autoBlockSocialGames,
                            accessibilityEnabled = accessibilityEnabled,
                            ignoringBattery = ignoringBattery,
                            onToggleAlwaysOn = { enabled ->
                                alwaysOnEnabled = enabled
                                BlockConfigStore.setProtectionEnabled(context, enabled)
                                if (enabled) AppBlockerService.start(context) else AppBlockerService.stop(context)
                            },
                            onToggleAutoBlockSocialGames = { enabled ->
                                autoBlockSocialGames = enabled
                                BlockConfigStore.setAutoBlockSocialGames(context, enabled)
                            },
                            onRefreshUsage = { viewModel.refreshUsageStats(context, appRules) },
                            onAddPreset = viewModel::addPresetApp,
                            onAddPopularPack = viewModel::addPopularPack,
                            onSaveRule = viewModel::saveAppRule,
                            onToggleRule = viewModel::toggleAppRule,
                            onDeleteRule = viewModel::deleteAppRule,
                        )

                        LockInTab.STATS -> StatsScreen(
                            profile = profile,
                            sessions = sessions,
                            onDeleteSession = viewModel::deleteSession,
                        )

                        LockInTab.SOCIAL -> SocialScreen(
                            currentUserId = viewModel.currentUserId,
                            profile = profile,
                            leaderboard = leaderboard,
                            friends = friends,
                            challenges = challenges,
                            challengeProgress = challengeProgress,
                            selectedChallengeMembers = selectedChallengeMembers,
                            onLoadChallengeMembers = viewModel::loadChallengeMembers,
                            onClearChallengeMembers = viewModel::clearSelectedChallengeMembers,
                            onAddFriend = viewModel::addFriend,
                            onRemoveFriend = viewModel::removeFriend,
                            onCreateFromTemplate = viewModel::createChallengeFromTemplate,
                            onCreateCustomChallenge = viewModel::createCustomChallenge,
                            onJoinChallenge = viewModel::joinChallenge,
                            onLeaveChallenge = viewModel::leaveChallenge,
                        )
                    }
                }
            }
        }
    }

    if (showSettings) {
        ProfileSettingsSheet(
            userId = viewModel.currentUserId,
            profile = profile,
            darkTheme = darkTheme,
            onToggleTheme = viewModel::toggleDarkTheme,
            onSave = viewModel::updatePreferences,
            onSignOut = {
                signOutUser(credentialManager = credentialManager, scope = scope)
            },
            onDismiss = { showSettings = false },
        )
    }
}
