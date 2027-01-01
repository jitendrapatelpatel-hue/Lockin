package com.example.ui

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.FocusAudioPlayer
import com.example.blocking.AppBlockerService
import com.example.blocking.BlockConfigStore
import com.example.blocking.PersistedTimerSnapshot
import com.example.data.AmbientSound
import com.example.data.AppBlockRule
import com.example.data.AppThemePreset
import com.example.data.ChallengeMember
import com.example.data.ChallengeProgress
import com.example.data.ChallengeTargetType
import com.example.data.ChallengeTemplate
import com.example.data.DailyStudyActivity
import com.example.data.DateKeys
import com.example.data.FocusMode
import com.example.data.FocusSession
import com.example.data.FriendEntry
import com.example.data.LeaderboardEntry
import com.example.data.LockInRepository
import com.example.data.PresetDistractingApp
import com.example.data.StudyAnalyticsStore
import com.example.data.TimerKind
import com.example.data.UsageStatsHelper
import com.example.data.UserProfile
import com.example.data.WeeklyChallenge
import com.example.widget.LockInWidgetProvider
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class TimerState(
    val timerKind: TimerKind = TimerKind.COUNTDOWN,
    val plannedMinutes: Int = 50,
    val totalSeconds: Int = 50 * 60,
    val remainingSeconds: Int = 50 * 60,
    val elapsedStopwatchSeconds: Int = 0,
    val subject: String = "Deep Study",
    val mode: FocusMode = FocusMode.STRICT,
    val running: Boolean = false,
    val paused: Boolean = false,
    val breakUsedThisSession: Boolean = false,
    val breakRemainingSeconds: Int = 0,
    val isBreakPhase: Boolean = false,
    val flexibleNudgeShown: Boolean = false,
    val completedBannerXp: Long? = null,
    val roundsTarget: Int = 1,
    val currentRound: Int = 1,
    val breakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
) {
    val activeSession: Boolean get() = running || paused
    val progress: Float
        get() = when (timerKind) {
            TimerKind.STOPWATCH -> ((elapsedStopwatchSeconds % 3600) / 3600f).coerceIn(0f, 1f)
            else -> if (totalSeconds <= 0) 0f
            else (1f - remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
        }
    val elapsedMinutes: Int
        get() = when (timerKind) {
            TimerKind.STOPWATCH -> elapsedStopwatchSeconds / 60
            else -> ((totalSeconds - remainingSeconds) / 60).coerceAtLeast(0)
        }
}

class LockInViewModel(
    private val repository: LockInRepository,
    val currentUserId: String,
    private val initialDisplayName: String,
    private val appContext: Context? = null,
) : ViewModel() {

    private val _timer = MutableStateFlow(TimerState())
    val timer: StateFlow<TimerState> = _timer.asStateFlow()

    private val _themePreset = MutableStateFlow(
        appContext?.let { ctx ->
            val saved = BlockConfigStore.getThemePresetName(ctx)
            AppThemePreset.entries.firstOrNull { it.name == saved } ?: AppThemePreset.OBSIDIAN
        } ?: AppThemePreset.OBSIDIAN
    )
    val themePreset: StateFlow<AppThemePreset> = _themePreset.asStateFlow()

    val darkTheme: StateFlow<Boolean> = _themePreset
        .map { it.isDark }
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    private val _ambientSound = MutableStateFlow(AmbientSound.OFF)
    val ambientSound: StateFlow<AmbientSound> = _ambientSound.asStateFlow()

    private val _audioVolume = MutableStateFlow(FocusAudioPlayer.getVolume())
    val audioVolume: StateFlow<Float> = _audioVolume.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _hasUsageAccess = MutableStateFlow(false)
    val hasUsageAccess: StateFlow<Boolean> = _hasUsageAccess.asStateFlow()

    private val _liveUsageByPackage = MutableStateFlow<Map<String, Int>>(emptyMap())
    val liveUsageByPackage: StateFlow<Map<String, Int>> = _liveUsageByPackage.asStateFlow()

    private val _studyActivity = MutableStateFlow(DailyStudyActivity())
    val studyActivity: StateFlow<DailyStudyActivity> = _studyActivity.asStateFlow()

    private var timerJob: Job? = null
    private var breakJob: Job? = null
    private var targetEndEpochMs: Long = 0L
    private var stopwatchStartEpochMs: Long = 0L
    private var activeSessionToken: String = ""
    private var lastAnalyticsFlushMs: Long = 0L

    private fun <T> Flow<T>.toUiState(tag: String, fallback: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "$tag error", rootError)
                emit(UiState.Error(rootError.message ?: fallback))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeProfile(currentUserId).toUiState("profile", "Failed to load profile")

    val sessionsState: StateFlow<UiState<List<FocusSession>>> =
        repository.observeSessions(currentUserId).toUiState("sessions", "Failed to load focus sessions")

    val appRulesState: StateFlow<UiState<List<AppBlockRule>>> =
        repository.observeAppRules(currentUserId).toUiState("appRules", "Failed to load app rules")

    val leaderboardState: StateFlow<UiState<List<LeaderboardEntry>>> =
        repository.observeLeaderboard(currentUserId).toUiState("leaderboard", "Failed to load leaderboard")

    val friendsState: StateFlow<UiState<List<FriendEntry>>> =
        repository.observeFriends(currentUserId).toUiState("friends", "Failed to load friends")

    val challengesState: StateFlow<UiState<List<WeeklyChallenge>>> =
        repository.observeChallenges(currentUserId).toUiState("challenges", "Failed to load challenges")

    val challengeProgressState: StateFlow<UiState<List<ChallengeProgress>>> =
        repository.observeChallengeProgress(currentUserId).toUiState("progress", "Failed to load challenge progress")

    private val _selectedChallengeMembers = MutableStateFlow<List<ChallengeMember>>(emptyList())
    val selectedChallengeMembers: StateFlow<List<ChallengeMember>> = _selectedChallengeMembers.asStateFlow()

    private var membersJob: Job? = null

    fun loadChallengeMembers(challengeId: String) {
        membersJob?.cancel()
        _selectedChallengeMembers.value = emptyList()
        membersJob = viewModelScope.launch {
            repository.observeChallengeMembers(currentUserId, challengeId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "challengeMembers error", firestoreError ?: error)
                }
                .collect { members -> _selectedChallengeMembers.value = members }
        }
    }

    fun clearSelectedChallengeMembers() {
        membersJob?.cancel()
        _selectedChallengeMembers.value = emptyList()
    }

    init {
        refreshStudyActivity()
        viewModelScope.launch {
            repository.ensureProfileInitialized(initialDisplayName)
                .onFailure { _toastMessage.value = "Sync note: ${it.localizedMessage}" }
        }
    }

    fun refreshStudyActivity(rules: List<AppBlockRule> = (appRulesState.value as? UiState.Success)?.data.orEmpty()) {
        val ctx = appContext ?: return
        val pkgs = rules.map { it.packageName }
        _studyActivity.value = StudyAnalyticsStore.loadSnapshot(ctx, pkgs)
    }

    private fun flushCurrentStudyProgress(snap: TimerState = _timer.value, force: Boolean = false) {
        val ctx = appContext ?: return
        if (snap.isBreakPhase || activeSessionToken.isBlank()) return
        val elapsedSec = when (snap.timerKind) {
            TimerKind.STOPWATCH -> snap.elapsedStopwatchSeconds
            else -> (snap.totalSeconds - snap.remainingSeconds).coerceAtLeast(0)
        }
        if (elapsedSec <= 0) return
        val now = System.currentTimeMillis()
        if (!force && now - lastAnalyticsFlushMs < 4_000L) return
        lastAnalyticsFlushMs = now
        StudyAnalyticsStore.flushSessionProgress(
            context = ctx,
            sessionToken = activeSessionToken,
            elapsedSeconds = elapsedSec,
            subject = snap.subject,
            mode = snap.mode,
        )
        refreshStudyActivity()
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun clearCompletedBanner() {
        _timer.update { it.copy(completedBannerXp = null) }
    }

    fun toggleDarkTheme() {
        val next = if (_themePreset.value.isDark) AppThemePreset.LIGHT else AppThemePreset.OBSIDIAN
        selectThemePreset(next)
    }

    fun selectThemePreset(preset: AppThemePreset) {
        _themePreset.value = preset
        appContext?.let { BlockConfigStore.setThemePresetName(it, preset.name) }
    }

    fun selectAmbientSound(sound: AmbientSound) {
        _ambientSound.value = sound
        FocusAudioPlayer.play(sound)
    }

    fun setAudioVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _audioVolume.value = clamped
        FocusAudioPlayer.setVolume(clamped)
    }

    // --- UsageStats Refresh ---

    fun refreshUsageStats(context: Context, rules: List<AppBlockRule>) {
        val granted = UsageStatsHelper.hasUsageStatsPermission(context)
        _hasUsageAccess.value = granted
        refreshStudyActivity(rules)
        if (!granted) return
        viewModelScope.launch {
            val packages = rules.map { it.packageName }
            val stats = UsageStatsHelper.queryTodayUsageMinutes(context, packages)
            _liveUsageByPackage.value = stats
            refreshStudyActivity(rules)
            // Persist fresh usage onto matching rules when values changed
            for (rule in rules) {
                val realMin = stats[rule.packageName] ?: continue
                if (realMin.toLong() != rule.usedTodayMinutes) {
                    repository.syncUsageMinutesForRule(rule.id, realMin)
                }
            }
        }
    }

    // --- Timer & Blocking Modes ---

    fun selectTimerKind(kind: TimerKind) {
        if (_timer.value.activeSession) {
            _toastMessage.value = "End or complete the active session before switching timer type."
            return
        }
        val defaultMin = when (kind) {
            TimerKind.POMODORO -> 25
            TimerKind.COUNTDOWN -> 50
            TimerKind.STOPWATCH -> 0
        }
        val defaultRounds = if (kind == TimerKind.POMODORO) 4 else 1
        _timer.update {
            it.copy(
                timerKind = kind,
                plannedMinutes = if (kind == TimerKind.STOPWATCH) 5 else defaultMin,
                totalSeconds = defaultMin * 60,
                remainingSeconds = defaultMin * 60,
                elapsedStopwatchSeconds = 0,
                roundsTarget = defaultRounds,
                currentRound = 1,
                isBreakPhase = false,
                completedBannerXp = null,
            )
        }
    }

    fun selectMode(mode: FocusMode) {
        if (_timer.value.activeSession) {
            _toastMessage.value = "Finish the active session before switching blocking mode."
            return
        }
        _timer.update { it.copy(mode = mode) }
    }

    fun selectPreset(minutes: Int) {
        if (_timer.value.activeSession) return
        val safe = minutes.coerceIn(5, 240)
        _timer.update {
            it.copy(
                plannedMinutes = safe,
                totalSeconds = safe * 60,
                remainingSeconds = safe * 60,
                completedBannerXp = null,
            )
        }
    }

    fun configureCustomTimer(
        minutes: Int,
        subject: String,
        rounds: Int,
        breakMinutes: Int,
        longBreakMinutes: Int = 15,
    ) {
        if (_timer.value.activeSession) return
        val safeMin = minutes.coerceIn(5, 180)
        _timer.update {
            it.copy(
                plannedMinutes = safeMin,
                totalSeconds = safeMin * 60,
                remainingSeconds = safeMin * 60,
                subject = subject.trim().ifBlank { "Deep Study" }.take(40),
                roundsTarget = rounds.coerceIn(1, 8),
                currentRound = 1,
                breakMinutes = breakMinutes.coerceIn(1, 30),
                longBreakMinutes = longBreakMinutes.coerceIn(5, 45),
                isBreakPhase = false,
                completedBannerXp = null,
            )
        }
    }

    fun launchScheduledSession(minutes: Int, subject: String, mode: FocusMode) {
        if (_timer.value.activeSession) {
            _toastMessage.value = "A session is already active."
            return
        }
        _timer.update {
            it.copy(
                timerKind = TimerKind.COUNTDOWN,
                plannedMinutes = minutes.coerceIn(5, 240),
                totalSeconds = minutes.coerceIn(5, 240) * 60,
                remainingSeconds = minutes.coerceIn(5, 240) * 60,
                subject = subject.take(40),
                mode = mode,
                roundsTarget = 1,
                currentRound = 1,
                isBreakPhase = false,
                completedBannerXp = null,
            )
        }
        startTimer()
    }

    fun selectSubject(subject: String) {
        _timer.update { it.copy(subject = subject.take(40)) }
    }

    private fun persistTimerState(snap: TimerState) {
        val ctx = appContext ?: return
        BlockConfigStore.saveTimerSnapshot(
            ctx,
            PersistedTimerSnapshot(
                running = snap.running,
                paused = snap.paused,
                timerKind = snap.timerKind,
                plannedMinutes = snap.plannedMinutes,
                subject = snap.subject,
                mode = snap.mode,
                targetEndEpochMs = targetEndEpochMs,
                startEpochMs = stopwatchStartEpochMs,
                remainingSeconds = snap.remainingSeconds,
                elapsedStopwatchSeconds = snap.elapsedStopwatchSeconds,
                roundsTarget = snap.roundsTarget,
                currentRound = snap.currentRound,
                breakMinutes = snap.breakMinutes,
                longBreakMinutes = snap.longBreakMinutes,
                isBreakPhase = snap.isBreakPhase,
                sessionToken = activeSessionToken,
            )
        )
        LockInWidgetProvider.updateAllWidgets(ctx)
        if (snap.running || BlockConfigStore.isProtectionEnabled(ctx)) {
            AppBlockerService.start(ctx)
        }
    }

    fun syncTimerFromBackground() {
        val ctx = appContext ?: return
        val saved = BlockConfigStore.loadTimerSnapshot(ctx) ?: return
        val now = System.currentTimeMillis()

        // 1. Timer genuinely finished in background while app was closed/cleared from Recents!
        if (saved.pendingCompletion && saved.pendingCompletedMinutes > 0) {
            if (saved.sessionToken.isNotBlank()) {
                StudyAnalyticsStore.flushSessionProgress(
                    context = ctx,
                    sessionToken = saved.sessionToken,
                    elapsedSeconds = saved.pendingCompletedMinutes * 60,
                    subject = saved.pendingSubject,
                    mode = saved.pendingMode,
                )
            }
            BlockConfigStore.clearPendingTimerCompletion(ctx)
            awardCompletedSession(
                subject = saved.pendingSubject,
                mode = saved.pendingMode,
                plannedMinutes = saved.pendingCompletedMinutes,
                actualMinutes = saved.pendingCompletedMinutes,
            )
            refreshStudyActivity()
            return
        }

        if (saved.sessionToken.isNotBlank()) {
            activeSessionToken = saved.sessionToken
        }
        refreshStudyActivity()
        if (!saved.running && !saved.paused) return

        // 2. Active countdown/pomodoro that elapsed past targetEndEpochMs while closed
        if (saved.running && saved.timerKind != TimerKind.STOPWATCH && saved.targetEndEpochMs in 1..now) {
            targetEndEpochMs = 0L
            BlockConfigStore.clearTimerSnapshot(ctx)
            if (saved.isBreakPhase) {
                val nextRound = if (saved.currentRound < saved.roundsTarget) saved.currentRound + 1 else 1
                _timer.update {
                    it.copy(
                        running = false,
                        paused = false,
                        isBreakPhase = false,
                        currentRound = nextRound,
                        remainingSeconds = saved.plannedMinutes * 60,
                        totalSeconds = saved.plannedMinutes * 60,
                    )
                }
                _toastMessage.value = "Break finished! Ready for round $nextRound."
            } else {
                awardCompletedSession(
                    subject = saved.subject,
                    mode = saved.mode,
                    plannedMinutes = saved.plannedMinutes,
                    actualMinutes = saved.plannedMinutes,
                )
            }
            return
        }

        // 3. Resume running/paused UI cleanly from persisted timestamps
        if (saved.running && timerJob?.isActive != true) {
            if (saved.timerKind == TimerKind.STOPWATCH) {
                stopwatchStartEpochMs = saved.startEpochMs
                val elapsed = ((now - saved.startEpochMs) / 1000L).toInt().coerceAtLeast(0)
                _timer.update {
                    it.copy(
                        timerKind = saved.timerKind,
                        plannedMinutes = saved.plannedMinutes,
                        subject = saved.subject,
                        mode = saved.mode,
                        running = true,
                        paused = false,
                        elapsedStopwatchSeconds = elapsed,
                        roundsTarget = saved.roundsTarget,
                        currentRound = saved.currentRound,
                        breakMinutes = saved.breakMinutes,
                        longBreakMinutes = saved.longBreakMinutes,
                        isBreakPhase = false,
                    )
                }
                launchStopwatchLoop()
            } else {
                targetEndEpochMs = saved.targetEndEpochMs
                val remSec = ((saved.targetEndEpochMs - now + 999L) / 1000L).toInt().coerceAtLeast(1)
                _timer.update {
                    it.copy(
                        timerKind = saved.timerKind,
                        plannedMinutes = saved.plannedMinutes,
                        totalSeconds = if (saved.isBreakPhase) saved.breakMinutes * 60 else saved.plannedMinutes * 60,
                        remainingSeconds = remSec,
                        subject = saved.subject,
                        mode = saved.mode,
                        running = true,
                        paused = false,
                        roundsTarget = saved.roundsTarget,
                        currentRound = saved.currentRound,
                        breakMinutes = saved.breakMinutes,
                        longBreakMinutes = saved.longBreakMinutes,
                        isBreakPhase = saved.isBreakPhase,
                    )
                }
                launchCountdownLoop()
            }
        }
    }

    fun startTimer() {
        val current = _timer.value
        if (current.running) return
        breakJob?.cancel()
        val now = System.currentTimeMillis()
        if (activeSessionToken.isBlank() || !current.paused) {
            activeSessionToken = "sess_${now}_${current.subject.hashCode()}"
        }
        if (current.timerKind == TimerKind.STOPWATCH) {
            stopwatchStartEpochMs = now - current.elapsedStopwatchSeconds * 1000L
            val next = current.copy(
                running = true,
                paused = false,
                completedBannerXp = null,
                flexibleNudgeShown = false,
            )
            _timer.value = next
            persistTimerState(next)
            launchStopwatchLoop()
            return
        }
        val secs = if (current.remainingSeconds > 0) current.remainingSeconds else current.plannedMinutes * 60
        targetEndEpochMs = now + secs * 1000L
        val next = current.copy(
            running = true,
            paused = false,
            remainingSeconds = secs,
            totalSeconds = if (current.totalSeconds < secs) secs else current.totalSeconds,
            breakRemainingSeconds = 0,
            completedBannerXp = null,
            flexibleNudgeShown = false,
        )
        _timer.value = next
        persistTimerState(next)
        launchCountdownLoop()
    }

    fun pauseOrBreakTimer() {
        val current = _timer.value
        if (!current.running) return
        when (current.mode) {
            FocusMode.STRICT -> {
                _toastMessage.value = "Strict Mode locks out pausing. Stay locked in!"
                return
            }
            FocusMode.MODERATE -> {
                if (current.breakUsedThisSession) {
                    _toastMessage.value = "Your 5-minute emergency break was already used."
                    return
                }
                flushCurrentStudyProgress(current, force = true)
                timerJob?.cancel()
                val breakSecs = current.mode.emergencyPauseMinutes * 60
                val next = current.copy(
                    running = false,
                    paused = true,
                    breakUsedThisSession = true,
                    breakRemainingSeconds = breakSecs,
                )
                _timer.value = next
                persistTimerState(next)
                breakJob?.cancel()
                breakJob = viewModelScope.launch {
                    var rem = breakSecs
                    while (rem > 0) {
                        delay(1000L)
                        rem -= 1
                        _timer.update { it.copy(breakRemainingSeconds = rem) }
                    }
                    startTimer()
                }
            }
            FocusMode.FLEXIBLE -> {
                flushCurrentStudyProgress(current, force = true)
                timerJob?.cancel()
                val next = current.copy(
                    running = false,
                    paused = true,
                    flexibleNudgeShown = true,
                )
                _timer.value = next
                persistTimerState(next)
            }
        }
    }

    private fun launchStopwatchLoop() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                val elapsed = ((System.currentTimeMillis() - stopwatchStartEpochMs) / 1000L).toInt().coerceAtLeast(0)
                _timer.update { it.copy(elapsedStopwatchSeconds = elapsed) }
                flushCurrentStudyProgress(_timer.value)
                delay(250L)
            }
        }
    }

    private fun launchCountdownLoop() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                val remMs = targetEndEpochMs - System.currentTimeMillis()
                val remSecs = ((remMs + 999L) / 1000L).toInt().coerceAtLeast(0)
                _timer.update { it.copy(remainingSeconds = remSecs) }
                flushCurrentStudyProgress(_timer.value)
                if (remSecs <= 0) {
                    onCountdownReachedZero()
                    break
                }
                delay(250L)
            }
        }
    }

    private fun onCountdownReachedZero() {
        val snap = _timer.value
        targetEndEpochMs = 0L

        if (snap.isBreakPhase) {
            val nextRound = if (snap.currentRound < snap.roundsTarget) snap.currentRound + 1 else 1
            val next = snap.copy(
                running = false,
                paused = false,
                isBreakPhase = false,
                currentRound = nextRound,
                remainingSeconds = snap.plannedMinutes * 60,
                totalSeconds = snap.plannedMinutes * 60,
            )
            _timer.value = next
            appContext?.let { BlockConfigStore.clearTimerSnapshot(it) }
            _toastMessage.value = "Break finished! Ready for round $nextRound."
            return
        }

        // Real completed focus session -> flush final seconds & award full XP!
        flushCurrentStudyProgress(snap, force = true)
        activeSessionToken = ""
        awardCompletedSession(
            subject = snap.subject,
            mode = snap.mode,
            plannedMinutes = snap.plannedMinutes,
            actualMinutes = snap.plannedMinutes,
            startPomodoroBreak = snap.timerKind == TimerKind.POMODORO && snap.currentRound < snap.roundsTarget,
            completedSnap = snap,
        )
    }

    /**
     * Ends an active Countdown/Pomodoro early WITHOUT awarding XP so XP cannot be faked.
     */
    fun abandonSessionEarly() {
        val snap = _timer.value
        flushCurrentStudyProgress(snap, force = true)
        timerJob?.cancel()
        breakJob?.cancel()
        targetEndEpochMs = 0L
        stopwatchStartEpochMs = 0L
        activeSessionToken = ""
        _timer.update {
            it.copy(
                running = false,
                paused = false,
                isBreakPhase = false,
                breakUsedThisSession = false,
                breakRemainingSeconds = 0,
                remainingSeconds = snap.plannedMinutes * 60,
                totalSeconds = snap.plannedMinutes * 60,
                elapsedStopwatchSeconds = 0,
                completedBannerXp = null,
            )
        }
        appContext?.let {
            BlockConfigStore.clearTimerSnapshot(it)
            LockInWidgetProvider.updateAllWidgets(it)
        }
        refreshStudyActivity()
        _toastMessage.value = "Session stopped · Study time kept in Analytics (0 XP awarded)."
    }

    /**
     * Saves a Stopwatch session ONLY if at least 5 real minutes have elapsed.
     */
    fun stopStopwatchAndClaimIfEligible() {
        val snap = _timer.value
        flushCurrentStudyProgress(snap, force = true)
        timerJob?.cancel()
        val elapsedMin = snap.elapsedStopwatchSeconds / 60
        stopwatchStartEpochMs = 0L
        activeSessionToken = ""
        _timer.update {
            it.copy(
                running = false,
                paused = false,
                elapsedStopwatchSeconds = 0,
            )
        }
        appContext?.let {
            BlockConfigStore.clearTimerSnapshot(it)
            LockInWidgetProvider.updateAllWidgets(it)
        }
        refreshStudyActivity()
        if (elapsedMin < 5) {
            _toastMessage.value = "Study time saved to Analytics · Stopwatch needs 5m for XP."
            return
        }
        awardCompletedSession(
            subject = snap.subject,
            mode = snap.mode,
            plannedMinutes = elapsedMin,
            actualMinutes = elapsedMin,
        )
    }

    private fun awardCompletedSession(
        subject: String,
        mode: FocusMode,
        plannedMinutes: Int,
        actualMinutes: Int,
        startPomodoroBreak: Boolean = false,
        completedSnap: TimerState? = null,
    ) {
        val snap = completedSnap ?: _timer.value
        val profile = (profileState.value as? UiState.Success)?.data
        val progress = (challengeProgressState.value as? UiState.Success)?.data.orEmpty()

        if (startPomodoroBreak) {
            val isLong = snap.currentRound % 4 == 0
            val brkMin = if (isLong) snap.longBreakMinutes else snap.breakMinutes
            targetEndEpochMs = System.currentTimeMillis() + brkMin * 60_000L
            val next = snap.copy(
                running = true,
                paused = false,
                isBreakPhase = true,
                totalSeconds = brkMin * 60,
                remainingSeconds = brkMin * 60,
                breakUsedThisSession = false,
            )
            _timer.value = next
            persistTimerState(next)
            launchCountdownLoop()
        } else {
            _timer.update {
                it.copy(
                    running = false,
                    paused = false,
                    isBreakPhase = false,
                    breakUsedThisSession = false,
                    breakRemainingSeconds = 0,
                    remainingSeconds = it.plannedMinutes * 60,
                    totalSeconds = it.plannedMinutes * 60,
                    elapsedStopwatchSeconds = 0,
                    currentRound = 1,
                )
            }
            appContext?.let {
                BlockConfigStore.clearTimerSnapshot(it)
                LockInWidgetProvider.updateAllWidgets(it)
            }
        }

        viewModelScope.launch {
            repository.recordSession(
                subject = subject,
                mode = mode,
                plannedMinutes = plannedMinutes,
                actualMinutes = actualMinutes,
                completed = true,
                currentProfile = profile,
                activeChallengeProgress = progress,
            ).onSuccess { xp ->
                _timer.update { it.copy(completedBannerXp = xp) }
                _toastMessage.value = "Session complete! +$xp XP · Streak updated"
            }.onFailure {
                _toastMessage.value = it.localizedMessage ?: "Failed to save session."
            }
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
                .onSuccess { _toastMessage.value = "Session removed" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Couldn't delete session" }
        }
    }

    // --- Profile Preferences ---

    fun updatePreferences(displayName: String, dailyGoalMinutes: Int, preferredMode: FocusMode) {
        viewModelScope.launch {
            repository.updatePreferences(displayName, dailyGoalMinutes.toLong(), preferredMode)
                .onSuccess {
                    if (!_timer.value.activeSession) {
                        _timer.update { it.copy(mode = preferredMode) }
                    }
                    _toastMessage.value = "Settings saved"
                }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Failed to save settings" }
        }
    }

    // --- App Block Rules ---

    fun addPresetApp(preset: PresetDistractingApp) {
        val currentRules = (appRulesState.value as? UiState.Success)?.data.orEmpty()
        if (currentRules.any { it.packageName == preset.packageName }) {
            _toastMessage.value = "${preset.appName} is already tracked."
            return
        }
        val liveMin = _liveUsageByPackage.value[preset.packageName] ?: 0
        viewModelScope.launch {
            repository.upsertAppRule(
                ruleId = null,
                appName = preset.appName,
                packageName = preset.packageName,
                category = preset.category,
                dailyLimitMinutes = preset.defaultLimitMinutes,
                enabled = true,
                blockInStrict = true,
                blockInModerate = true,
                blockInFlexible = true,
                usedTodayMinutes = liveMin,
            ).onSuccess { _toastMessage.value = "${preset.appName} added to block list" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Failed to add app" }
        }
    }

    fun addPopularPack(presets: List<PresetDistractingApp>) {
        val existingPkgs = (appRulesState.value as? UiState.Success)?.data.orEmpty().map { it.packageName }.toSet()
        val toAdd = presets.filter { it.packageName !in existingPkgs }
        if (toAdd.isEmpty()) {
            _toastMessage.value = "All popular distractions are already tracked."
            return
        }
        viewModelScope.launch {
            var added = 0
            for (preset in toAdd) {
                val liveMin = _liveUsageByPackage.value[preset.packageName] ?: 0
                val res = repository.upsertAppRule(
                    ruleId = null,
                    appName = preset.appName,
                    packageName = preset.packageName,
                    category = preset.category,
                    dailyLimitMinutes = preset.defaultLimitMinutes,
                    enabled = true,
                    blockInStrict = true,
                    blockInModerate = true,
                    blockInFlexible = preset.category == "Social" || preset.category == "Video",
                    usedTodayMinutes = liveMin,
                )
                if (res.isSuccess) added++
            }
            _toastMessage.value = "Added $added distracting apps"
        }
    }

    fun saveAppRule(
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
    ) {
        viewModelScope.launch {
            repository.upsertAppRule(
                ruleId = ruleId,
                appName = appName,
                packageName = packageName,
                category = category,
                dailyLimitMinutes = dailyLimitMinutes,
                enabled = enabled,
                blockInStrict = blockInStrict,
                blockInModerate = blockInModerate,
                blockInFlexible = blockInFlexible,
                usedTodayMinutes = usedTodayMinutes,
            ).onSuccess { _toastMessage.value = if (ruleId == null) "$appName added" else "$appName updated" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Failed to save rule" }
        }
    }

    fun toggleAppRule(ruleId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleAppRule(ruleId, enabled)
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Couldn't update rule" }
        }
    }

    fun deleteAppRule(ruleId: String) {
        viewModelScope.launch {
            repository.deleteAppRule(ruleId)
                .onSuccess { _toastMessage.value = "App rule removed" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Couldn't remove rule" }
        }
    }

    // --- Social: Friends & Weekly Challenges ---

    fun addFriend(code: String) {
        viewModelScope.launch {
            repository.addFriendByCode(code)
                .onSuccess { name -> _toastMessage.value = "Added $name to your friends!" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Couldn't add friend" }
        }
    }

    fun removeFriend(friendUid: String) {
        viewModelScope.launch {
            repository.removeFriend(friendUid)
                .onSuccess { _toastMessage.value = "Friend removed" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Couldn't remove friend" }
        }
    }

    fun createChallengeFromTemplate(template: ChallengeTemplate) {
        val profile = (profileState.value as? UiState.Success)?.data
        viewModelScope.launch {
            repository.createChallenge(
                title = template.title,
                description = template.description,
                targetType = template.targetType,
                targetValue = template.targetValue,
                xpReward = template.xpReward,
                creatorDisplayName = profile?.displayName ?: initialDisplayName,
                initialStreak = profile?.currentStreakDays ?: 0L,
                initialWeeklyMinutes = profile?.weeklyMinutes ?: 0L,
                initialStrictSessions = profile?.strictSessions ?: 0L,
            ).onSuccess { _toastMessage.value = "Challenge launched: ${template.title}" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Couldn't create challenge" }
        }
    }

    fun createCustomChallenge(
        title: String,
        description: String,
        targetType: ChallengeTargetType,
        targetValue: Int,
        xpReward: Int,
    ) {
        val profile = (profileState.value as? UiState.Success)?.data
        viewModelScope.launch {
            repository.createChallenge(
                title = title,
                description = description,
                targetType = targetType,
                targetValue = targetValue,
                xpReward = xpReward,
                creatorDisplayName = profile?.displayName ?: initialDisplayName,
                initialStreak = profile?.currentStreakDays ?: 0L,
                initialWeeklyMinutes = profile?.weeklyMinutes ?: 0L,
                initialStrictSessions = profile?.strictSessions ?: 0L,
            ).onSuccess { _toastMessage.value = "Created challenge: $title" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Couldn't create challenge" }
        }
    }

    fun joinChallenge(challenge: WeeklyChallenge) {
        val profile = (profileState.value as? UiState.Success)?.data
        viewModelScope.launch {
            repository.joinChallenge(challenge, profile)
                .onSuccess { _toastMessage.value = "Joined ${challenge.title}" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Couldn't join challenge" }
        }
    }

    fun leaveChallenge(challengeId: String) {
        viewModelScope.launch {
            repository.leaveChallenge(challengeId)
                .onSuccess { _toastMessage.value = "Left challenge" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Couldn't leave challenge" }
        }
    }

    override fun onCleared() {
        flushCurrentStudyProgress(_timer.value, force = true)
        super.onCleared()
        timerJob?.cancel()
        breakJob?.cancel()
        membersJob?.cancel()
        FocusAudioPlayer.stop()
    }

    private companion object {
        const val TAG = "LockInVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
