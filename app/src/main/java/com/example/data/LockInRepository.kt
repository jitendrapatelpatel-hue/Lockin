package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.roundToLong

class LockInRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun <T> Flow<T>.guardErrors(path: String, userId: String, op: OperationType): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                handleFirestoreError(exceptionToLog, op, path)
            }
            throw error
        }

    // --- Profile & Bootstrap ---

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .guardErrors(path, userId, OperationType.GET)
        )
    }

    suspend fun ensureProfileInitialized(
        fallbackDisplayName: String,
    ): Result<Unit> {
        var activePath = "users"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            activePath = userRef.path
            val snap = userRef.get().await()
            val weekKey = DateKeys.currentWeekKey()
            val cleanName = fallbackDisplayName.trim().ifBlank { "Scholar" }.take(40)
            val friendCode = DateKeys.deriveFriendCode(uid)

            if (!snap.exists()) {
                val profilePayload = mapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "friendCode" to friendCode,
                    "dailyGoalMinutes" to 120L,
                    "preferredMode" to FocusMode.STRICT.name,
                    "currentStreakDays" to 0L,
                    "longestStreakDays" to 0L,
                    "lastStudyDate" to "",
                    "totalMinutes" to 0L,
                    "weeklyMinutes" to 0L,
                    "weeklySessions" to 0L,
                    "strictSessions" to 0L,
                    "xpPoints" to 0L,
                    "currentWeekKey" to weekKey,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                userRef.set(profilePayload).await()

                val lbRef = db.collection("leaderboard").document(uid)
                activePath = lbRef.path
                val lbPayload = mapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "friendCode" to friendCode,
                    "preferredMode" to FocusMode.STRICT.name,
                    "currentStreakDays" to 0L,
                    "longestStreakDays" to 0L,
                    "totalMinutes" to 0L,
                    "weeklyMinutes" to 0L,
                    "weeklySessions" to 0L,
                    "strictSessions" to 0L,
                    "xpPoints" to 0L,
                    "currentWeekKey" to weekKey,
                    "visible" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                lbRef.set(lbPayload).await()

                val fcRef = db.collection("friend_codes").document(friendCode)
                activePath = fcRef.path
                if (!fcRef.get().await().exists()) {
                    fcRef.set(
                        mapOf(
                            "userId" to uid,
                            "displayName" to cleanName,
                            "friendCode" to friendCode,
                            "createdAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            } else {
                // Roll over weekly counter automatically when entering a new ISO week
                val storedWeek = snap.getString("currentWeekKey") ?: ""
                if (storedWeek != weekKey) {
                    userRef.update(
                        mapOf(
                            "weeklyMinutes" to 0L,
                            "weeklySessions" to 0L,
                            "currentWeekKey" to weekKey,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                    val lbRef = db.collection("leaderboard").document(uid)
                    activePath = lbRef.path
                    if (lbRef.get().await().exists()) {
                        lbRef.update(
                            mapOf(
                                "weeklyMinutes" to 0L,
                                "weeklySessions" to 0L,
                                "currentWeekKey" to weekKey,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        ).await()
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, activePath)
            Result.failure(e)
        }
    }

    suspend fun updatePreferences(
        displayName: String,
        dailyGoalMinutes: Long,
        preferredMode: FocusMode,
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().ifBlank { "Scholar" }.take(40)
            val safeGoal = dailyGoalMinutes.coerceIn(10L, 720L)
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            userRef.update(
                mapOf(
                    "displayName" to cleanName,
                    "dailyGoalMinutes" to safeGoal,
                    "preferredMode" to preferredMode.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val lbRef = db.collection("leaderboard").document(uid)
            path = lbRef.path
            if (lbRef.get().await().exists()) {
                lbRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "preferredMode" to preferredMode.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            val code = DateKeys.deriveFriendCode(uid)
            val fcRef = db.collection("friend_codes").document(code)
            path = fcRef.path
            if (fcRef.get().await().exists()) {
                fcRef.update(mapOf("displayName" to cleanName)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Focus Sessions ---

    fun observeSessions(userId: String): Flow<List<FocusSession>> = flow {
        val path = "users/$userId/sessions"
        emitAll(
            db.collection("users").document(userId).collection("sessions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(FocusSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .guardErrors(path, userId, OperationType.LIST)
        )
    }

    suspend fun recordSession(
        subject: String,
        mode: FocusMode,
        plannedMinutes: Int,
        actualMinutes: Int,
        completed: Boolean,
        currentProfile: UserProfile?,
        activeChallengeProgress: List<ChallengeProgress>,
    ): Result<Long> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val safePlanned = plannedMinutes.coerceIn(1, 240).toLong()
            val safeActual = actualMinutes.coerceIn(1, 240).toLong()
            val cleanSubject = subject.trim().ifBlank { "Deep Study" }.take(40)
            val today = DateKeys.todayKey()
            val yesterday = DateKeys.yesterdayKey()
            val weekKey = DateKeys.currentWeekKey()
            val xp = (safeActual * mode.xpMultiplier * if (completed) 1.0f else 0.5f)
                .roundToLong()
                .coerceIn(0L, 1000L)

            val sessRef = db.collection("users").document(uid).collection("sessions").document()
            path = sessRef.path
            sessRef.set(
                mapOf(
                    "userId" to uid,
                    "subject" to cleanSubject,
                    "mode" to mode.name,
                    "plannedMinutes" to safePlanned,
                    "actualMinutes" to safeActual,
                    "completed" to completed,
                    "dateKey" to today,
                    "weekKey" to weekKey,
                    "xpEarned" to xp,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val prevStreak = currentProfile?.currentStreakDays ?: 0L
            val prevBest = currentProfile?.longestStreakDays ?: 0L
            val lastDate = currentProfile?.lastStudyDate ?: ""
            val newStreak = when (lastDate) {
                today -> prevStreak.coerceAtLeast(1L)
                yesterday -> prevStreak + 1L
                else -> 1L
            }
            val newBest = maxOf(prevBest, newStreak)
            val sameWeek = currentProfile?.currentWeekKey == weekKey
            val newWeeklyMin = (if (sameWeek) currentProfile?.weeklyMinutes ?: 0L else 0L) + safeActual
            val newWeeklySess = (if (sameWeek) currentProfile?.weeklySessions ?: 0L else 0L) + 1L
            val newTotalMin = (currentProfile?.totalMinutes ?: 0L) + safeActual
            val newStrict = (currentProfile?.strictSessions ?: 0L) +
                if (mode == FocusMode.STRICT && completed) 1L else 0L
            var newXp = (currentProfile?.xpPoints ?: 0L) + xp

            // Advance any joined weekly challenges
            for (prog in activeChallengeProgress) {
                if (prog.completed) continue
                val targetType = ChallengeTargetType.fromRaw(prog.targetType)
                val updatedVal = when (targetType) {
                    ChallengeTargetType.MINUTES -> prog.currentValue + safeActual
                    ChallengeTargetType.STREAK_DAYS -> newStreak
                    ChallengeTargetType.STRICT_SESSIONS ->
                        prog.currentValue + if (mode == FocusMode.STRICT && completed) 1L else 0L
                }.coerceAtMost(10000L)
                val nowDone = updatedVal >= prog.targetValue
                if (nowDone) newXp += prog.xpReward

                val cpRef = db.collection("users").document(uid)
                    .collection("challenge_progress").document(prog.challengeId)
                path = cpRef.path
                cpRef.update(
                    mapOf(
                        "currentValue" to updatedVal,
                        "completed" to nowDone,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()

                val memberRef = db.collection("challenges").document(prog.challengeId)
                    .collection("members").document(uid)
                path = memberRef.path
                if (memberRef.get().await().exists()) {
                    memberRef.update(
                        mapOf(
                            "displayName" to (currentProfile?.displayName?.take(40) ?: "Scholar"),
                            "currentValue" to updatedVal,
                            "completed" to nowDone,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }

            val userRef = db.collection("users").document(uid)
            path = userRef.path
            val statsUpdate = mapOf(
                "currentStreakDays" to newStreak,
                "longestStreakDays" to newBest,
                "lastStudyDate" to today,
                "totalMinutes" to newTotalMin,
                "weeklyMinutes" to newWeeklyMin.coerceAtMost(10080L),
                "weeklySessions" to newWeeklySess.coerceAtMost(1000L),
                "strictSessions" to newStrict,
                "xpPoints" to newXp,
                "currentWeekKey" to weekKey,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            userRef.update(statsUpdate).await()

            val lbRef = db.collection("leaderboard").document(uid)
            path = lbRef.path
            if (lbRef.get().await().exists()) {
                lbRef.update(
                    mapOf(
                        "currentStreakDays" to newStreak,
                        "longestStreakDays" to newBest,
                        "totalMinutes" to newTotalMin,
                        "weeklyMinutes" to newWeeklyMin.coerceAtMost(10080L),
                        "weeklySessions" to newWeeklySess.coerceAtMost(1000L),
                        "strictSessions" to newStrict,
                        "xpPoints" to newXp,
                        "currentWeekKey" to weekKey,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(xp)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSession(sessionId: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            require(sessionId.isNotBlank())
            val ref = db.collection("users").document(uid).collection("sessions").document(sessionId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- App Block Rules ---

    fun observeAppRules(userId: String): Flow<List<AppBlockRule>> = flow {
        val path = "users/$userId/app_rules"
        emitAll(
            db.collection("users").document(userId).collection("app_rules")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppBlockRule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.appName.lowercase() }
                }
                .guardErrors(path, userId, OperationType.LIST)
        )
    }

    suspend fun upsertAppRule(
        ruleId: String?,
        appName: String,
        packageName: String,
        category: String,
        dailyLimitMinutes: Int,
        enabled: Boolean,
        blockInStrict: Boolean,
        blockInModerate: Boolean,
        blockInFlexible: Boolean,
        usedTodayMinutes: Int = 0,
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val cleanName = appName.trim().take(40)
            val cleanPkg = packageName.trim().take(120)
            val cleanCat = category.trim().ifBlank { "Social" }.take(30)
            require(cleanName.isNotEmpty() && cleanPkg.isNotEmpty()) { "App name and package required" }
            val safeLimit = dailyLimitMinutes.coerceIn(5, 360).toLong()
            val safeUsed = usedTodayMinutes.coerceIn(0, 1440).toLong()

            val col = db.collection("users").document(uid).collection("app_rules")
            val docRef = if (ruleId.isNullOrBlank()) col.document() else col.document(ruleId)
            path = docRef.path

            if (ruleId.isNullOrBlank()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "appName" to cleanName,
                        "packageName" to cleanPkg,
                        "category" to cleanCat,
                        "dailyLimitMinutes" to safeLimit,
                        "enabled" to enabled,
                        "blockInStrict" to blockInStrict,
                        "blockInModerate" to blockInModerate,
                        "blockInFlexible" to blockInFlexible,
                        "usedTodayMinutes" to safeUsed,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "appName" to cleanName,
                        "category" to cleanCat,
                        "dailyLimitMinutes" to safeLimit,
                        "enabled" to enabled,
                        "blockInStrict" to blockInStrict,
                        "blockInModerate" to blockInModerate,
                        "blockInFlexible" to blockInFlexible,
                        "usedTodayMinutes" to safeUsed,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleAppRule(ruleId: String, enabled: Boolean): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("app_rules").document(ruleId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun syncUsageMinutesForRule(ruleId: String, minutes: Int): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("app_rules").document(ruleId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "usedTodayMinutes" to minutes.coerceIn(0, 1440).toLong(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAppRule(ruleId: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("app_rules").document(ruleId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Friends & Leaderboard ---

    fun observeLeaderboard(userId: String): Flow<List<LeaderboardEntry>> = flow {
        val path = "leaderboard"
        emitAll(
            db.collection("leaderboard")
                .whereEqualTo("visible", true)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(LeaderboardEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareByDescending<LeaderboardEntry> { it.weeklyMinutes }.thenByDescending { it.xpPoints })
                }
                .guardErrors(path, userId, OperationType.LIST)
        )
    }

    fun observeFriends(userId: String): Flow<List<FriendEntry>> = flow {
        val path = "users/$userId/friends"
        emitAll(
            db.collection("users").document(userId).collection("friends")
                .snapshots()
                .map { snap ->
                    snap.toObjects(FriendEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .guardErrors(path, userId, OperationType.LIST)
        )
    }

    suspend fun addFriendByCode(rawCode: String): Result<String> {
        var path = "friend_codes"
        return try {
            val uid = requireUserId()
            val code = rawCode.trim().uppercase().filter { it.isLetterOrDigit() }
            if (code.length < 4 || code.length > 12) {
                return Result.failure(IllegalArgumentException("Friend code must be 4–12 letters or numbers."))
            }
            if (code == DateKeys.deriveFriendCode(uid)) {
                return Result.failure(IllegalArgumentException("That's your own friend code! Share it with a friend."))
            }
            val lookupRef = db.collection("friend_codes").document(code)
            path = lookupRef.path
            val snap = lookupRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalArgumentException("No LockIn account found with code $code."))
            }
            val friendUid = snap.getString("userId") ?: return Result.failure(IllegalStateException("Invalid friend record."))
            val friendName = snap.getString("displayName") ?: "Scholar"
            if (friendUid == uid) {
                return Result.failure(IllegalArgumentException("You can't add yourself as a friend."))
            }

            val friendRef = db.collection("users").document(uid).collection("friends").document(friendUid)
            path = friendRef.path
            friendRef.set(
                mapOf(
                    "userId" to uid,
                    "friendUid" to friendUid,
                    "friendName" to friendName.take(40),
                    "friendCode" to code,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(friendName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removeFriend(friendUid: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("friends").document(friendUid)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Weekly Challenges ---

    fun observeChallenges(userId: String): Flow<List<WeeklyChallenge>> = flow {
        val path = "challenges"
        emitAll(
            db.collection("challenges")
                .whereEqualTo("active", true)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(WeeklyChallenge::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.participantCount }
                }
                .guardErrors(path, userId, OperationType.LIST)
        )
    }

    fun observeChallengeProgress(userId: String): Flow<List<ChallengeProgress>> = flow {
        val path = "users/$userId/challenge_progress"
        emitAll(
            db.collection("users").document(userId).collection("challenge_progress")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChallengeProgress::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .guardErrors(path, userId, OperationType.LIST)
        )
    }

    fun observeChallengeMembers(userId: String, challengeId: String): Flow<List<ChallengeMember>> = flow {
        val path = "challenges/$challengeId/members"
        emitAll(
            db.collection("challenges").document(challengeId)
                .collection("members")
                .whereEqualTo("challengeId", challengeId)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChallengeMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.currentValue }
                }
                .guardErrors(path, userId, OperationType.LIST)
        )
    }

    suspend fun createChallenge(
        title: String,
        description: String,
        targetType: ChallengeTargetType,
        targetValue: Int,
        xpReward: Int,
        creatorDisplayName: String,
        initialStreak: Long,
        initialWeeklyMinutes: Long,
        initialStrictSessions: Long,
    ): Result<Unit> {
        var path = "challenges"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(60)
            require(cleanTitle.length >= 3) { "Challenge title must be at least 3 characters." }
            val cleanDesc = description.trim().take(160)
            val safeTarget = targetValue.coerceIn(1, 3000).toLong()
            val safeXp = xpReward.coerceIn(50, 2000).toLong()
            val weekKey = DateKeys.currentWeekKey()

            val chRef = db.collection("challenges").document()
            path = chRef.path
            chRef.set(
                mapOf(
                    "creatorId" to uid,
                    "title" to cleanTitle,
                    "description" to cleanDesc,
                    "weekKey" to weekKey,
                    "targetType" to targetType.name,
                    "targetValue" to safeTarget,
                    "xpReward" to safeXp,
                    "participantCount" to 1L,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val initialValue = when (targetType) {
                ChallengeTargetType.MINUTES -> initialWeeklyMinutes
                ChallengeTargetType.STREAK_DAYS -> initialStreak
                ChallengeTargetType.STRICT_SESSIONS -> 0L
            }.coerceIn(0L, 10000L)
            val progRef = db.collection("users").document(uid)
                .collection("challenge_progress").document(chRef.id)
            path = progRef.path
            progRef.set(
                mapOf(
                    "userId" to uid,
                    "challengeId" to chRef.id,
                    "title" to cleanTitle,
                    "weekKey" to weekKey,
                    "targetType" to targetType.name,
                    "targetValue" to safeTarget,
                    "currentValue" to initialValue,
                    "xpReward" to safeXp,
                    "completed" to (initialValue >= safeTarget),
                    "joinedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val memberRef = db.collection("challenges").document(chRef.id)
                .collection("members").document(uid)
            path = memberRef.path
            memberRef.set(
                mapOf(
                    "userId" to uid,
                    "displayName" to creatorDisplayName.trim().ifBlank { "Scholar" }.take(40),
                    "challengeId" to chRef.id,
                    "currentValue" to initialValue,
                    "completed" to (initialValue >= safeTarget),
                    "joinedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun joinChallenge(
        challenge: WeeklyChallenge,
        profile: UserProfile?,
    ): Result<Unit> {
        var path = "challenges/${challenge.id}"
        return try {
            val uid = requireUserId()
            val progRef = db.collection("users").document(uid)
                .collection("challenge_progress").document(challenge.id)
            if (progRef.get().await().exists()) return Result.success(Unit)

            val targetType = ChallengeTargetType.fromRaw(challenge.targetType)
            val initialVal = when (targetType) {
                ChallengeTargetType.MINUTES ->
                    if (profile?.currentWeekKey == challenge.weekKey) profile.weeklyMinutes else 0L
                ChallengeTargetType.STREAK_DAYS -> profile?.currentStreakDays ?: 0L
                ChallengeTargetType.STRICT_SESSIONS -> 0L
            }.coerceIn(0L, 10000L)

            path = progRef.path
            progRef.set(
                mapOf(
                    "userId" to uid,
                    "challengeId" to challenge.id,
                    "title" to challenge.title.take(60),
                    "weekKey" to challenge.weekKey,
                    "targetType" to challenge.targetType,
                    "targetValue" to challenge.targetValue,
                    "currentValue" to initialVal,
                    "xpReward" to challenge.xpReward,
                    "completed" to (initialVal >= challenge.targetValue),
                    "joinedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val memberRef = db.collection("challenges").document(challenge.id)
                .collection("members").document(uid)
            path = memberRef.path
            memberRef.set(
                mapOf(
                    "userId" to uid,
                    "displayName" to (profile?.displayName?.trim()?.ifBlank { "Scholar" } ?: "Scholar").take(40),
                    "challengeId" to challenge.id,
                    "currentValue" to initialVal,
                    "completed" to (initialVal >= challenge.targetValue),
                    "joinedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val chRef = db.collection("challenges").document(challenge.id)
            path = chRef.path
            chRef.update(
                mapOf(
                    "participantCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveChallenge(challengeId: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val progRef = db.collection("users").document(uid)
                .collection("challenge_progress").document(challengeId)
            path = progRef.path
            if (!progRef.get().await().exists()) return Result.success(Unit)
            progRef.delete().await()

            val memberRef = db.collection("challenges").document(challengeId)
                .collection("members").document(uid)
            path = memberRef.path
            if (memberRef.get().await().exists()) {
                memberRef.delete().await()
            }

            val chRef = db.collection("challenges").document(challengeId)
            path = chRef.path
            val chSnap = chRef.get().await()
            val count = chSnap.getLong("participantCount") ?: 0L
            if (count > 0L) {
                chRef.update(
                    mapOf(
                        "participantCount" to FieldValue.increment(-1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
