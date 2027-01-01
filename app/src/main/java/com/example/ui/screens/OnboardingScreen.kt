package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.blocking.BlockConfigStore
import com.example.data.OnboardingCatalog
import com.example.data.OnboardingProfile
import com.example.data.UsageStatsHelper
import com.example.data.formatDuration
import com.example.ui.theme.NumericFontFamily
import kotlinx.coroutines.delay

private enum class IntroStep {
    WELCOME,
    PREPARING_EXAM,
    WHICH_EXAM,
    STUDY_FREQUENCY,
    BIGGEST_DISTRACTION,
    PHONE_PROBLEM,
    SCREEN_TIME,
    STUDY_TIME,
    DAILY_STUDY_GOAL,
    MOTIVATION_SPEECH,
    PERMISSIONS,
}

private fun stepsFor(preparingForExam: Boolean): List<IntroStep> =
    if (preparingForExam) IntroStep.entries
    else IntroStep.entries.filterNot { it == IntroStep.WHICH_EXAM }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    initialProfile: OnboardingProfile,
    onComplete: (OnboardingProfile) -> Unit,
) {
    var profile by remember { mutableStateOf(initialProfile) }
    var step by remember { mutableStateOf(IntroStep.WELCOME) }

    val activeSteps = stepsFor(profile.preparingForExam)
    val stepIndex = activeSteps.indexOf(step).coerceAtLeast(0)
    val progress = (stepIndex + 1).toFloat() / activeSteps.size.toFloat()

    fun goNext(preparingOverride: Boolean = profile.preparingForExam) {
        val steps = stepsFor(preparingOverride)
        val idx = steps.indexOf(step)
        if (idx in 0 until steps.lastIndex) {
            step = steps[idx + 1]
        }
    }

    fun goBack() {
        val steps = stepsFor(profile.preparingForExam)
        val idx = steps.indexOf(step)
        if (idx > 0) {
            step = steps[idx - 1]
        }
    }

    BackHandler(enabled = stepIndex > 0) { goBack() }

    val primary = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.background

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        primary.copy(alpha = 0.14f),
                        bg,
                        bg,
                    )
                )
            )
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top progress & back bar
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (stepIndex > 0 && step != IntroStep.MOTIVATION_SPEECH) {
                        IconButton(
                            onClick = { goBack() },
                            modifier = Modifier.testTag("onboarding_back_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Previous question")
                        }
                    } else {
                        Spacer(Modifier.size(48.dp))
                    }
                    Text(
                        text = when (step) {
                            IntroStep.WELCOME -> "LOCKD"
                            IntroStep.MOTIVATION_SPEECH -> "YOUR PLAN"
                            IntroStep.PERMISSIONS -> "PERMISSIONS"
                            else -> "STEP $stepIndex OF ${activeSteps.size - 3}"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp),
                        color = primary,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.size(48.dp))
                }
                LinearProgressIndicator(
                    progress = { progress },
                    color = primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                )
            }

            // Animated main step content
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        (slideInHorizontally(tween(340)) { it / 3 } + fadeIn(tween(300))) togetherWith
                            (slideOutHorizontally(tween(240)) { -it / 3 } + fadeOut(tween(220)))
                    },
                    label = "onboarding_step",
                ) { current ->
                    when (current) {
                        IntroStep.WELCOME -> WelcomeIntroStep()

                        IntroStep.PREPARING_EXAM -> QuestionOptionsStep(
                            eyebrow = "EXAM CHECK",
                            question = "Are you preparing for any exam?",
                            options = listOf("Yes", "No"),
                            selected = if (profile.preparingForExam) "Yes" else "No",
                            onSelect = { answer ->
                                val isPreparing = answer == "Yes"
                                profile = profile.copy(preparingForExam = isPreparing)
                                // Jump immediately using explicit target so 'No' always skips WHICH_EXAM
                                step = if (isPreparing) IntroStep.WHICH_EXAM else IntroStep.STUDY_FREQUENCY
                            },
                        )

                        IntroStep.WHICH_EXAM -> WhichExamStep(
                            selectedExam = profile.examName,
                            customExam = profile.customExamName,
                            onSelectExam = { profile = profile.copy(examName = it) },
                            onCustomExamChange = { profile = profile.copy(customExamName = it) },
                        )

                        IntroStep.STUDY_FREQUENCY -> QuestionOptionsStep(
                            eyebrow = "YOUR HABITS",
                            question = "How often do you study?",
                            options = OnboardingCatalog.studyFrequencies,
                            selected = profile.studyFrequency,
                            onSelect = {
                                profile = profile.copy(studyFrequency = it)
                                goNext()
                            },
                        )

                        IntroStep.BIGGEST_DISTRACTION -> QuestionOptionsStep(
                            eyebrow = "DISTRACTION CHECK",
                            question = "Which is your biggest distraction?",
                            options = OnboardingCatalog.distractions,
                            selected = profile.biggestDistraction,
                            onSelect = {
                                profile = profile.copy(biggestDistraction = it)
                                goNext()
                            },
                        )

                        IntroStep.PHONE_PROBLEM -> QuestionOptionsStep(
                            eyebrow = "HONEST REFLECTION",
                            question = "What problem are you facing due to your phone?",
                            options = OnboardingCatalog.phoneProblems,
                            selected = profile.phoneProblem,
                            onSelect = {
                                profile = profile.copy(phoneProblem = it)
                                goNext()
                            },
                        )

                        IntroStep.SCREEN_TIME -> QuestionOptionsStep(
                            eyebrow = "SCREEN TIME",
                            question = "What is your daily screen time?",
                            options = OnboardingCatalog.screenTimes,
                            selected = profile.screenTimeRange,
                            onSelect = {
                                profile = profile.copy(screenTimeRange = it)
                                goNext()
                            },
                        )

                        IntroStep.STUDY_TIME -> StudyTimeStep(
                            selectedTime = profile.preferredStudyTime,
                            selectedDays = profile.studyDaysPattern,
                            onSelectTime = { profile = profile.copy(preferredStudyTime = it) },
                            onSelectDays = { profile = profile.copy(studyDaysPattern = it) },
                        )

                        IntroStep.DAILY_STUDY_GOAL -> DailyStudyGoalStep(
                            goalMinutes = profile.dailyGoalMinutes,
                            onGoalChange = { profile = profile.copy(dailyGoalMinutes = it) },
                        )

                        IntroStep.MOTIVATION_SPEECH -> AnimatedMotivationStep(profile = profile)

                        IntroStep.PERMISSIONS -> PermissionsSetupStep()
                    }
                }
            }

            // Bottom primary action button
            val canContinue = when (step) {
                IntroStep.WHICH_EXAM -> profile.examName != "Other" || profile.customExamName.isNotBlank()
                else -> true
            }
            val buttonLabel = when (step) {
                IntroStep.WELCOME -> "Let's Begin"
                IntroStep.MOTIVATION_SPEECH -> "Set Up Permissions"
                IntroStep.PERMISSIONS -> "Enter lockd"
                IntroStep.DAILY_STUDY_GOAL -> "See My Plan"
                else -> "Continue"
            }

            Button(
                onClick = {
                    if (step == IntroStep.PERMISSIONS) {
                        onComplete(profile)
                    } else {
                        goNext()
                    }
                },
                enabled = canContinue,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("onboarding_next_button"),
            ) {
                Text(buttonLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun WelcomeIntroStep() {
    val primary = MaterialTheme.colorScheme.primary
    val pulse = rememberInfiniteTransition(label = "logo_pulse")
    val scale by pulse.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse_scale",
    )
    val glowAlpha by pulse.animateFloat(
        initialValue = 0.16f,
        targetValue = 0.36f,
        animationSpec = infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glow_alpha",
    )

    var showLine1 by remember { mutableStateOf(false) }
    var showLine2 by remember { mutableStateOf(false) }
    var showLine3 by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(220)
        showLine1 = true
        delay(650)
        showLine2 = true
        delay(650)
        showLine3 = true
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(164.dp)
                    .scale(scale)
                    .clip(CircleShape)
                    .background(primary.copy(alpha = glowAlpha)),
            )
            Image(
                painter = painterResource(id = R.drawable.img_launcher_lockd),
                contentDescription = "lockd mascot logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(116.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .border(1.5.dp, primary.copy(alpha = 0.6f), RoundedCornerShape(28.dp)),
            )
        }

        AnimatedVisibility(
            visible = showLine1,
            enter = fadeIn(tween(450)) + slideInVertically(tween(450)) { 24 },
        ) {
            Text(
                text = "Hi, I'm lockd.",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
        }
        AnimatedVisibility(
            visible = showLine2,
            enter = fadeIn(tween(480)) + slideInVertically(tween(480)) { 20 },
        ) {
            Text(
                text = "I'll help you stay focused on your studies.",
                style = MaterialTheme.typography.titleLarge,
                color = primary,
                textAlign = TextAlign.Center,
            )
        }
        AnimatedVisibility(
            visible = showLine3,
            enter = fadeIn(tween(480)) + slideInVertically(tween(480)) { 18 },
        ) {
            Text(
                text = "Let's answer a few questions before we focus.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun QuestionOptionsStep(
    eyebrow: String,
    question: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = eyebrow,
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.5.sp),
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = question,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        )
        options.forEach { option ->
            val isSelected = selected == option
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(16.dp),
                    )
                    .clickable { onSelect(option) }
                    .testTag("intro_option_${option.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = option,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WhichExamStep(
    selectedExam: String,
    customExam: String,
    onSelectExam: (String) -> Unit,
    onCustomExamChange: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "TARGET EXAM",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.5.sp),
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = "Which exam are you preparing for?",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OnboardingCatalog.exams.forEach { exam ->
                val isSelected = selectedExam == exam
                Surface(
                    onClick = { onSelectExam(exam) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.border(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(14.dp),
                    ),
                ) {
                    Text(
                        text = exam,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }
        AnimatedVisibility(visible = selectedExam == "Other") {
            OutlinedTextField(
                value = customExam,
                onValueChange = { if (it.length <= 40) onCustomExamChange(it) },
                label = { Text("Enter your exam name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("intro_custom_exam_input"),
            )
        }
    }
}

@Composable
private fun StudyTimeStep(
    selectedTime: String,
    selectedDays: String,
    onSelectTime: (String) -> Unit,
    onSelectDays: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "STUDY SCHEDULE",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.5.sp),
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = "When do you prefer to study?",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = "We'll suggest a custom routine inside your Planner.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        OnboardingCatalog.studyTimeSlots.forEach { slot ->
            val isSelected = selectedTime == slot
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(14.dp),
                    )
                    .clickable { onSelectTime(slot) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = slot,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Preferred days",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OnboardingCatalog.dayPatterns.forEach { (label, _) ->
                val isSelected = selectedDays == label
                Surface(
                    onClick = { onSelectDays(label) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .weight(1f)
                        .border(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(12.dp),
                        ),
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DailyStudyGoalStep(
    goalMinutes: Int,
    onGoalChange: (Int) -> Unit,
) {
    val presets = listOf(60 to "1 hr", 120 to "2 hrs", 180 to "3 hrs", 240 to "4 hrs", 360 to "6 hrs", 480 to "8 hrs")
    var sliderVal by remember(goalMinutes) { mutableFloatStateOf(goalMinutes.toFloat().coerceIn(30f, 600f)) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(
            text = "DAILY STUDY GOAL",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.5.sp),
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = "What is your daily study goal?",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "You can adjust this anytime in Settings.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(24.dp)),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = formatDuration(sliderVal.toLong()),
                    style = MaterialTheme.typography.displayMedium.copy(fontFamily = NumericFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "focused study per day",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = sliderVal,
                    onValueChange = {
                        val snapped = ((it / 30f).toInt() * 30).coerceIn(30, 600)
                        sliderVal = snapped.toFloat()
                        onGoalChange(snapped)
                    },
                    valueRange = 30f..600f,
                    modifier = Modifier.testTag("intro_study_goal_slider"),
                )
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            presets.forEach { (mins, label) ->
                val isSelected = goalMinutes == mins
                Surface(
                    onClick = {
                        sliderVal = mins.toFloat()
                        onGoalChange(mins)
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(12.dp),
                        )
                        .testTag("intro_goal_preset_${mins}m"),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AnimatedMotivationStep(profile: OnboardingProfile) {
    val primary = MaterialTheme.colorScheme.primary
    var stage by remember { mutableIntStateOf(0) }
    val pulse = rememberInfiniteTransition(label = "motivation_pulse")
    val orbScale by pulse.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "orb_scale",
    )

    val examLabel = profile.effectiveExamLabel()
    val goalLabel = formatDuration(profile.dailyGoalMinutes.toLong())
    val lines = remember(profile) {
        listOf(
            "Every minute you reclaim from ${profile.biggestDistraction} is a minute invested in your future.",
            "Right now, ${profile.screenTimeRange} a day on your phone is costing you: ${profile.phoneProblem.lowercase()}.",
            if (profile.preparingForExam) {
                "Your $examLabel dream deserves $goalLabel of distraction-free focus — especially during ${profile.preferredStudyTime}."
            } else {
                "Your daily goal of $goalLabel is totally achievable — starting during ${profile.preferredStudyTime}."
            },
            "Small daily wins build unbreakable discipline. You don't have to wait for motivation anymore.",
        )
    }

    LaunchedEffect(Unit) {
        for (s in 1..5) {
            delay(850)
            stage = s
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(110.dp)
                    .scale(orbScale)
                    .clip(CircleShape)
                    .background(primary.copy(alpha = 0.22f)),
            )
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(primary.copy(alpha = 0.28f))
                    .border(1.5.dp, primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = "lockd shield",
                    tint = primary,
                    modifier = Modifier.size(34.dp),
                )
            }
        }

        lines.forEachIndexed { idx, line ->
            AnimatedVisibility(
                visible = stage >= idx + 1,
                enter = fadeIn(tween(500)) + slideInVertically(tween(500)) { 26 },
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
                ) {
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = stage >= 5,
            enter = fadeIn(tween(650)) + scaleIn(tween(650), initialScale = 0.88f),
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, primary, RoundedCornerShape(20.dp)),
            ) {
                Text(
                    text = "But don't worry, lockd will help you.",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(horizontal = 18.dp, vertical = 18.dp)
                        .alpha(if (stage >= 5) 1f else 0f),
                )
            }
        }
    }
}

@Composable
private fun PermissionsSetupStep() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    fun checkPostNotifs(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    var accessibilityOk by remember { mutableStateOf(BlockConfigStore.isAccessibilityServiceEnabled(context)) }
    var usageOk by remember { mutableStateOf(UsageStatsHelper.hasUsageStatsPermission(context)) }
    var postNotifOk by remember { mutableStateOf(checkPostNotifs()) }
    var notifListenerOk by remember { mutableStateOf(BlockConfigStore.isNotificationListenerEnabled(context)) }
    var batteryOk by remember { mutableStateOf(BlockConfigStore.isIgnoringBatteryOptimizations(context)) }
    var adminOk by remember { mutableStateOf(BlockConfigStore.isDeviceAdminEnabled(context)) }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        postNotifOk = granted
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilityOk = BlockConfigStore.isAccessibilityServiceEnabled(context)
                usageOk = UsageStatsHelper.hasUsageStatsPermission(context)
                postNotifOk = checkPostNotifs()
                notifListenerOk = BlockConfigStore.isNotificationListenerEnabled(context)
                batteryOk = BlockConfigStore.isIgnoringBatteryOptimizations(context)
                adminOk = BlockConfigStore.isDeviceAdminEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val coreGrantedCount = listOf(accessibilityOk, usageOk, postNotifOk, notifListenerOk, batteryOk).count { it }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "FINAL SETUP · $coreGrantedCount / 5 READY",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.5.sp),
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = "Enable focus protection",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = "Grant these permissions so lockd can block YouTube Shorts, 18+ sites, and only the phone apps you choose. No apps are pre-blocked.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
        )

        PermissionActionRow(
            icon = Icons.Rounded.AccessibilityNew,
            title = "Accessibility Blocker",
            subtitle = "Blocks Shorts, 18+ websites & your chosen apps",
            granted = accessibilityOk,
            optional = false,
            testTag = "perm_accessibility_button",
            onClick = { BlockConfigStore.openAccessibilitySettings(context) },
        )
        PermissionActionRow(
            icon = Icons.Rounded.QueryStats,
            title = "Usage Access",
            subtitle = "Tracks study analytics & daily app limits",
            granted = usageOk,
            optional = false,
            testTag = "perm_usage_button",
            onClick = { UsageStatsHelper.openUsageAccessSettings(context) },
        )
        PermissionActionRow(
            icon = Icons.Rounded.NotificationsActive,
            title = "Post Notifications",
            subtitle = "Shows timer progress & cycle reminders",
            granted = postNotifOk,
            optional = false,
            testTag = "perm_post_notifications_button",
            onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
        )
        PermissionActionRow(
            icon = Icons.Rounded.NotificationsOff,
            title = "Social Notification Access",
            subtitle = "Silences distracting social & blocked app pings",
            granted = notifListenerOk,
            optional = false,
            testTag = "perm_notif_listener_button",
            onClick = { BlockConfigStore.openNotificationListenerSettings(context) },
        )
        PermissionActionRow(
            icon = Icons.Rounded.BatteryChargingFull,
            title = "Unrestricted Battery",
            subtitle = "Keeps background focus timer & guard alive",
            granted = batteryOk,
            optional = false,
            testTag = "perm_battery_button",
            onClick = { BlockConfigStore.openBatteryOptimizationSettings(context) },
        )
        PermissionActionRow(
            icon = Icons.Rounded.AdminPanelSettings,
            title = "Uninstall Protection",
            subtitle = "Prevents turning off lockd during strict focus",
            granted = adminOk,
            optional = true,
            testTag = "perm_admin_button",
            onClick = { BlockConfigStore.openDeviceAdminActivation(context) },
        )

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
        ) {
            Text(
                text = "You're in control: no apps are pre-blocked. After entering lockd, open Block → Pick Phone Apps to choose which apps to block.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun PermissionActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    optional: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val grantedTint = Color(0xFF22C55E)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (granted) grantedTint.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (granted) grantedTint.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(enabled = !granted, onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (granted) grantedTint.copy(alpha = 0.2f) else primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (granted) grantedTint else primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (optional) {
                        Text(
                            text = "Optional",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (granted) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Granted",
                    tint = grantedTint,
                    modifier = Modifier.size(24.dp),
                )
            } else {
                Text(
                    text = "Allow",
                    style = MaterialTheme.typography.labelLarge,
                    color = primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
        }
    }
}
