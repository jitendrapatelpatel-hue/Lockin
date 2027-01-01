package com.example.data

import android.content.Context
import org.json.JSONObject

data class OnboardingProfile(
    val birthYear: Int = 2006,
    val preparingForExam: Boolean = true,
    val examName: String = "IIT JEE",
    val customExamName: String = "",
    val studyFrequency: String = "Sometimes",
    val biggestDistraction: String = "Shorts & Reels",
    val phoneProblem: String = "Wasting my important time",
    val screenTimeRange: String = "4–6 hrs",
    val preferredStudyTime: String = "Morning (6–8 AM)",
    val studyDaysPattern: String = "Mon–Fri",
    val dailyGoalMinutes: Int = 120,
) {
    fun effectiveExamLabel(): String = when {
        !preparingForExam -> "Self-Study"
        examName == "Other" && customExamName.isNotBlank() -> customExamName.trim()
        else -> examName
    }
}

data class SuggestedSchedule(
    val id: String,
    val title: String,
    val subject: String,
    val startHour: Int,
    val startMinute: Int,
    val durationMinutes: Int,
    val mode: FocusMode,
    val repeatDays: Set<Int>,
    val timeLabel: String,
    val dayLabel: String,
) {
    fun toScheduleItem(): StudyScheduleItem = StudyScheduleItem(
        title = title,
        subject = subject,
        startHour = startHour,
        startMinute = startMinute,
        durationMinutes = durationMinutes,
        mode = mode,
        repeatDays = repeatDays,
        enabled = true,
    )
}

object OnboardingCatalog {
    val exams = listOf(
        "UPSC", "NEET", "IIT JEE", "Class 10", "Class 11", "Class 12",
        "CA", "CS", "SSC", "State Govt Exam", "NEET PG", "GATE", "Other",
    )

    val studyFrequencies = listOf(
        "Rarely",
        "Sometimes",
        "Only when I am motivated",
        "I don't study",
        "During exam",
    )

    val distractions = listOf(
        "Shorts & Reels",
        "YouTube Videos",
        "Texting",
        "Mobile Games",
        "Notifications",
    )

    val phoneProblems = listOf(
        "Unable to score marks",
        "Wasting my important time",
        "Weakening my focus",
        "Lack of sleep",
        "Lack of energy",
    )

    val screenTimes = listOf(
        "< 2 hrs",
        "2–4 hrs",
        "4–6 hrs",
        "6–8 hrs",
        "8+ hrs",
    )

    val studyTimeSlots = listOf(
        "Morning (6–8 AM)",
        "Late Morning (9–11 AM)",
        "Afternoon (2–5 PM)",
        "Evening (6–9 PM)",
        "Night (9 PM–12 AM)",
    )

    val dayPatterns = listOf(
        "Mon–Fri" to setOf(1, 2, 3, 4, 5),
        "Mon–Sat" to setOf(1, 2, 3, 4, 5, 6),
        "Every day" to setOf(0, 1, 2, 3, 4, 5, 6),
    )
}

object OnboardingStore {
    private const val PREFS = "lockd_onboarding_prefs"
    private const val KEY_DONE_PREFIX = "onboarding_done_"
    private const val KEY_PROFILE_PREFIX = "onboarding_profile_"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun hasCompleted(context: Context, uid: String): Boolean =
        uid.isNotBlank() && prefs(context).getBoolean("$KEY_DONE_PREFIX$uid", false)

    fun setCompleted(context: Context, uid: String, done: Boolean) {
        if (uid.isBlank()) return
        prefs(context).edit().putBoolean("$KEY_DONE_PREFIX$uid", done).apply()
    }

    fun saveProfile(context: Context, uid: String, profile: OnboardingProfile) {
        if (uid.isBlank()) return
        val obj = JSONObject().apply {
            put("birthYear", profile.birthYear)
            put("preparingForExam", profile.preparingForExam)
            put("examName", profile.examName)
            put("customExamName", profile.customExamName)
            put("studyFrequency", profile.studyFrequency)
            put("biggestDistraction", profile.biggestDistraction)
            put("phoneProblem", profile.phoneProblem)
            put("screenTimeRange", profile.screenTimeRange)
            put("preferredStudyTime", profile.preferredStudyTime)
            put("studyDaysPattern", profile.studyDaysPattern)
            put("dailyGoalMinutes", profile.dailyGoalMinutes)
        }
        prefs(context).edit()
            .putString("$KEY_PROFILE_PREFIX$uid", obj.toString())
            .putBoolean("$KEY_DONE_PREFIX$uid", true)
            .apply()
    }

