package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ChallengeMember
import com.example.data.ChallengeProgress
import com.example.data.ChallengeTargetType
import com.example.data.ChallengeTemplate
import com.example.data.DateKeys
import com.example.data.FocusMode
import com.example.data.FriendEntry
import com.example.data.LeaderboardEntry
import com.example.data.LeaderboardSort
import com.example.data.LockInCatalog
import com.example.data.UserProfile
import com.example.data.WeeklyChallenge
import com.example.data.formatDuration
import com.example.ui.components.HeroBannerCard
import com.example.ui.theme.NumericFontFamily
import com.example.ui.theme.LocalLockInColors

private fun LeaderboardEntry.combinedScore(): Long =
    totalMinutes + (currentStreakDays * 30L)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialScreen(
    currentUserId: String,
    profile: UserProfile?,
    leaderboard: List<LeaderboardEntry>,
    friends: List<FriendEntry>,
    challenges: List<WeeklyChallenge>,
    challengeProgress: List<ChallengeProgress>,
    selectedChallengeMembers: List<ChallengeMember>,
    onLoadChallengeMembers: (String) -> Unit,
    onClearChallengeMembers: () -> Unit,
    onAddFriend: (String) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onCreateFromTemplate: (ChallengeTemplate) -> Unit,
    onCreateCustomChallenge: (
        title: String,
        desc: String,
        targetType: ChallengeTargetType,
        targetValue: Int,
        xpReward: Int,
    ) -> Unit,
    onJoinChallenge: (WeeklyChallenge) -> Unit,
    onLeaveChallenge: (String) -> Unit,
) {
    val context = LocalContext.current
    val extras = LocalLockInColors.current
    var section by remember { mutableIntStateOf(0) } // 0 = Leaderboard, 1 = Groups, 2 = Challenges
    var showFriendsOnly by remember { mutableStateOf(true) }
    var sortBy by remember { mutableStateOf(LeaderboardSort.COMBINED) }
    var showAddFriendDialog by remember { mutableStateOf(false) }
    var showCreateChallengeDialog by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var inspectedChallenge by remember { mutableStateOf<WeeklyChallenge?>(null) }

    val friendUids = remember(friends, currentUserId) {
        friends.map { it.friendUid }.toSet() + currentUserId
    }
    val displayedRanking = remember(leaderboard, showFriendsOnly, friendUids, sortBy) {
        val base = if (showFriendsOnly) leaderboard.filter { it.userId in friendUids } else leaderboard
        when (sortBy) {
            LeaderboardSort.COMBINED -> base.sortedWith(compareByDescending<LeaderboardEntry> { it.combinedScore() }.thenByDescending { it.totalMinutes })
            LeaderboardSort.TOTAL_TIME -> base.sortedWith(compareByDescending<LeaderboardEntry> { it.totalMinutes }.thenByDescending { it.currentStreakDays })
            LeaderboardSort.STREAK -> base.sortedWith(compareByDescending<LeaderboardEntry> { it.currentStreakDays }.thenByDescending { it.totalMinutes })
            LeaderboardSort.WEEKLY -> base.sortedWith(compareByDescending<LeaderboardEntry> { it.weeklyMinutes }.thenByDescending { it.xpPoints })
        }
    }
    val progressMap = remember(challengeProgress) {
        challengeProgress.associateBy { it.challengeId }
    }
    val myCode = remember(profile, currentUserId) {
        profile?.friendCode?.ifBlank { DateKeys.deriveFriendCode(currentUserId) }
            ?: DateKeys.deriveFriendCode(currentUserId)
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
                    drawableRes = R.drawable.img_challenge_banner,
                    contentDescription = "Weekly leaderboard trophy pedestals",
                    eyebrow = "WEEK ${DateKeys.currentWeekKey()}",
                    title = when (section) {
                        0 -> "Friends Leaderboard"
                        1 -> "Study Groups"
                        else -> "Group Challenges"
                    },
                    subtitle = when (section) {
                        0 -> "Ranked by total focus time & daily streaks"
                        1 -> "Join exam groups like Regain & stay accountable"
                        else -> "Compete together on shared weekly goals"
                    },
                    accentColor = extras.streakAmber,
                )
            }

            // Segmented Switch: Leaderboard | Groups | Challenges
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                        .padding(4.dp),
                ) {
                    listOf("Leaderboard", "Groups", "Challenges").forEachIndexed { idx, label ->
                        val selected = section == idx
                        Surface(
                            onClick = { section = idx },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("social_tab_${label.lowercase()}"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            if (section == 0) {
                // My Friend Code Share Card
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(
                                    "YOUR FRIEND CODE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = myCode,
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontFamily = NumericFontFamily,
                                        letterSpacing = 1.5.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                "Add me on lockd to compete on total focus time & daily streaks! My friend code is: $myCode",
                                            )
                                        }
                                        context.startActivity(Intent.createChooser(share, "Share friend code"))
                                    },
                                    modifier = Modifier.testTag("share_friend_code_button"),
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = "Share friend code")
                                }
                                Button(
                                    onClick = { showAddFriendDialog = true },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("add_friend_button"),
                                ) {
                                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add")
                                }
                            }
                        }
                    }
                }

                // Scope toggle: Friends vs Global
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = showFriendsOnly,
                            onClick = { showFriendsOnly = true },
                            label = { Text("Friends (${friends.size})") },
                            leadingIcon = { Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("filter_friends"),
                        )
                        FilterChip(
                            selected = !showFriendsOnly,
                            onClick = { showFriendsOnly = false },
                            label = { Text("Global") },
                            leadingIcon = { Icon(Icons.Rounded.EmojiEvents, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("filter_global"),
                        )
                    }
                }

                // Ranking Metric Chips: Focus+Streak | Total Focus | Streaks | Weekly
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LeaderboardSort.entries.forEach { metric ->
                            FilterChip(
                                selected = sortBy == metric,
                                onClick = { sortBy = metric },
                                label = { Text(metric.label) },
                                modifier = Modifier.testTag("sort_${metric.name.lowercase()}"),
                            )
                        }
                    }
                }

                // Top 3 Podium
                if (displayedRanking.size >= 2) {
                    item {
                        TopPodiumCard(
                            entries = displayedRanking.take(3),
                            currentUserId = currentUserId,
                            sortBy = sortBy,
                        )
                    }
                }

                if (displayedRanking.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.Group, contentDescription = null, tint = extras.streakAmber, modifier = Modifier.size(36.dp))
                                Text(
                                    text = if (showFriendsOnly) "Invite your study friends" else "No rankings yet",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "Share code $myCode or tap Add to compare total focus time and daily streaks.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(displayedRanking, key = { _, e -> e.userId }) { index, entry ->
                        val isMe = entry.userId == currentUserId
                        val isFriend = friends.any { it.friendUid == entry.userId }
                        LeaderboardRow(
                            rank = index + 1,
                            entry = entry,
                            sortBy = sortBy,
                            isMe = isMe,
                            isFriend = isFriend,
                            onRemoveFriend = { onRemoveFriend(entry.userId) },
                        )
                    }
                }
            } else if (section == 1) {
                // Regain-style Study Groups (backed by live Firestore challenges & members)
                item {
                    Button(
                        onClick = { showCreateGroupDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("create_study_group_button"),
                    ) {
                        Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Create Study Group")
                    }
                }

                item {
                    Text(
                        "POPULAR EXAM & STUDY GROUPS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }

                item {
                    val groupPresets = listOf(
                        "IIT JEE Warriors" to "Daily 6-8 AM deep problem solving group",
                        "NEET Focus Squad" to "Zero Reels, pure NCERT & mock revision",
                        "UPSC Discipline Club" to "Consistent daily study streaks together",
                        "Board Exam Toppers" to "Class 10 & 12 evening focus sessions",
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        groupPresets.forEach { (gTitle, gDesc) ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .width(230.dp)
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(gTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                    Text(
                                        gDesc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            onCreateCustomChallenge(
                                                gTitle,
                                                gDesc,
                                                ChallengeTargetType.MINUTES,
                                                600,
                                                400,
                                            )
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth().height(48.dp),
                                    ) {
                                        Text("Start / Join")
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        "ACTIVE GROUPS · TAP FOR LIVE STANDINGS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                    )
                }

                if (challenges.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.Group, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                                Text("No active study groups yet", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Create your own group or launch one of the exam squads above to study with friends.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else {
                    items(challenges, key = { "grp_${it.id}" }) { group ->
                        ChallengeCard(
                            challenge = group,
                            progress = progressMap[group.id],
                            onInspectStandings = {
                                inspectedChallenge = group
                                onLoadChallengeMembers(group.id)
                            },
                            onJoin = { onJoinChallenge(group) },
                            onLeave = { onLeaveChallenge(group.id) },
                        )
                    }
                }
            } else {
                // Weekly Group Challenges section
                item {
                    Button(
                        onClick = { showCreateChallengeDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("create_challenge_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Create Group Weekly Challenge")
                    }
                }

                item {
                    Text(
                        "QUICK LAUNCH GROUP GOALS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LockInCatalog.challengeTemplates.forEach { tpl ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .width(220.dp)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(tpl.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                    Text(
                                        "${tpl.targetValue} ${tpl.targetType.unit} · +${tpl.xpReward} XP",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = extras.streakAmber,
                                    )
                                    OutlinedButton(
                                        onClick = { onCreateFromTemplate(tpl) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth().height(48.dp),
                                    ) {
                                        Text("Launch")
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        "ACTIVE CHALLENGES · TAP FOR GROUP STANDINGS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                    )
                }

                if (challenges.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = extras.streakAmber, modifier = Modifier.size(36.dp))
                                Text("Start a group weekly challenge", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Launch a template above or create a custom goal to compete with friends.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else {
                    items(challenges, key = { it.id }) { challenge ->
                        ChallengeCard(
                            challenge = challenge,
                            progress = progressMap[challenge.id],
                            onInspectStandings = {
                                inspectedChallenge = challenge
                                onLoadChallengeMembers(challenge.id)
                            },
                            onJoin = { onJoinChallenge(challenge) },
                            onLeave = { onLeaveChallenge(challenge.id) },
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showAddFriendDialog) {
        AddFriendDialog(
            onDismiss = { showAddFriendDialog = false },
            onAdd = { code ->
                onAddFriend(code)
                showAddFriendDialog = false
            },
        )
    }

    if (showCreateChallengeDialog) {
        CreateChallengeDialog(
            onDismiss = { showCreateChallengeDialog = false },
            onCreate = { title, desc, type, target, xp ->
                onCreateCustomChallenge(title, desc, type, target, xp)
                showCreateChallengeDialog = false
            },
        )
    }

    if (showCreateGroupDialog) {
        CreateChallengeDialog(
            onDismiss = { showCreateGroupDialog = false },
            onCreate = { title, desc, type, target, xp ->
                onCreateCustomChallenge(title, desc.ifBlank { "lockd Study Group" }, type, target, xp)
                showCreateGroupDialog = false
            },
        )
    }

    inspectedChallenge?.let { ch ->
        GroupStandingsSheet(
            challenge = ch,
            members = selectedChallengeMembers,
            currentUserId = currentUserId,
            onDismiss = {
                inspectedChallenge = null
                onClearChallengeMembers()
            },
        )
    }
}

@Composable
private fun TopPodiumCard(
    entries: List<LeaderboardEntry>,
    currentUserId: String,
    sortBy: LeaderboardSort,
) {
    val extras = LocalLockInColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, extras.streakAmber.copy(alpha = 0.35f), RoundedCornerShape(20.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            val ordered = when (entries.size) {
                2 -> listOf(entries[1] to 2, entries[0] to 1)
                else -> listOf(entries[1] to 2, entries[0] to 1, entries[2] to 3)
            }
            ordered.forEach { (entry, rank) ->
                val accent = when (rank) {
                    1 -> extras.streakAmber
                    2 -> Color(0xFFCBD5E1)
                    else -> Color(0xFFD97757)
                }
                val isFirst = rank == 1
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(accent.copy(alpha = if (isFirst) 0.16f else 0.08f))
                        .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .padding(vertical = if (isFirst) 14.dp else 10.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "#$rank",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = NumericFontFamily),
                        color = accent,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = entry.displayName + if (entry.userId == currentUserId) " (You)" else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = when (sortBy) {
                            LeaderboardSort.COMBINED -> "${entry.combinedScore()} pts"
                            LeaderboardSort.TOTAL_TIME -> formatDuration(entry.totalMinutes)
                            LeaderboardSort.STREAK -> "${entry.currentStreakDays}d streak"
                            LeaderboardSort.WEEKLY -> formatDuration(entry.weeklyMinutes)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                    )
                }
            }
        }
    }
}

@Composable
private fun LeaderboardRow(
    rank: Int,
    entry: LeaderboardEntry,
    sortBy: LeaderboardSort,
    isMe: Boolean,
    isFriend: Boolean,
    onRemoveFriend: () -> Unit,
) {
    val extras = LocalLockInColors.current
    val rankColor = when (rank) {
        1 -> extras.streakAmber
        2 -> Color(0xFFCBD5E1)
        3 -> Color(0xFFD97757)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val primaryMetric = when (sortBy) {
        LeaderboardSort.COMBINED -> "${entry.combinedScore()} pts"
        LeaderboardSort.TOTAL_TIME -> formatDuration(entry.totalMinutes)
        LeaderboardSort.STREAK -> "${entry.currentStreakDays}d"
        LeaderboardSort.WEEKLY -> formatDuration(entry.weeklyMinutes)
    }
    val metricCaption = when (sortBy) {
        LeaderboardSort.COMBINED -> "focus+streak"
        LeaderboardSort.TOTAL_TIME -> "total focus"
        LeaderboardSort.STREAK -> "streak"
        LeaderboardSort.WEEKLY -> "this week"
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isMe) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (isMe) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(18.dp),
            ),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(rankColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "#$rank",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = NumericFontFamily),
                    color = rankColor,
                    fontWeight = FontWeight.Bold,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.displayName + if (isMe) " (You)" else "",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${formatDuration(entry.totalMinutes)} total · ${FocusMode.fromRaw(entry.preferredMode).displayName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = extras.streakAmber, modifier = Modifier.size(13.dp))
                        Text(
                            text = "${entry.currentStreakDays}",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.streakAmber,
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = primaryMetric,
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = NumericFontFamily),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = metricCaption,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isFriend && !isMe) {
                IconButton(onClick = onRemoveFriend) {
                    Icon(
                        Icons.Rounded.PersonRemove,
                        contentDescription = "Remove friend",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChallengeCard(
    challenge: WeeklyChallenge,
    progress: ChallengeProgress?,
    onInspectStandings: () -> Unit,
    onJoin: () -> Unit,
    onLeave: () -> Unit,
) {
    val extras = LocalLockInColors.current
    val joined = progress != null
    val targetType = ChallengeTargetType.fromRaw(challenge.targetType)
    val current = progress?.currentValue ?: 0L
    val target = challenge.targetValue.coerceAtLeast(1L)
    val ratio = (current.toFloat() / target.toFloat()).coerceIn(0f, 1f)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (progress?.completed == true) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(18.dp),
            )
            .clickable(onClick = onInspectStandings),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(challenge.title, style = MaterialTheme.typography.titleMedium)
                    if (challenge.description.isNotBlank()) {
                        Text(
                            challenge.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Surface(shape = CircleShape, color = extras.streakContainer) {
                    Text(
                        text = "+${challenge.xpReward} XP",
                        style = MaterialTheme.typography.labelSmall,
                        color = extras.streakAmber,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            if (joined) {
                LinearProgressIndicator(
                    progress = { ratio },
                    color = if (progress.completed) MaterialTheme.colorScheme.primary else extras.streakAmber,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Leaderboard, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (joined) {
                            "$current / $target ${targetType.unit} · ${challenge.participantCount} in group"
                        } else {
                            "Goal: $target ${targetType.unit} · ${challenge.participantCount} in group"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                when {
                    progress?.completed == true -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Completed", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text("Done", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    joined -> {
                        TextButton(onClick = onLeave) { Text("Leave") }
                    }
                    else -> {
                        Button(onClick = onJoin, shape = RoundedCornerShape(10.dp), modifier = Modifier.height(48.dp)) {
                            Text("Join")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupStandingsSheet(
    challenge: WeeklyChallenge,
    members: List<ChallengeMember>,
    currentUserId: String,
    onDismiss: () -> Unit,
) {
    val extras = LocalLockInColors.current
    val targetType = ChallengeTargetType.fromRaw(challenge.targetType)
    val groupCurrent = members.sumOf { it.currentValue }
    val groupGoal = challenge.targetValue * challenge.participantCount.coerceAtLeast(1L)
    val groupRatio = if (groupGoal > 0L) (groupCurrent.toFloat() / groupGoal.toFloat()).coerceIn(0f, 1f) else 0f

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(challenge.title, style = MaterialTheme.typography.headlineMedium)
            if (challenge.description.isNotBlank()) {
                Text(challenge.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // Combined Group Goal Progress
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, extras.streakAmber.copy(alpha = 0.4f), RoundedCornerShape(16.dp)),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Combined Group Goal", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "$groupCurrent / $groupGoal ${targetType.unit}",
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.streakAmber,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { groupRatio },
                        color = extras.streakAmber,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape),
                    )
                }
            }

            Text("GROUP STANDINGS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (members.isEmpty()) {
                Text(
                    "No participant records yet. Join the challenge and complete a focus session to lead the board!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                members.forEachIndexed { idx, member ->
                    val isMe = member.userId == currentUserId
                    val ratio = (member.currentValue.toFloat() / challenge.targetValue.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isMe) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "#${idx + 1}  ${member.displayName}" + if (isMe) " (You)" else "",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = "${member.currentValue} / ${challenge.targetValue} ${targetType.unit}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (member.completed) MaterialTheme.colorScheme.primary else extras.streakAmber,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { ratio },
                                color = if (member.completed) MaterialTheme.colorScheme.primary else extras.streakAmber,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddFriendDialog(
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
) {
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Friend by Code") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Ask a friend for their 6–8 character lockd code shown on their Social tab.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { if (it.length <= 12) code = it.uppercase() },
                    label = { Text("Friend Code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("friend_code_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(code) },
                enabled = code.trim().length >= 4,
            ) { Text("Add Friend") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun CreateChallengeDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, ChallengeTargetType, Int, Int) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var targetType by remember { mutableStateOf(ChallengeTargetType.MINUTES) }
    var targetVal by remember { mutableFloatStateOf(300f) }

    val range = when (targetType) {
        ChallengeTargetType.MINUTES -> 60f..1800f
        ChallengeTargetType.STREAK_DAYS -> 3f..7f
        ChallengeTargetType.STRICT_SESSIONS -> 2f..20f
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Group Weekly Challenge") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 60) title = it },
                    label = { Text("Title (e.g. Finals Sprint)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 160) description = it },
                    label = { Text("Description") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    ChallengeTargetType.entries.forEach { t ->
                        FilterChip(
                            selected = targetType == t,
                            onClick = {
                                targetType = t
                                targetVal = when (t) {
                                    ChallengeTargetType.MINUTES -> 300f
                                    ChallengeTargetType.STREAK_DAYS -> 5f
                                    ChallengeTargetType.STRICT_SESSIONS -> 5f
                                }
                            },
                            label = { Text(t.label) },
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Target per member", style = MaterialTheme.typography.titleSmall)
                    Text("${targetVal.toInt()} ${targetType.unit}", color = MaterialTheme.colorScheme.primary)
                }
                Slider(value = targetVal.coerceIn(range.start, range.endInclusive), onValueChange = { targetVal = it }, valueRange = range)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val xp = when (targetType) {
                        ChallengeTargetType.MINUTES -> (targetVal / 2).toInt().coerceIn(100, 1000)
                        ChallengeTargetType.STREAK_DAYS -> (targetVal * 60).toInt().coerceIn(100, 1000)
                        ChallengeTargetType.STRICT_SESSIONS -> (targetVal * 50).toInt().coerceIn(100, 1000)
                    }
                    onCreate(title.trim(), description.trim(), targetType, targetVal.toInt(), xp)
                },
                enabled = title.trim().length >= 3,
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
