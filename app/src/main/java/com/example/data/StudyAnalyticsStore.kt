package com.example.data

import android.content.Context
import com.example.blocking.BlockConfigStore
import org.json.JSONObject

data class DailyStudyActivity(
    val trackedTimerSecondsByDay: Map<String, Long> = emptyMap(),
    val trackedSecondsBySubject: Map<String, Long> = emptyMap(),
    val trackedSecondsByMode: Map<String, Long> = emptyMap(),
    val studyAppMinutesToday: Long = 0L,
    val distractedAppMinutesToday: Long = 0L,
    val studyAppBreakdown: List<Pair<String, Int>> = emptyList(),
    val totalSessionsLogged: Int = 0,
)

/**
 * Persistent study activity store.
 * Analytics record how the user is actually studying (elapsed timer time even if stopped/paused
 * early + real device usage of study/educational apps), so stopping a timer NEVER resets analytics.
 * Note: XP itself is still strictly awarded only on full timer completion.
 */
object StudyAnalyticsStore {
    private const val PREFS_NAME = "lockd_study_analytics"
    private const val KEY_BY_DAY = "seconds_by_day_json"
    private const val KEY_BY_SUBJECT = "seconds_by_subject_json"
    private const val KEY_BY_MODE = "seconds_by_mode_json"
    private const val KEY_LAST_TOKEN = "last_flushed_token"
    private const val KEY_LAST_FLUSHED_SEC = "last_flushed_seconds"
    private const val KEY_TRACKED_SESSIONS = "tracked_session_count"

    // Well-known productive / study Android packages
    val STUDY_APP_CATALOG: Map<String, String> = mapOf(
        "com.google.android.apps.docs" to "Google Docs",
        "com.google.android.apps.docs.editors.docs" to "Docs",
        "com.google.android.apps.docs.editors.sheets" to "Sheets",
        "com.google.android.apps.docs.editors.slides" to "Slides",
        "com.google.android.apps.classroom" to "Classroom",
        "notion.id" to "Notion",
        "com.ichi2.anki" to "Anki",
        "com.duolingo" to "Duolingo",
        "org.khanacademy.android" to "Khan Academy",
        "org.coursera.android" to "Coursera",
        "com.udemy.android" to "Udemy",
        "com.amazon.kindle" to "Kindle",
        "com.adobe.reader" to "PDF Reader",
        "com.microsoft.office.word" to "Word",
        "com.microsoft.office.onenote" to "OneNote",
        "md.obsidian" to "Obsidian",
        "com.quizlet.quizletandroid" to "Quizlet",
        "org.wikipedia" to "Wikipedia",
        "com.wolfram.android.alpha" to "Wolfram Alpha",
        "com.google.android.keep" to "Keep Notes",
        "com.evernote" to "Evernote",
        "xyz.penpencil.physicswala" to "Physics Wallah",
        "com.unacademyapp" to "Unacademy",
        "com.byjus.thelearningapp" to "BYJU'S",
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun readMap(context: Context, key: String): MutableMap<String, Long> {
        val raw = prefs(context).getString(key, null) ?: return mutableMapOf()
        return runCatching {
            val obj = JSONObject(raw)
            val map = mutableMapOf<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.optLong(k, 0L).coerceAtLeast(0L)
            }
            map
        }.getOrDefault(mutableMapOf())
    }

