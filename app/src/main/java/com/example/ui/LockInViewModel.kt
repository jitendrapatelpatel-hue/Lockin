package com.example.ui

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppBlockRule
import com.example.data.ChallengeMember
import com.example.data.ChallengeProgress
import com.example.data.ChallengeTargetType
import com.example.data.ChallengeTemplate
import com.example.data.DateKeys
import com.example.data.FocusMode
import com.example.data.FocusSession
import com.example.data.FriendEntry
import com.example.data.LeaderboardEntry
import com.example.data.LockInRepository
import com.example.data.PresetDistractingApp
import com.example.data.UsageStatsHelper
import com.example.data.UserProfile
import com.example.data.WeeklyChallenge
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
    val plannedMinutes: Int = 50,
    val totalSeconds: Int = 50 * 60,
    val remainingSeconds: Int = 50 * 60,
    val subject: String = "Deep Study",
    val mode: FocusMode = FocusMode.STRICT,
    val running: Boolean = false,
    val paused: Boolean = false,
    val breakUsedThisSession: Boolean = false,
    val breakRemainingSeconds: Int = 0,
    val flexibleNudgeShown: Boolean = false,
    val completedBannerXp: Long? = null,
    val roundsTarget: Int = 1,
    val currentRound: Int = 1,
    val breakMinutes: Int = 10,
) {
    val activeSession: Boolean get() = running || paused
    val progress: Float
        get() = if (totalSeconds <= 0) 0f
        else (1f - remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
    val elapsedMinutes: Int
        get() = ((totalSeconds - remainingSeconds) / 60).coerceAtLeast(1)
}

class LockInViewModel(
    private val repository: LockInRepository,
    val currentUserId: String,
    private val initialDisplayName: String,
) : ViewModel() {

    private val _timer = MutableStateFlow(TimerState())
    val timer: StateFlow<TimerState> = _timer.asStateFlow()

    private val _darkTheme = MutableStateFlow(true)
    val darkTheme: StateFlow<Boolean> = _darkTheme.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _hasUsageAccess = MutableStateFlow(false)
    val hasUsageAccess: StateFlow<Boolean> = _hasUsageAccess.asStateFlow()

    private val _liveUsageByPackage = MutableStateFlow<Map<String, Int>>(emptyMap())
    val liveUsageByPackage: StateFlow<Map<String, Int>> = _liveUsageByPackage.asStateFlow()

    private var timerJob: Job? = null
    private var breakJob: Job? = null
    private var targetEndRealtimeMs: Long = 0L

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
        viewModelScope.launch {
            repository.ensureProfileInitialized(initialDisplayName)
                .onFailure { _toastMessage.value = "Sync note: ${it.localizedMessage}" }
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun clearCompletedBanner() {
        _timer.update { it.copy(completedBannerXp = null) }
    }

    fun toggleDarkTheme() {
        _darkTheme.update { !it }
    }

    // --- UsageStats Refresh ---

    fun refreshUsageStats(context: Context, rules: List<AppBlockRule>) {
        val granted = UsageStatsHelper.hasUsageStatsPermission(context)
        _hasUsageAccess.value = granted
        if (!granted) return
        viewModelScope.launch {
            val packages = rules.map { it.packageName }
            val stats = UsageStatsHelper.queryTodayUsageMinutes(context, packages)
            _liveUsageByPackage.value = stats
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

    fun configureCustomTimer(minutes: Int, subject: String, rounds: Int, breakMinutes: Int) {
        if (_timer.value.activeSession) return
        val safeMin = minutes.coerceIn(5, 180)
        _timer.update {
            it.copy(
                plannedMinutes = safeMin,
                totalSeconds = safeMin * 60,
                remainingSeconds = safeMin * 60,
                subject = subject.trim().ifBlank { "Deep Study" }.take(40),
                roundsTarget = rounds.coerceIn(1, 6),
                currentRound = 1,
                breakMinutes = breakMinutes.coerceIn(5, 30),
                completedBannerXp = null,
            )
        }
    }

    fun selectSubject(subject: String) {
        _timer.update { it.copy(subject = subject.take(40)) }
    }

    fun startTimer() {
        val current = _timer.value
        if (current.running) return
        breakJob?.cancel()
        val secs = if (current.remainingSeconds > 0) current.remainingSeconds else current.plannedMinutes * 60
        targetEndRealtimeMs = SystemClock.elapsedRealtime() + secs * 1000L
        _timer.update {
            it.copy(
                running = true,
                paused = false,
                remainingSeconds = secs,
                breakRemainingSeconds = 0,
                completedBannerXp = null,
                flexibleNudgeShown = false,
            )
        }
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
                timerJob?.cancel()
                val breakSecs = current.mode.emergencyPauseMinutes * 60
                _timer.update {
                    it.copy(
                        running = false,
                        paused = true,
                        breakUsedThisSession = true,
                        breakRemainingSeconds = breakSecs,
                    )
                }
                breakJob?.cancel()
                breakJob = viewModelScope.launch {
                    var rem = breakSecs
                    while (rem > 0) {
                        delay(1000L)
                        rem -= 1
                        _timer.update { it.copy(breakRemainingSeconds = rem) }
                    }
                    // Auto-resume after emergency break ends
                    startTimer()
                }
            }
            FocusMode.FLEXIBLE -> {
                timerJob?.cancel()
                _timer.update {
                    it.copy(
                        running = false,
                        paused = true,
                        flexibleNudgeShown = true,
                    )
                }
            }
        }
    }

    private fun launchCountdownLoop() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                val remMs = targetEndRealtimeMs - SystemClock.elapsedRealtime()
                val remSecs = ((remMs + 999L) / 1000L).toInt().coerceAtLeast(0)
                _timer.update { it.copy(remainingSeconds = remSecs) }
                if (remSecs <= 0) {
                    finishSessionInternal(completed = true)
                    break
                }
                delay(250L)
            }
        }
    }

    fun completeNowOrEndEarly(completed: Boolean) {
        timerJob?.cancel()
        breakJob?.cancel()
        finishSessionInternal(completed = completed)
    }

    fun quickLogStudy(minutes: Int, subject: String, mode: FocusMode) {
        val profile = (profileState.value as? UiState.Success)?.data
        val progress = (challengeProgressState.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            repository.recordSession(
                subject = subject,
                mode = mode,
                plannedMinutes = minutes,
                actualMinutes = minutes,
                completed = true,
                currentProfile = profile,
                activeChallengeProgress = progress,
            ).onSuccess { xp ->
                _toastMessage.value = "Logged ${minutes}m of $subject (+$xp XP)"
            }.onFailure {
                _toastMessage.value = it.localizedMessage ?: "Couldn't save study session."
            }
        }
    }

    private fun finishSessionInternal(completed: Boolean) {
        val snap = _timer.value
        val actualMin = if (completed) snap.plannedMinutes else snap.elapsedMinutes
        val profile = (profileState.value as? UiState.Success)?.data
        val progress = (challengeProgressState.value as? UiState.Success)?.data.orEmpty()

        val nextRound = if (completed && snap.currentRound < snap.roundsTarget) snap.currentRound + 1 else 1
        _timer.update {
            it.copy(
                running = false,
                paused = false,
                breakUsedThisSession = false,
                breakRemainingSeconds = 0,
                remainingSeconds = snap.plannedMinutes * 60,
                totalSeconds = snap.plannedMinutes * 60,
                currentRound = nextRound,
            )
        }

        viewModelScope.launch {
            repository.recordSession(
                subject = snap.subject,
                mode = snap.mode,
                plannedMinutes = snap.plannedMinutes,
                actualMinutes = actualMin,
                completed = completed,
                currentProfile = profile,
                activeChallengeProgress = progress,
            ).onSuccess { xp ->
                _timer.update { it.copy(completedBannerXp = xp) }
                _toastMessage.value = if (completed) {
                    "Session complete! +$xp XP · Streak updated"
                } else {
                    "Saved ${actualMin}m progress (+$xp XP)"
                }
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
        super.onCleared()
        timerJob?.cancel()
        breakJob?.cancel()
        membersJob?.cancel()
    }

    private companion object {
        const val TAG = "LockInVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