    fun loadProfile(context: Context, uid: String): OnboardingProfile {
        if (uid.isBlank()) return OnboardingProfile()
        val raw = prefs(context).getString("$KEY_PROFILE_PREFIX$uid", null) ?: return OnboardingProfile()
        return runCatching {
            val o = JSONObject(raw)
            OnboardingProfile(
                birthYear = o.optInt("birthYear", 2006),
                preparingForExam = o.optBoolean("preparingForExam", true),
                examName = o.optString("examName", "IIT JEE"),
                customExamName = o.optString("customExamName", ""),
                studyFrequency = o.optString("studyFrequency", "Sometimes"),
                biggestDistraction = o.optString("biggestDistraction", "Shorts & Reels"),
                phoneProblem = o.optString("phoneProblem", "Wasting my important time"),
                screenTimeRange = o.optString("screenTimeRange", "4–6 hrs"),
                preferredStudyTime = o.optString("preferredStudyTime", "Morning (6–8 AM)"),
                studyDaysPattern = o.optString("studyDaysPattern", "Mon–Fri"),
                dailyGoalMinutes = o.optInt("dailyGoalMinutes", 120).coerceIn(30, 600),
            )
        }.getOrDefault(OnboardingProfile())
    }

    fun suggestedSchedules(
        preferredStudyTime: String,
        dayPatternLabel: String,
        examLabel: String = "Deep Study",
    ): List<SuggestedSchedule> {
        val repeatDays = OnboardingCatalog.dayPatterns.firstOrNull { it.first == dayPatternLabel }?.second
            ?: setOf(1, 2, 3, 4, 5)
        val primarySubject = when {
            examLabel.equals("Self-Study", ignoreCase = true) -> "Deep Study"
            examLabel.isBlank() -> "Deep Study"
            else -> "Exam Prep"
        }
        val tag = if (examLabel.isNotBlank() && !examLabel.equals("Self-Study", ignoreCase = true)) {
            examLabel
        } else {
            "Focus"
        }

        return when (preferredStudyTime) {
            "Morning (6–8 AM)" -> listOf(
                SuggestedSchedule("s_m1", "Morning Study ($tag)", primarySubject, 6, 0, 120, FocusMode.STRICT, repeatDays, "6:00–8:00 AM", dayPatternLabel),
                SuggestedSchedule("s_m2", "Concept Revision", "Reading", 17, 30, 60, FocusMode.MODERATE, repeatDays, "5:30–6:30 PM", dayPatternLabel),
                SuggestedSchedule("s_m3", "Weekend Mock Practice", primarySubject, 9, 0, 90, FocusMode.STRICT, setOf(0, 6), "9:00–10:30 AM", "Sat–Sun"),
            )
            "Late Morning (9–11 AM)" -> listOf(
                SuggestedSchedule("s_lm1", "Late Morning Deep Block", primarySubject, 9, 0, 120, FocusMode.STRICT, repeatDays, "9:00–11:00 AM", dayPatternLabel),
                SuggestedSchedule("s_lm2", "Quick Evening Recap", "Reading", 18, 0, 45, FocusMode.MODERATE, repeatDays, "6:00–6:45 PM", dayPatternLabel),
                SuggestedSchedule("s_lm3", "Weekend Problem Sprint", primarySubject, 10, 0, 90, FocusMode.STRICT, setOf(0, 6), "10:00–11:30 AM", "Sat–Sun"),
            )
            "Afternoon (2–5 PM)" -> listOf(
                SuggestedSchedule("s_a1", "Afternoon Study ($tag)", primarySubject, 14, 0, 120, FocusMode.STRICT, repeatDays, "2:00–4:00 PM", dayPatternLabel),
                SuggestedSchedule("s_a2", "Active Recall & Notes", "Writing", 16, 15, 45, FocusMode.MODERATE, repeatDays, "4:15–5:00 PM", dayPatternLabel),
                SuggestedSchedule("s_a3", "Morning Warm-up", "Reading", 8, 30, 45, FocusMode.FLEXIBLE, setOf(0, 6), "8:30–9:15 AM", "Sat–Sun"),
            )
            "Evening (6–9 PM)" -> listOf(
                SuggestedSchedule("s_e1", "Evening Study ($tag)", primarySubject, 18, 0, 120, FocusMode.STRICT, repeatDays, "6:00–8:00 PM", dayPatternLabel),
                SuggestedSchedule("s_e2", "Daily Review & Planning", "Writing", 20, 15, 45, FocusMode.MODERATE, repeatDays, "8:15–9:00 PM", dayPatternLabel),
                SuggestedSchedule("s_e3", "Weekend Deep Dive", primarySubject, 10, 0, 90, FocusMode.STRICT, setOf(0, 6), "10:00–11:30 AM", "Sat–Sun"),
            )
            else -> listOf(
                SuggestedSchedule("s_n1", "Night Focus ($tag)", primarySubject, 21, 0, 120, FocusMode.STRICT, repeatDays, "9:00–11:00 PM", dayPatternLabel),
                SuggestedSchedule("s_n2", "Light Formula Revision", "Reading", 23, 0, 45, FocusMode.MODERATE, repeatDays, "11:00–11:45 PM", dayPatternLabel),
                SuggestedSchedule("s_n3", "Weekend Revision Block", primarySubject, 19, 0, 90, FocusMode.STRICT, setOf(0, 6), "7:00–8:30 PM", "Sat–Sun"),
            )
        }
    }
}