    private fun writeMap(context: Context, key: String, map: Map<String, Long>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> if (v > 0L) obj.put(k, v) }
        prefs(context).edit().putString(key, obj.toString()).apply()
    }

    /**
     * Idempotently flushes real elapsed study seconds for the active session token.
     * Calling this repeatedly while running, on pause, on early exit, or in background
     * adds only the new delta seconds — never double-counting and never losing progress.
     */
    @Synchronized
    fun flushSessionProgress(
        context: Context,
        sessionToken: String,
        elapsedSeconds: Int,
        subject: String,
        mode: FocusMode,
        dateKey: String = DateKeys.todayKey(),
    ) {
        if (sessionToken.isBlank() || elapsedSeconds <= 0) return
        val sp = prefs(context)
        val lastToken = sp.getString(KEY_LAST_TOKEN, "") ?: ""
        val alreadyFlushed = if (lastToken == sessionToken) sp.getInt(KEY_LAST_FLUSHED_SEC, 0) else 0
        val delta = (elapsedSeconds - alreadyFlushed).coerceAtLeast(0)
        if (delta <= 0) return

        val byDay = readMap(context, KEY_BY_DAY)
        byDay[dateKey] = (byDay[dateKey] ?: 0L) + delta

        val bySubject = readMap(context, KEY_BY_SUBJECT)
        val cleanSubject = subject.trim().ifBlank { "Deep Study" }
        bySubject[cleanSubject] = (bySubject[cleanSubject] ?: 0L) + delta

        val byMode = readMap(context, KEY_BY_MODE)
        byMode[mode.name] = (byMode[mode.name] ?: 0L) + delta

        val sessionCount = sp.getInt(KEY_TRACKED_SESSIONS, 0) + if (lastToken != sessionToken) 1 else 0

        val editor = sp.edit()
            .putString(KEY_LAST_TOKEN, sessionToken)
            .putInt(KEY_LAST_FLUSHED_SEC, elapsedSeconds)
            .putInt(KEY_TRACKED_SESSIONS, sessionCount)
        val dayJson = JSONObject().apply { byDay.forEach { (k, v) -> if (v > 0L) put(k, v) } }
        val subjJson = JSONObject().apply { bySubject.forEach { (k, v) -> if (v > 0L) put(k, v) } }
        val modeJson = JSONObject().apply { byMode.forEach { (k, v) -> if (v > 0L) put(k, v) } }
        editor
            .putString(KEY_BY_DAY, dayJson.toString())
            .putString(KEY_BY_SUBJECT, subjJson.toString())
            .putString(KEY_BY_MODE, modeJson.toString())
            .apply()
    }

    fun loadSnapshot(context: Context, trackedDistractingPackages: Collection<String>): DailyStudyActivity {
        val byDay = readMap(context, KEY_BY_DAY)
        val bySubject = readMap(context, KEY_BY_SUBJECT)
        val byMode = readMap(context, KEY_BY_MODE)
        val count = prefs(context).getInt(KEY_TRACKED_SESSIONS, 0)

        val studyBreakdown = mutableListOf<Pair<String, Int>>()
        var studyAppMin = 0L
        var distractedMin = 0L

        if (UsageStatsHelper.hasUsageStatsPermission(context)) {
            val ytStudyOn = BlockConfigStore.isYouTubeStudyModeEnabled(context)
            val studyPkgs = buildMap {
                putAll(STUDY_APP_CATALOG)
                if (ytStudyOn) put(BlockConfigStore.YOUTUBE_PACKAGE, "YouTube Study")
            }
            val usageStudy = UsageStatsHelper.queryTodayUsageMinutes(context, studyPkgs.keys)
            for ((pkg, mins) in usageStudy) {
                if (mins > 0) {
                    val label = studyPkgs[pkg] ?: pkg
                    studyBreakdown.add(label to mins)
                    studyAppMin += mins
                }
            }
            studyBreakdown.sortByDescending { it.second }

            val distractSet = trackedDistractingPackages.toMutableSet()
            LockInCatalog.distractingApps
                .filter { it.category == "Social" || it.category == "Gaming" }
                .forEach {
                    if (!(it.packageName == BlockConfigStore.YOUTUBE_PACKAGE && ytStudyOn)) {
                        distractSet.add(it.packageName)
                    }
                }
            if (ytStudyOn) distractSet.remove(BlockConfigStore.YOUTUBE_PACKAGE)
            val usageDistract = UsageStatsHelper.queryTodayUsageMinutes(context, distractSet)
            distractedMin = usageDistract.values.sumOf { it.toLong() }
        }

        return DailyStudyActivity(
            trackedTimerSecondsByDay = byDay,
            trackedSecondsBySubject = bySubject,
            trackedSecondsByMode = byMode,
            studyAppMinutesToday = studyAppMin,
            distractedAppMinutesToday = distractedMin,
            studyAppBreakdown = studyBreakdown.take(5),
            totalSessionsLogged = count,
        )
    }
}
